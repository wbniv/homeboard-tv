package com.gathin.tvhome;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;

/** A validated, ordered read-only Trello board. A failed response is never an empty board. */
final class TrelloBoardSnapshot {
    final String id, name;
    final List<BoardList> lists;
    boolean missingSelection;

    static final class BoardList {
        final String id, name;
        final double position;
        final List<Card> cards;
        BoardList(String id, String name, double position, List<Card> cards) {
            this.id=id; this.name=name; this.position=position; this.cards=Collections.unmodifiableList(cards);
        }
    }
    static final class Card {
        final String id, name, description, due;
        final double position;
        Card(String id, String name, String description, String due, double position) {
            this.id=id; this.name=name; this.description=description; this.due=due; this.position=position;
        }
    }
    private TrelloBoardSnapshot(String id, String name, List<BoardList> lists) {
        this.id=id; this.name=name; this.lists=Collections.unmodifiableList(lists);
    }
    TrelloBoardSnapshot selectedList(String listId){if(listId==null||listId.isEmpty())return this;for(BoardList list:lists)if(list.id.equals(listId))return new TrelloBoardSnapshot(id,name+" · "+list.name,java.util.List.of(list));TrelloBoardSnapshot missing=new TrelloBoardSnapshot(id,name,java.util.List.of());missing.missingSelection=true;return missing;}
    boolean hasList(String listId){return listId.isEmpty()||lists.stream().anyMatch(l->l.id.equals(listId));}
    private static String required(JSONObject value, String key) throws JSONException {
        Object field=value.get(key);
        if (!(field instanceof String) || ((String) field).trim().isEmpty()) throw new JSONException("Invalid " + key);
        return (String)field;
    }
    private static double position(JSONObject value) throws JSONException {
        Object field=value.get("pos");
        if (!(field instanceof Number) || !Double.isFinite(((Number)field).doubleValue())) throw new JSONException("Invalid position");
        return ((Number)field).doubleValue();
    }
    JSONObject json() throws JSONException {
        JSONArray output=new JSONArray();
        for(BoardList list:lists){
            JSONArray cards=new JSONArray();
            for(Card card:list.cards)cards.put(new JSONObject().put("id",card.id).put("name",card.name)
                    .put("desc",card.description).put("due",card.due).put("pos",card.position));
            output.put(new JSONObject().put("id",list.id).put("name",list.name).put("pos",list.position).put("cards",cards));
        }
        return new JSONObject().put("id",id).put("name",name).put("lists",output);
    }
    /** Trello's board endpoint returns cards as siblings of lists, joined by idList. */
    static TrelloBoardSnapshot fromTrello(JSONObject board) throws JSONException {
        JSONArray lists=board.getJSONArray("lists"), cards=board.getJSONArray("cards");
        Map<String, JSONObject> byId=new LinkedHashMap<>();
        Set<String> archived=new HashSet<>();
        JSONArray nested=new JSONArray();
        for (int i=0;i<lists.length();i++) {
            JSONObject list=lists.getJSONObject(i);
            String id=required(list,"id");
            if (byId.containsKey(id)||archived.contains(id)) throw new JSONException("Duplicate list");
            Object closed=list.get("closed");
            if (!(closed instanceof Boolean)) throw new JSONException("Invalid list state");
            JSONObject copy=new JSONObject().put("id",id).put("name",required(list,"name"))
                    .put("pos",position(list)).put("cards",new JSONArray());
            if ((Boolean)closed) { archived.add(id); continue; }
            byId.put(id,copy); nested.put(copy);
        }
        for (int i=0;i<cards.length();i++) {
            JSONObject card=cards.getJSONObject(i);
            String listId=required(card,"idList");
            if (archived.contains(listId)) continue;
            JSONObject list=byId.get(listId);
            if (list==null) throw new JSONException("Card refers to unavailable list");
            list.getJSONArray("cards").put(card);
        }
        return parse(new JSONObject().put("id",required(board,"id"))
                .put("name",required(board,"name")).put("lists",nested));
    }
    /** Parse an atomic response with nested lists and cards. Only complete responses may be cached. */
    static TrelloBoardSnapshot parse(JSONObject board) throws JSONException {
        String id=required(board,"id"), name=required(board,"name");
        JSONArray source=board.getJSONArray("lists");
        List<BoardList> lists=new ArrayList<>(); Set<String> listIds=new HashSet<>(), cardIds=new HashSet<>();
        for (int i=0;i<source.length();i++) {
            JSONObject list=source.getJSONObject(i); String listId=required(list,"id");
            if (!listIds.add(listId)) throw new JSONException("Duplicate list");
            JSONArray sourceCards=list.getJSONArray("cards"); List<Card> cards=new ArrayList<>();
            for (int j=0;j<sourceCards.length();j++) {
                JSONObject card=sourceCards.getJSONObject(j); String cardId=required(card,"id");
                if (!cardIds.add(cardId)) throw new JSONException("Duplicate card");
                cards.add(new Card(cardId,required(card,"name"),card.optString("desc",""),card.isNull("due")?"":card.optString("due",""),position(card)));
            }
            cards.sort(Comparator.comparingDouble(c->c.position));
            lists.add(new BoardList(listId,required(list,"name"),position(list),cards));
        }
        lists.sort(Comparator.comparingDouble(l->l.position));
        return new TrelloBoardSnapshot(id,name,lists);
    }
}
