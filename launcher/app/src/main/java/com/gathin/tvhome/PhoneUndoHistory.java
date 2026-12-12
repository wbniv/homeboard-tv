package com.gathin.tvhome;

import org.json.*;
import java.util.*;

/**
 * The undo and redo history for live phone changes (docs/plans/2026-12-12-live-sync-multi-client.md, decision 4).
 * One list for the TV, but undo is per device: a device takes back its own newest change, the TV remote (who =
 * null) takes back the newest change by anyone; redo puts back the device's last undone change until that device
 * changes something else. Entries hold inverse operations ({@link PhoneOps}), not whole earlier states. Consecutive changes by one device to the
 * same fields within {@link #MERGE_MS} become one entry, so a slider drag is one undo. Saved as JSON with the TV's
 * settings and kept to {@link #MAX} entries.
 */
final class PhoneUndoHistory {
    static final int MAX=20;
    static final long MERGE_MS=5_000;

    static final class Entry {
        final String who,label,fields;final JSONArray inverse;final long at;
        /** @param fields the changed paths joined, used only to decide whether two changes merge */
        Entry(String who,String label,String fields,JSONArray inverse,long at){this.who=who;this.label=label;this.fields=fields;this.inverse=inverse;this.at=at;}
        JSONObject json()throws JSONException {return new JSONObject().put("who",who).put("label",label).put("fields",fields).put("inverse",inverse).put("at",at);}
        static Entry parse(JSONObject o)throws JSONException {return new Entry(o.getString("who"),o.getString("label"),o.getString("fields"),o.getJSONArray("inverse"),o.getLong("at"));}
    }

    private final ArrayList<Entry> undo=new ArrayList<>(),redo=new ArrayList<>();

    /** The paths an operation list touches, in one stable string. */
    static String fieldsOf(JSONArray ops)throws JSONException {
        TreeSet<String> paths=new TreeSet<>();for(int i=0;i<ops.length();i++)paths.add(ops.getJSONObject(i).getJSONArray("path").toString());
        return String.join("|",paths);
    }

    /** Records a new change; this clears the same device's redo slot. The earlier inverse is kept when the change merges. */
    synchronized void record(String who,String label,JSONArray ops,JSONArray inverse,long now)throws JSONException {
        String fields=fieldsOf(ops);redo.removeIf(e->e.who.equals(who));
        if(!undo.isEmpty()){
            Entry last=undo.get(undo.size()-1);
            if(last.who.equals(who)&&last.fields.equals(fields)&&now-last.at<=MERGE_MS){undo.set(undo.size()-1,new Entry(who,label,fields,last.inverse,now));return;}
        }
        undo.add(new Entry(who,label,fields,inverse,now));while(undo.size()>MAX)undo.remove(0);
    }

    /** The newest change by {@code who}, or by anyone when {@code who} is null. */
    synchronized Entry peekUndo(String who){for(int i=undo.size()-1;i>=0;i--)if(who==null||undo.get(i).who.equals(who))return undo.get(i);return null;}
    synchronized Entry peekRedo(String who){for(int i=redo.size()-1;i>=0;i--)if(who==null||redo.get(i).who.equals(who))return redo.get(i);return null;}

    /** After applying {@code entry}'s inverse: the entry leaves the undo list and its reverse waits in the redo slot. */
    synchronized void undone(Entry entry,JSONArray reverse,long now)throws JSONException {
        if(!undo.remove(entry))return;redo.add(new Entry(entry.who,entry.label,entry.fields,reverse,now));
    }

    /** After applying a redo entry: it returns to the undo list. */
    synchronized void redone(Entry entry,JSONArray reverse,long now)throws JSONException {
        if(!redo.remove(entry))return;undo.add(new Entry(entry.who,entry.label,entry.fields,reverse,now));while(undo.size()>MAX)undo.remove(0);
    }

    /** Forgets an entry whose inverse can no longer be applied at all. */
    synchronized void drop(Entry entry){undo.remove(entry);redo.remove(entry);}

    synchronized int undoCount(){return undo.size();}
    synchronized int redoCount(){return redo.size();}

    /** Newest first, as the history page lists it. */
    synchronized JSONObject json()throws JSONException {
        JSONArray u=new JSONArray(),r=new JSONArray();
        for(int i=undo.size()-1;i>=0;i--)u.put(undo.get(i).json());
        for(int i=redo.size()-1;i>=0;i--)r.put(redo.get(i).json());
        return new JSONObject().put("undo",u).put("redo",r);
    }

    /** What is stored: oldest first, so it reads back in the same order. */
    synchronized String save()throws JSONException {
        JSONArray u=new JSONArray(),r=new JSONArray();for(Entry e:undo)u.put(e.json());for(Entry e:redo)r.put(e.json());
        return new JSONObject().put("undo",u).put("redo",r).toString();
    }

    static PhoneUndoHistory load(String saved)throws JSONException {
        PhoneUndoHistory h=new PhoneUndoHistory();if(saved==null||saved.isEmpty())return h;
        JSONObject o=new JSONObject(saved);
        JSONArray u=o.getJSONArray("undo"),r=o.getJSONArray("redo");
        for(int i=0;i<u.length();i++)h.undo.add(Entry.parse(u.getJSONObject(i)));
        for(int i=0;i<r.length();i++)h.redo.add(Entry.parse(r.getJSONObject(i)));
        return h;
    }
}
