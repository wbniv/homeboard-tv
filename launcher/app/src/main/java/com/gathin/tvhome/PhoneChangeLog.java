package com.gathin.tvhome;

import org.json.*;
import java.util.*;

/**
 * What changed on the TV, newest last, so every connected phone can follow it
 * (docs/plans/2026-12-12-live-sync-multi-client.md, decision 3). One event per committed revision. A device holds
 * {@link #since} open (a long poll) and is answered the moment a change is {@link #append appended}. The log keeps
 * {@link #CAP} events and is not saved: after a TV restart or a long absence a device gets {@code snapshot} and
 * reloads the full state instead.
 */
final class PhoneChangeLog {
    static final int CAP=200;

    static final class Event {
        final long revision,at;final String kind,who,label,operation;final JSONArray ops;
        /** @param kind "ops" (a phone change), "undo", "redo", or "tv" (made on the TV itself: no operations, reload). */
        Event(long revision,String kind,String who,String label,String operation,JSONArray ops,long at){
            this.revision=revision;this.kind=kind;this.who=who;this.label=label;this.operation=operation;this.ops=ops;this.at=at;}
        JSONObject json()throws JSONException {
            JSONObject o=new JSONObject().put("revision",revision).put("kind",kind).put("who",who).put("label",label).put("at",at);
            if(operation!=null)o.put("operation",operation);if(ops!=null)o.put("ops",ops);return o;
        }
    }

    /** The answer to {@link #since}. */
    static final class Reply {
        final List<Event> events;final long revision;final boolean snapshot;
        Reply(List<Event> e,long r,boolean s){events=e;revision=r;snapshot=s;}
        JSONObject json()throws JSONException {
            JSONArray list=new JSONArray();for(Event e:events)list.put(e.json());
            return new JSONObject().put("events",list).put("revision",revision).put("snapshot",snapshot);
        }
    }

    private final ArrayDeque<Event> events=new ArrayDeque<>();
    private long closedAt=-1;

    synchronized void append(Event event){
        events.addLast(event);while(events.size()>CAP)events.removeFirst();
        notifyAll();
    }

    /** The device is at the newest logged event and the TV's revision is ahead of it. Caller holds the lock. */
    private boolean appendOnItsWay(long revision,long now){return now>revision&&!events.isEmpty()&&events.peekLast().revision==revision;}

    /** Wakes every waiting request now (the phone link is closing) so none outlives the session. */
    synchronized void closeAll(){closedAt=System.nanoTime();notifyAll();}

    /**
     * Events after {@code revision}. When there are none yet, waits up to {@code waitMillis} for one. {@code current}
     * is asked again after each wake, because the TV's revision also moves for changes that are never logged.
     * {@code snapshot} is true when the events after {@code revision} are not all here.
     */
    synchronized Reply since(long revision,java.util.function.LongSupplier current,long waitMillis)throws InterruptedException {
        long deadline=System.nanoTime()+waitMillis*1_000_000L;
        long now=current.getAsLong();
        // The TV moves its revision first and appends the event a moment later, so "the TV is ahead and the log has nothing newer than
        // this device" can mean the append is on its way. The device holds the newest event, so keep waiting: the append wakes this.
        // (An empty log is different: after a restart the TV is ahead for good, and the answer is a snapshot at once.) A change that
        // is never logged is still caught, as a snapshot when the hold ends or when the next event shows the gap.
        while((now<=revision||appendOnItsWay(revision,now))&&closedAt<0){
            long left=(deadline-System.nanoTime())/1_000_000L;
            if(left<=0)break;
            wait(left);now=current.getAsLong();
        }
        if(now<=revision)return new Reply(Collections.emptyList(),now,false);
        List<Event> after=new ArrayList<>();
        for(Event e:events)if(e.revision>revision)after.add(e);
        boolean whole=after.size()==now-revision;
        for(int i=0;whole&&i<after.size();i++)if(after.get(i).revision!=revision+1+i)whole=false;
        return whole?new Reply(after,now,false):new Reply(Collections.emptyList(),now,true);
    }
}
