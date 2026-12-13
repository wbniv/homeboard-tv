package com.gathin.tvhome;

import org.json.*;
import java.util.*;

/**
 * Live phone changes as small operations on the draft shape {@link PhoneConfiguration#snapshot} produces
 * (docs/plans/2026-12-12-live-sync-multi-client.md, decision 1). An operation is
 * {@code {"op":"set","path":[...],"value":X}} or {@code {"op":"remove","path":[...]}}. A path is an array of
 * strings because widget keys such as {@code app:video/Main} contain a slash. {@code ["widgets",KEY]} is a whole
 * widget (set adds or replaces, remove deletes); {@code ["widgets",KEY,"width"]} and deeper paths address a field of
 * that widget; every other path starts at a top-level field such as {@code columns} or {@code headerClock}. Inside a list of
 * records that have an {@code id} (grocery items, notice-board messages) a path segment names the record by that id.
 *
 * <p>{@link #apply} returns the new draft and the inverse operations. Each inverse carries what the field must
 * hold for the undo to be safe ({@code expect} or {@code expectAbsent}); when the field has changed since, the undo
 * skips that one operation and reports it, so undoing one device's change never wipes another device's later change.
 * Validation of the result stays with {@link PhoneConfiguration#validate}.
 */
final class PhoneOps {
    static final int MAX_OPS=64,MAX_PATH=12;
    static final Set<String> TOP=Set.of("columns","rows","artwork","favorites","headerClock","headerAppearance","groceries","noticeboards","touchLayout");

    /** The target of an operation is not there (a widget someone else deleted): refused with the field "gone". */
    static PhoneConfiguration.Invalid gone(String path){return new PhoneConfiguration.Invalid("gone","That item is no longer on the TV: "+path);}

    static final class Applied {
        final JSONObject draft;
        /** Inverse operations, newest change first, each with {@code expect} or {@code expectAbsent}. */
        final JSONArray inverse;
        /** The operations that took effect, without bookkeeping fields: what other devices should apply. */
        final JSONArray applied;
        /** Paths that an undo left alone because the field changed since. */
        final List<String> skipped;
        Applied(JSONObject d,JSONArray i,JSONArray a,List<String> s){draft=d;inverse=i;applied=a;skipped=s;}
    }

    /** Applies {@code ops} to a copy of {@code draft}. {@code checked} makes {@code expect} fields binding (undo and redo). */
    static Applied apply(JSONObject draft,JSONArray ops,boolean checked)throws JSONException {
        if(ops==null||ops.length()==0)throw new PhoneConfiguration.Invalid("ops","No changes");
        if(ops.length()>MAX_OPS)throw new PhoneConfiguration.Invalid("ops","Too many changes at once");
        JSONObject work=new JSONObject(draft.toString());
        JSONArray inverse=new JSONArray(),applied=new JSONArray();List<String> skipped=new ArrayList<>();
        for(int i=0;i<ops.length();i++){
            JSONObject op=ops.getJSONObject(i);
            String kind=op.getString("op");JSONArray path=op.getJSONArray("path");
            if(!kind.equals("set")&&!kind.equals("remove"))throw new PhoneConfiguration.Invalid("op","Unknown operation");
            List<String> p=path(path);
            Target t=locate(work,p,kind.equals("set"));
            boolean existed=t.exists();Object before=existed?t.get():null;
            if(checked&&(op.has("expect")||op.optBoolean("expectAbsent"))){
                boolean match=op.optBoolean("expectAbsent")?!existed:existed&&same(before,op.get("expect"));
                if(!match){skipped.add(String.join("/",p));continue;}
            }
            if(kind.equals("remove")){if(!existed)throw gone(String.join("/",p));t.remove();}
            else{if(!op.has("value"))throw new PhoneConfiguration.Invalid("value","Value required");t.set(copy(op.get("value")));}
            // The inverse of this step: put back what was there, and expect what this step wrote.
            JSONObject back=new JSONObject().put("op",existed?"set":"remove").put("path",new JSONArray(path.toString()));
            if(existed)back.put("value",copy(before));
            if(kind.equals("set"))back.put("expect",copy(op.get("value")));else back.put("expectAbsent",true);
            inverse.put(back);
            JSONObject done=new JSONObject().put("op",kind).put("path",new JSONArray(path.toString()));
            if(kind.equals("set"))done.put("value",copy(op.get("value")));
            applied.put(done);
        }
        JSONArray reversed=new JSONArray();for(int i=inverse.length()-1;i>=0;i--)reversed.put(inverse.get(i));
        return new Applied(work,reversed,applied,skipped);
    }

