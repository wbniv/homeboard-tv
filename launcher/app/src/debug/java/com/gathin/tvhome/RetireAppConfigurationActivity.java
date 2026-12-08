package com.gathin.tvhome;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

/** Owned, explicitly confirmed debug maintenance. Never clears the application's data. */
public final class RetireAppConfigurationActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);TextView label=new TextView(this);label.setTextSize(20);label.setPadding(32,32,32,32);setContentView(label);
        JSONObject report=new JSONObject();
        try{
            String requested=getIntent().getStringExtra("packages");
            if(requested==null||!requested.equals(getIntent().getStringExtra("confirm")))throw new IllegalArgumentException("Exact packages and confirm extras required");
            Set<String> packages=new LinkedHashSet<>(Arrays.asList(requested.split(",",-1)));
            if(packages.isEmpty()||packages.size()>8)throw new IllegalArgumentException("One to eight packages required");
            for(String p:packages){
                if(!p.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")||p.equals(getPackageName()))throw new IllegalArgumentException("Invalid retirement target");
                try{getPackageManager().getApplicationInfo(p,0);throw new IllegalStateException("Uninstall target first: "+p);}catch(PackageManager.NameNotFoundException absent){}
            }
            Map<SharedPreferences,AppConfigurationRetirement.Plan> plans=new LinkedHashMap<>();
            Map<SharedPreferences,Map<String,?>> originals=new LinkedHashMap<>();
            File directory=new File(getApplicationInfo().dataDir,"shared_prefs");File[] files=directory.listFiles();
            if(files==null)throw new IllegalStateException("Cannot enumerate preferences");
            for(File file:files){
                if(!file.getName().endsWith("widget-home.xml"))continue;
                SharedPreferences preferences=getSharedPreferences(file.getName().replaceFirst("\\.xml$",""),MODE_PRIVATE);
                Map<String,?> before=new LinkedHashMap<>(preferences.getAll());
                AppConfigurationRetirement.Plan plan=AppConfigurationRetirement.prepare(before,packages);
                plans.put(preferences,plan);originals.put(preferences,before);
            }
            Set<Integer> ids=new HashSet<>();int stores=0,droppedUndo=0;
            try{
                for(Map.Entry<SharedPreferences,AppConfigurationRetirement.Plan> entry:plans.entrySet()){
                    SharedPreferences preferences=entry.getKey();AppConfigurationRetirement.Plan plan=entry.getValue();ids.addAll(plan.ids);
                    if(!plan.changed())continue;
                    SharedPreferences.Editor edit=preferences.edit();for(String key:plan.removes)edit.remove(key);for(Map.Entry<String,String> write:plan.writes.entrySet())edit.putString(write.getKey(),write.getValue());
                    edit.putLong(PhoneConfigurationStore.REVISION,preferences.getLong(PhoneConfigurationStore.REVISION,0)+1);
                    if(!edit.commit())throw new IllegalStateException("Retirement configuration save failed");
                    stores++;droppedUndo+=plan.droppedUndo;
                }
            }catch(Exception failed){
                // SharedPreferences can update memory despite a disk failure. Restore only keys touched here.
                for(Map.Entry<SharedPreferences,AppConfigurationRetirement.Plan> entry:plans.entrySet()){
                    SharedPreferences.Editor rollback=entry.getKey().edit();Set<String> keys=new HashSet<>(entry.getValue().writes.keySet());keys.addAll(entry.getValue().removes);keys.add(PhoneConfigurationStore.REVISION);
                    for(String key:keys){Object value=originals.get(entry.getKey()).get(key);if(value==null)rollback.remove(key);else if(value instanceof String)rollback.putString(key,(String)value);else if(value instanceof Long)rollback.putLong(key,(Long)value);else throw new IllegalStateException("Unexpected rollback preference type",failed);}
                    if(!rollback.commit())throw new IllegalStateException("Retirement rollback needs review",failed);
                }
                throw failed;
            }
            for(SharedPreferences preferences:plans.keySet())if(AppConfigurationRetirement.prepare(preferences.getAll(),packages).changed())throw new IllegalStateException("Retired configuration remains");
            AppWidgetHost host=new AppWidgetHost(this,AndroidWidgetHostController.HOST_ID);for(int id:ids)host.deleteAppWidgetId(id);
            report.put("status","pass").put("packages",new JSONArray(packages)).put("storesChanged",stores).put("undoEntriesRemoved",droppedUndo).put("widgetIdsReleased",new JSONArray(ids));
            label.setText("Retired app configuration removed\n"+report.toString(2));
        }catch(Exception failure){try{report.put("status","fail").put("error",failure.toString());}catch(JSONException ignored){}label.setText("Retirement failed\n"+failure);}
        try{Files.write(new File(getExternalFilesDir(null),"wf.log").toPath(),report.toString().getBytes(StandardCharsets.UTF_8));}catch(Exception failure){label.append("\nCould not save maintenance receipt: "+failure);}
    }
}
