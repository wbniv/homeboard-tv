package com.gathin.tvhome;

import org.json.*;
import java.util.*;

/** Local board records shared by widget instances; array order is explicit within pin groups. */
final class NoticeData {
    static final String DEFAULT="household";
    static JSONObject defaults(){try{return new JSONObject().put(DEFAULT,board("Household messages"));}catch(JSONException e){throw new IllegalStateException(e);}}
    static JSONObject board(String title)throws JSONException{return new JSONObject().put("title",title).put("notes",new JSONArray());}
    static void validate(JSONObject boards)throws JSONException{
        if(boards.length()>64)throw new JSONException("Too many noticeboards");
        for(Iterator<String> i=boards.keys();i.hasNext();){String id=i.next();if(id.isEmpty()||id.length()>100)throw new JSONException("Invalid board ID");JSONObject b=boards.getJSONObject(id);PhoneConfiguration.keys(b,"noticeboard","title","notes");if(b.getString("title").trim().isEmpty()||b.getString("title").length()>120)throw new JSONException("Invalid board title");JSONArray notes=b.getJSONArray("notes");if(notes.length()>100)throw new JSONException("At most 100 messages per board");Set<String> ids=new HashSet<>();
            for(int n=0;n<notes.length();n++){JSONObject note=notes.getJSONObject(n);PhoneConfiguration.keys(note,"message","id","body","pinned","archived","created","edited");String key=note.getString("id"),body=note.getString("body");if(key.isEmpty()||key.length()>100||!ids.add(key)||body.trim().isEmpty()||body.length()>4000)throw new JSONException("Invalid message");if(!(note.get("pinned") instanceof Boolean)||!(note.get("archived") instanceof Boolean))throw new JSONException("Invalid message flags");if(!(note.get("created") instanceof Number)||!(note.get("edited") instanceof Number))throw new JSONException("Invalid message time");if(note.getDouble("created")!=note.getLong("created")||note.getDouble("edited")!=note.getLong("edited"))throw new JSONException("Invalid message time");if(note.getLong("created")<0||note.getLong("edited")<note.getLong("created"))throw new JSONException("Invalid message time");}
        }
    }
    static JSONObject note(JSONObject board,String id){JSONArray a=board.optJSONArray("notes");for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(id.equals(n.optString("id")))return n;}return null;}
    static java.util.List<JSONObject> visible(JSONObject board,boolean archived){List<JSONObject> out=new ArrayList<>();if(board==null)return out;JSONArray a=board.optJSONArray("notes");for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n.optBoolean("archived")==archived)out.add(n);}out.sort(Comparator.comparing(n->!n.optBoolean("pinned")));return out;}
    static void put(JSONObject board,String id,String body,boolean pinned,long now)throws JSONException{JSONObject n=note(board,id);if(n==null){if(board.getJSONArray("notes").length()>=100)throw new JSONException("At most 100 messages");n=new JSONObject().put("id",id).put("created",now).put("archived",false);board.getJSONArray("notes").put(n);}n.put("body",body).put("pinned",pinned).put("edited",Math.max(now,n.getLong("created")));}
    static void move(JSONObject board,String id,int delta)throws JSONException{List<JSONObject> rows=visible(board,false);JSONObject selected=note(board,id);int old=rows.indexOf(selected),next=old+delta;if(old<0||next<0||next>=rows.size()||rows.get(next).optBoolean("pinned")!=selected.optBoolean("pinned"))return;JSONArray a=board.getJSONArray("notes");int from=-1,to=-1;for(int i=0;i<a.length();i++){if(a.getJSONObject(i)==selected)from=i;if(a.getJSONObject(i)==rows.get(next))to=i;}if(from>=0&&to>=0){Object item=a.get(to);a.put(to,selected);a.put(from,item);}}
    static String title(JSONObject note){String s=note.optString("body");int end=s.indexOf('\n');return end<0?s:s.substring(0,end);}
}
