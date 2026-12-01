package com.gathin.tvhome;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrelloBoardSnapshotTest {
    private JSONObject card(String id, double pos) throws Exception { return new JSONObject().put("id",id).put("name",id).put("pos",pos).put("due",JSONObject.NULL); }
    private JSONObject list(String id, double pos, JSONArray cards) throws Exception { return new JSONObject().put("id",id).put("name",id).put("pos",pos).put("cards",cards); }
    private JSONObject board(JSONArray lists) throws Exception { return new JSONObject().put("id","board").put("name","Board").put("lists",lists); }
    @Test public void preservesBoardOrderAndDetails() throws Exception {
        JSONArray cards=new JSONArray().put(card("second",20)).put(card("first",10).put("desc","details"));
        TrelloBoardSnapshot b=TrelloBoardSnapshot.parse(board(new JSONArray().put(list("later",20,new JSONArray())).put(list("now",10,cards))));
        assertEquals("now",b.lists.get(0).name); assertEquals("first",b.lists.get(0).cards.get(0).name);
        assertEquals("details",b.lists.get(0).cards.get(0).description);
        TrelloBoardSnapshot copy=TrelloBoardSnapshot.parse(b.json()); assertEquals("details",copy.lists.get(0).cards.get(0).description); assertEquals("",b.lists.get(0).cards.get(0).due);
    }
    @Test public void emptyIsValidButPartialOrDuplicateIsNot() throws Exception {
        assertTrue(TrelloBoardSnapshot.parse(board(new JSONArray())).lists.isEmpty());
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.parse(new JSONObject().put("id","board").put("name","Board")));
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.parse(board(new JSONArray().put(list("now",1,new JSONArray().put(card("same",1)).put(card("same",2)))))));
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.parse(board(new JSONArray().put(new JSONObject().put("id","now").put("name","Now").put("pos",1)))));
    }
    @Test public void joinsActualTrelloBoardResponseAndRejectsMissingList() throws Exception {
        JSONObject first=card("a",2).put("idList","now"), second=card("b",1).put("idList","next");
        JSONObject payload=board(new JSONArray().put(new JSONObject().put("id","next").put("name","Next").put("pos",2).put("closed",false))
                .put(new JSONObject().put("id","now").put("name","Now").put("pos",1).put("closed",false))
                .put(new JSONObject().put("id","archived").put("name","Old").put("pos",3).put("closed",true)))
                .put("cards",new JSONArray().put(first).put(second).put(card("hidden",3).put("idList","archived")));
        TrelloBoardSnapshot parsed=TrelloBoardSnapshot.fromTrello(payload);
        assertEquals("a",parsed.lists.get(0).cards.get(0).id);
        assertEquals("b",parsed.lists.get(1).cards.get(0).id);
        assertEquals(2,parsed.lists.size());
        payload.getJSONArray("lists").getJSONObject(2).remove("closed");
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.fromTrello(payload));
        payload.getJSONArray("lists").getJSONObject(2).put("closed",true);
        first.put("idList","missing");
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.fromTrello(payload));
        payload.remove("cards");
        assertThrows(JSONException.class,()->TrelloBoardSnapshot.fromTrello(payload));
    }
    @Test public void singletonWidgetSurvivesPhoneLayoutRoundTripWithoutCredentials() throws Exception {
        HomeLayout layout=new HomeLayout();layout.addPanel(HomeLayout.TRELLO);
        assertEquals(WidgetKind.TRELLO,WidgetKind.of(HomeLayout.TRELLO));
        assertEquals(3,layout.panelSpan(HomeLayout.TRELLO).width);
        JSONObject draft=PhoneConfiguration.snapshot(layout,new JSONObject(),8,4);
        assertFalse(draft.toString().contains("token"));
        HomeLayout result=PhoneConfiguration.validate(draft,layout,new JSONObject(),java.util.Set.of()).layout;
        assertTrue(result.widgets.contains(HomeLayout.TRELLO));
        assertTrue(HomeLayout.parse(result.encode()).widgets.contains(HomeLayout.TRELLO));
        JSONObject widget=draft.getJSONArray("widgets").getJSONObject(0);widget.put("key",HomeLayout.TRELLO+":2");
        assertThrows(IllegalArgumentException.class,()->PhoneConfiguration.validate(draft,layout,new JSONObject(),java.util.Set.of()));
    }
}