    private static List<String> path(JSONArray path)throws JSONException {
        if(path.length()==0||path.length()>MAX_PATH)throw new PhoneConfiguration.Invalid("path","Invalid path");
        List<String> p=new ArrayList<>();
        for(int i=0;i<path.length();i++){Object s=path.get(i);if(!(s instanceof String)||((String)s).isEmpty()||((String)s).length()>180)throw new PhoneConfiguration.Invalid("path","Invalid path");p.add((String)s);}
        if(!p.get(0).equals("widgets")&&!TOP.contains(p.get(0)))throw new PhoneConfiguration.Invalid("path","Unknown setting: "+p.get(0));
        if(p.get(0).equals("touchLayout")&&p.size()!=1)throw new PhoneConfiguration.Invalid("path","Touch arrangement must be changed together");
        if(p.get(0).equals("widgets")&&p.size()<2)throw new PhoneConfiguration.Invalid("path","A widget is needed");
        return p;
    }

    /** A place in the draft that can be read, written or removed. */
    private abstract static class Target {
        abstract boolean exists();
        abstract Object get()throws JSONException;
        abstract void set(Object value)throws JSONException;
        abstract void remove()throws JSONException;
    }

    private static Target locate(JSONObject draft,List<String> p,boolean forSet)throws JSONException {
        if(p.get(0).equals("widgets")){
            JSONArray widgets=draft.getJSONArray("widgets");String key=p.get(1);int at=-1;
            for(int i=0;i<widgets.length();i++)if(key.equals(widgets.getJSONObject(i).optString("key"))){at=i;break;}
            if(p.size()==2){
                final int index=at;
                return new Target(){
                    boolean exists(){return index>=0;}
                    Object get()throws JSONException{return widgets.get(index);}
                    void set(Object v)throws JSONException{
                        JSONObject w=(JSONObject)v;if(!key.equals(w.optString("key")))throw new PhoneConfiguration.Invalid("key","Widget key does not match its path");
                        if(index>=0)widgets.put(index,w);else widgets.put(w);}
                    void remove()throws JSONException{widgets.remove(index);}
                };
            }
            if(at<0)throw gone(p.get(0)+"/"+key);
            return inside(widgets.getJSONObject(at),p.subList(2,p.size()),p);
        }
        return inside(draft,p,p);
    }

    /**
     * The member reached by walking {@code rest}; every step but the last must already exist. A step into an array picks
     * the element whose {@code id} equals the segment, so two devices changing different grocery items or notice-board
     * messages of one list do not overwrite each other. The array itself is still one value when the path stops at it.
     */
    private static Target inside(JSONObject root,List<String> rest,List<String> whole)throws JSONException {
        Object parent=root;
        for(int i=0;i<rest.size()-1;i++){parent=child(parent,rest.get(i));if(parent==null)throw gone(String.join("/",whole));}
        final String name=rest.get(rest.size()-1);
        if(parent instanceof JSONArray){
            final JSONArray list=(JSONArray)parent;final int index=indexOf(list,name);
            return new Target(){
                boolean exists(){return index>=0;}
                Object get()throws JSONException{return list.get(index);}
                void set(Object v)throws JSONException{
                    if(!(v instanceof JSONObject)||!name.equals(((JSONObject)v).optString("id")))throw new PhoneConfiguration.Invalid("id","Item id does not match its path");
                    if(index>=0)list.put(index,v);else list.put(v);}
                void remove(){list.remove(index);}
            };
        }
        final JSONObject owner=(JSONObject)parent;
        return new Target(){
            boolean exists(){return owner.has(name);}
            Object get()throws JSONException{return owner.get(name);}
            void set(Object v)throws JSONException{owner.put(name,v);}
            void remove(){owner.remove(name);}
        };
    }

    private static Object child(Object parent,String name)throws JSONException {
        if(parent instanceof JSONObject){Object v=((JSONObject)parent).opt(name);return v instanceof JSONObject||v instanceof JSONArray?v:null;}
        if(parent instanceof JSONArray){int at=indexOf((JSONArray)parent,name);return at<0?null:((JSONArray)parent).get(at);}
        return null;
    }

    private static int indexOf(JSONArray list,String id){
        for(int i=0;i<list.length();i++){JSONObject o=list.optJSONObject(i);if(o!=null&&id.equals(o.optString("id")))return i;}
        return -1;
    }

    static Object copy(Object value)throws JSONException {
        if(value instanceof JSONObject)return new JSONObject(value.toString());
        if(value instanceof JSONArray)return new JSONArray(value.toString());
        return value;
    }

    /** Structural equality that ignores key order in objects (org.json does not guarantee it). */
    static boolean same(Object a,Object b)throws JSONException {
        if(a instanceof JSONObject&&b instanceof JSONObject){
            JSONObject x=(JSONObject)a,y=(JSONObject)b;if(x.length()!=y.length())return false;
            for(Iterator<String> it=x.keys();it.hasNext();){String k=it.next();if(!y.has(k)||!same(x.get(k),y.get(k)))return false;}return true;}
        if(a instanceof JSONArray&&b instanceof JSONArray){
            JSONArray x=(JSONArray)a,y=(JSONArray)b;if(x.length()!=y.length())return false;
            for(int i=0;i<x.length();i++)if(!same(x.get(i),y.get(i)))return false;return true;}
        if(a instanceof Number&&b instanceof Number)return ((Number)a).doubleValue()==((Number)b).doubleValue();
        return a.equals(b);
    }
}
