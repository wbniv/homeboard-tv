package com.gathin.tvhome;

import java.util.*;
import org.json.*;

/** Explicit debug maintenance, not an upgrade migration or a provider blacklist. */
final class AppConfigurationRetirement {
    static final class Plan {
        final Map<String,String> writes=new LinkedHashMap<>();
        final Set<String> removes=new LinkedHashSet<>(),keys=new HashSet<>();
        final Set<Integer> ids=new HashSet<>();
        int droppedUndo;
        boolean changed(){return !writes.isEmpty()||!removes.isEmpty();}
    }
    private final Set<String> packages;
    private final Plan plan=new Plan();
    private AppConfigurationRetirement(Set<String> packages){this.packages=packages;}
    static Plan prepare(Map<String,?> preferences,Set<String> packages)throws JSONException {
        AppConfigurationRetirement c=new AppConfigurationRetirement(packages);
        JSONObject layout=new JSONObject(string(preferences,"layout","{\"widgets\":[]}"));
        JSONArray undo=new JSONArray(string(preferences,"undo_history","[]"));
        for(int i=0;i<undo.length();i++){
            JSONObject entry=undo.getJSONObject(i);String kind=entry.getString("kind");
            if("layout".equals(kind))new JSONObject(entry.getString("state")).getJSONArray("widgets");
            else if("phone".equals(kind)||"home-app-size".equals(kind)){
                Object value=new JSONObject(entry.getString("state")).get("layout");
                (value instanceof JSONObject?(JSONObject)value:new JSONObject((String)value)).getJSONArray("widgets");
            }
        }
        String pending=string(preferences,AndroidWidgetPending.KEY,"");
        JSONObject operationResults=new JSONObject(string(preferences,PhoneConfigurationStore.OPERATIONS,"{}"));
        c.collect(layout);c.collect(undo);c.collect(operationResults);
        if(!pending.isEmpty())c.collect(new JSONObject(pending));
        String before=layout.toString();c.pruneLayout(layout);
        if(!before.equals(layout.toString()))c.plan.writes.put("layout",layout.toString());
        JSONArray retained=new JSONArray();
        for(int i=0;i<undo.length();i++){
            JSONObject entry=undo.getJSONObject(i);
            if(c.mentions(entry))c.plan.droppedUndo++;else retained.put(entry);
        }
        if(c.plan.droppedUndo>0)c.plan.writes.put("undo_history",retained.toString());
        if(!pending.isEmpty()&&c.mentions(new JSONObject(pending)))c.plan.removes.add(AndroidWidgetPending.KEY);
        JSONObject generations=new JSONObject(string(preferences,"widget-instance-generations","{}"));
        if(c.pruneKeys(generations))c.plan.writes.put("widget-instance-generations",generations.toString());
        boolean changed=false;
        for(String key:new ArrayList<>(keys(operationResults)))if(c.mentions(operationResults.get(key))){operationResults.remove(key);changed=true;}
        if(changed)c.plan.writes.put(PhoneConfigurationStore.OPERATIONS,operationResults.toString());
        for(String key:List.of("nav_focus","nav_home_focus")){
            Object value=preferences.get(key);
            if(value instanceof String&&(c.plan.keys.contains(value)||c.target((String)value)))c.plan.removes.add(key);
        }
        return c.plan;
    }
    private static String string(Map<String,?> values,String key,String fallback)throws JSONException {
        Object value=values.get(key);if(value==null)return fallback;
        if(!(value instanceof String))throw new JSONException("Unexpected preference type: "+key);
        return (String)value;
    }
    private static List<String> keys(JSONObject object){
        List<String> keys=new ArrayList<>();object.keys().forEachRemaining(keys::add);return keys;
    }
    private boolean target(String value){
        for(String p:packages)if(value.equals(p)||value.startsWith(p+"/")||value.startsWith("app:"+p+"/"))return true;
        return false;
    }
    private Object nested(Object value)throws JSONException {
        // User-entered notes can begin with brackets. Only known retained-state
        // fields above require valid JSON; arbitrary display strings are literals.
        if(value instanceof String){String s=((String)value).trim();try{if(s.startsWith("{"))return new JSONObject(s);if(s.startsWith("["))return new JSONArray(s);}catch(JSONException literal){return value;}}
        return value;
    }
    private void collect(Object original)throws JSONException {
        Object value=nested(original);
        if(value instanceof JSONObject){
            JSONObject o=(JSONObject)value;
            if(o.optInt("schemaVersion",0)>HomeLayout.SCHEMA_VERSION)throw new JSONException("Newer retained layout");
            JSONObject records=o.optJSONObject("androidWidgets");
            if(records!=null)for(String key:keys(records)){
                JSONObject record=records.getJSONObject(key);
                if(target(record.getString("provider"))){plan.keys.add(key);retainId(record);}
            }
            if(target(o.optString("provider")))retainId(o);
            for(String k:keys(o))collect(o.get(k));
        }else if(value instanceof JSONArray){JSONArray a=(JSONArray)value;for(int i=0;i<a.length();i++)collect(a.get(i));}
    }
    private void retainId(JSONObject o)throws JSONException {
        int id=o.getInt("id");if(id<=0)throw new JSONException("Invalid retired widget ID");plan.ids.add(id);
    }
    private boolean mentions(Object original)throws JSONException {
        Object value=nested(original);
        if(value instanceof JSONObject){JSONObject o=(JSONObject)value;for(String k:keys(o))if(plan.keys.contains(k)||target(k)||mentions(o.get(k)))return true;}
        else if(value instanceof JSONArray){JSONArray a=(JSONArray)value;for(int i=0;i<a.length();i++)if(mentions(a.get(i)))return true;}
        else if(value instanceof String)return plan.keys.contains(value)||target((String)value);
        return false;
    }
    private boolean pruneKeys(JSONObject object){
        boolean changed=false;
        for(String k:new ArrayList<>(keys(object)))if(plan.keys.contains(k)||target(k)){object.remove(k);changed=true;}
        return changed;
    }
    private void pruneLayout(JSONObject layout)throws JSONException {
        for(String field:new ArrayList<>(keys(layout))){
            Object value=layout.get(field);
            if(value instanceof JSONObject)pruneKeys((JSONObject)value);
            else if(value instanceof JSONArray&&Set.of("widgets","order","hidden","favorites").contains(field)){
                JSONArray old=(JSONArray)value,next=new JSONArray();
                for(int i=0;i<old.length();i++){String key=old.getString(i);if(!plan.keys.contains(key)&&!target(key))next.put(key);}
                if(next.length()!=old.length())layout.put(field,next);
            }
        }
    }
}
