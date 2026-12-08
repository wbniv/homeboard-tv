package com.gathin.tvhome;

import java.util.*;
import org.json.*;

/** Touch presentation only. Never rewrites the saved TV grid or widget content. */
final class TouchLayout {
    static final String KEY="touch-layout";
    final List<String> order=new ArrayList<>();final Map<String,Integer> pages=new LinkedHashMap<>(),sizes=new LinkedHashMap<>();
    TouchLayout(){}
    TouchLayout(String json){if(json==null||json.isEmpty())return;try{JSONObject j=new JSONObject(json);JSONArray list=j.getJSONArray("order");if(list.length()>1024)throw new IllegalArgumentException("Touch layout too large");for(int i=0;i<list.length();i++){String key=list.getString(i);if(key.length()>512||order.contains(key))throw new IllegalArgumentException("Invalid touch widget");order.add(key);int page=j.getJSONObject("pages").optInt(key,0),size=j.getJSONObject("sizes").optInt(key,1);if(page<0||page>99||size<0||size>2)throw new IllegalArgumentException("Invalid touch placement");pages.put(key,page);sizes.put(key,size);}}catch(JSONException e){throw new IllegalArgumentException("Unreadable touch layout",e);}}
    String encode(){try{JSONArray list=new JSONArray();for(String key:order)list.put(key);return new JSONObject().put("order",list).put("pages",new JSONObject(pages)).put("sizes",new JSONObject(sizes)).toString();}catch(JSONException e){throw new IllegalStateException(e);}}
    TouchLayout resolved(List<HomeLayout.Cell> base){TouchLayout next=new TouchLayout(encode());Set<String> present=new LinkedHashSet<>();for(var cell:base)present.add(cell.key);next.order.removeIf(k->!present.contains(k));next.pages.keySet().retainAll(present);next.sizes.keySet().retainAll(present);
        List<HomeLayout.Cell> sorted=new ArrayList<>(base);sorted.sort(Comparator.comparingInt((HomeLayout.Cell c)->c.page).thenComparingInt(c->c.row).thenComparingInt(c->c.column));
        for(var c:sorted){if(!next.order.contains(c.key))next.order.add(c.key);next.pages.putIfAbsent(c.key,c.page);next.sizes.putIfAbsent(c.key,1);}return next;}
    int page(String key){return pages.getOrDefault(key,0);}int size(String key){return sizes.getOrDefault(key,1);}
    int pageCount(){int max=0;for(int p:pages.values())max=Math.max(max,p);return max+1;}
    List<String> onPage(int page){List<String> result=new ArrayList<>();for(String k:order)if(page(k)==page)result.add(k);return result;}
    void move(String key,int target){int old=order.indexOf(key);if(old<0)return;order.remove(old);order.add(Math.max(0,Math.min(target,order.size())),key);}
}
