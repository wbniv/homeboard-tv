package com.gathin.tvhome;

import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;

public class AppConfigurationRetirementTest {
    private static final Set<String> TARGETS=Set.of("net.example.retired");
    private static final String OLD="widget:android:retired",KEEP="widget:android:keep";
    private JSONObject layout()throws Exception {
        return new JSONObject().put("schemaVersion",HomeLayout.SCHEMA_VERSION)
            .put("widgets",new JSONArray(List.of(OLD,KEEP,"widget:air","app:net.example.retired/.Main")))
            .put("androidWidgets",new JSONObject().put(OLD,new JSONObject().put("id",41).put("provider","net.example.retired/.Widget"))
                .put(KEEP,new JSONObject().put("id",42).put("provider","net.example.retired.other/.Widget")))
            .put("favorites",new JSONArray(List.of("app:net.example.retired/.Main","app:net.example.keep/.Main")))
            .put("panelSpans",new JSONObject().put(OLD,new JSONObject().put("width",3)).put(KEEP,new JSONObject().put("width",4)))
            .put("palette","forest");
    }
    @Test public void removesOnlyExactPackageWidgetsShortcutsAndGeometry()throws Exception {
        JSONObject original=layout();Map<String,Object> prefs=new HashMap<>();prefs.put("layout",original.toString());prefs.put("unrelated-setting","keep");
        var result=AppConfigurationRetirement.prepare(prefs,TARGETS);JSONObject after=new JSONObject(result.writes.get("layout"));
        assertEquals(List.of(KEEP,"widget:air"),List.of(after.getJSONArray("widgets").getString(0),after.getJSONArray("widgets").getString(1)));
        assertEquals(2,after.getJSONArray("widgets").length());assertFalse(after.getJSONObject("androidWidgets").has(OLD));
        assertEquals(42,after.getJSONObject("androidWidgets").getJSONObject(KEEP).getInt("id"));
        assertEquals(4,after.getJSONObject("panelSpans").getJSONObject(KEEP).getInt("width"));assertEquals("forest",after.getString("palette"));
        assertEquals("app:net.example.keep/.Main",after.getJSONArray("favorites").getString(0));assertEquals(Set.of(41),result.ids);
        assertFalse(result.writes.containsKey("unrelated-setting"));assertTrue(original.getJSONObject("androidWidgets").has(OLD));
    }
    @Test public void purgesRetiredUndoAndPendingEvenAfterVisibleTileWasRemoved()throws Exception {
        JSONObject saved=layout(),current=layout();current.getJSONObject("androidWidgets").remove(OLD);
        current.put("widgets",new JSONArray(List.of(KEEP,"widget:air")));current.put("favorites",new JSONArray());current.getJSONObject("panelSpans").remove(OLD);
        JSONArray undo=new JSONArray().put(new JSONObject().put("kind","language").put("state","th").put("label","Language"));
        for(String kind:List.of("layout","phone","home-app-size")){
            String state=kind.equals("layout")?saved.toString():new JSONObject().put("layout",kind.equals("phone")?saved:saved.toString()).toString();
            undo.put(new JSONObject().put("kind",kind).put("state",state));
        }
        Map<String,Object> prefs=new HashMap<>();prefs.put("layout",current.toString());prefs.put("undo_history",undo.toString());prefs.put("nav_focus",OLD);prefs.put("nav_home_focus",KEEP);
        prefs.put(AndroidWidgetPending.KEY,new JSONObject().put("id",43).put("provider","net.example.retired/.Widget").toString());
        prefs.put("widget-instance-generations",new JSONObject().put(OLD,2).put(KEEP,7).toString());
        var result=AppConfigurationRetirement.prepare(prefs,TARGETS);
        assertEquals(3,result.droppedUndo);assertEquals(1,new JSONArray(result.writes.get("undo_history")).length());
        assertTrue(result.removes.contains(AndroidWidgetPending.KEY));assertTrue(result.removes.contains("nav_focus"));assertFalse(result.removes.contains("nav_home_focus"));
        assertEquals(Set.of(41,43),result.ids);assertEquals(7,new JSONObject(result.writes.get("widget-instance-generations")).getInt(KEEP));
        assertFalse(result.writes.containsKey("layout"));
    }
    @Test public void cachedPhoneResultsCannotReintroduceOldConfiguration()throws Exception {
        Map<String,Object> prefs=new HashMap<>();prefs.put(PhoneConfigurationStore.OPERATIONS,new JSONObject().put("old",new JSONObject().put("layout",layout()).toString()).put("keep","saved").toString());
        var result=AppConfigurationRetirement.prepare(prefs,TARGETS);JSONObject after=new JSONObject(result.writes.get(PhoneConfigurationStore.OPERATIONS));
        assertFalse(after.has("old"));assertEquals("saved",after.getString("keep"));
    }
    @Test public void malformedOrFutureSnapshotsRefuseBeforeAnyWritePlanIsReturned()throws Exception {
        Map<String,Object> prefs=new HashMap<>();prefs.put("layout",layout().toString());prefs.put("undo_history","broken");Map<String,Object> before=new HashMap<>(prefs);
        assertThrows(JSONException.class,()->AppConfigurationRetirement.prepare(prefs,TARGETS));assertEquals(before,prefs);
        prefs.remove("undo_history");prefs.put("layout",layout().put("schemaVersion",HomeLayout.SCHEMA_VERSION+1).toString());
        assertThrows(JSONException.class,()->AppConfigurationRetirement.prepare(prefs,TARGETS));
    }
    @Test public void successfulRetirementIsIdempotentAndRetainsUnrelatedHistory()throws Exception {
        Map<String,Object> prefs=new HashMap<>();prefs.put("layout",layout().toString());prefs.put("undo_history","[{\"kind\":\"language\",\"state\":\"th\"}]");
        var first=AppConfigurationRetirement.prepare(prefs,TARGETS);first.removes.forEach(prefs::remove);prefs.putAll(first.writes);
        var second=AppConfigurationRetirement.prepare(prefs,TARGETS);assertFalse(second.changed());assertTrue(second.ids.isEmpty());
        assertEquals("[{\"kind\":\"language\",\"state\":\"th\"}]",prefs.get("undo_history"));
    }
    @Test public void literalUserNotesArePreservedButBrokenNestedLayoutsAreRefused()throws Exception {
        Map<String,Object> prefs=new HashMap<>();JSONObject layout=layout().put("groceries",new JSONObject().put("note","[buy milk]").put("other","{do not parse me}"));prefs.put("layout",layout.toString());
        JSONObject cleaned=new JSONObject(AppConfigurationRetirement.prepare(prefs,TARGETS).writes.get("layout"));
        assertEquals("[buy milk]",cleaned.getJSONObject("groceries").getString("note"));
        prefs.put("undo_history",new JSONArray().put(new JSONObject().put("kind","layout").put("state","broken")).toString());
        assertThrows(JSONException.class,()->AppConfigurationRetirement.prepare(prefs,TARGETS));
    }
}
