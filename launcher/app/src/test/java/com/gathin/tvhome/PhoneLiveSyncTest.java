package com.gathin.tvhome;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Live phone changes: operations and their inverses, the event log with its long poll, the shared undo history. */
public class PhoneLiveSyncTest {
    @Test public void tabletArrangementUndoDoesNotOverwriteAnotherChange() throws Exception {
        JSONObject before=new JSONObject("{\"touchLayout\":{\"order\":[\"a\",\"b\"],\"pages\":{\"a\":0,\"b\":0},\"sizes\":{\"a\":1,\"b\":1}}}");
        JSONArray change=new JSONArray("[{\"op\":\"set\",\"path\":[\"touchLayout\"],\"value\":{\"order\":[\"b\",\"a\"],\"pages\":{\"a\":0,\"b\":0},\"sizes\":{\"a\":1,\"b\":1}}}]");
        PhoneOps.Applied changed=PhoneOps.apply(before,change,false);
        assertTrue(PhoneOps.same(before,PhoneOps.apply(changed.draft,changed.inverse,true).draft));
        changed.draft.getJSONObject("touchLayout").getJSONObject("pages").put("a",1);
        PhoneOps.Applied skipped=PhoneOps.apply(changed.draft,changed.inverse,true);
        assertEquals(1,skipped.skipped.size());assertEquals(1,skipped.draft.getJSONObject("touchLayout").getJSONObject("pages").getInt("a"));
        assertThrows(PhoneConfiguration.Invalid.class,()->PhoneOps.apply(before,new JSONArray("[{\"op\":\"set\",\"path\":[\"touchLayout\",\"order\"],\"value\":[]}]"),false));
    }
    private JSONObject air()throws Exception{return new JSONObject().put(HomeLayout.AIR,PhoneConfiguration.defaultAir());}
    private JSONObject draft()throws Exception{return PhoneConfiguration.snapshot(HomeLayout.firstRun(),air(),8,4);}
    private static JSONArray ops(String... json)throws Exception{JSONArray a=new JSONArray();for(String j:json)a.put(new JSONObject(j));return a;}
    private static String rain(String tail){return "[\"widgets\",\""+HomeLayout.RAIN+"\""+tail+"]";}
    private JSONObject widget(JSONObject draft,String key)throws Exception{JSONArray w=draft.getJSONArray("widgets");for(int i=0;i<w.length();i++)if(w.getJSONObject(i).getString("key").equals(key))return w.getJSONObject(i);return null;}

    @Test public void aSetChangesOneFieldAndTheResultStillValidates()throws Exception {
        HomeLayout before=HomeLayout.firstRun();JSONObject d=draft();
        PhoneOps.Applied a=PhoneOps.apply(d,ops("{\"op\":\"set\",\"path\":"+rain(",\"settings\",\"hours\"")+",\"value\":48}"),false);
        assertEquals(48,widget(a.draft,HomeLayout.RAIN).getJSONObject("settings").getInt("hours"));
        assertNotEquals(48,widget(d,HomeLayout.RAIN).getJSONObject("settings").getInt("hours"));   // the input is never edited
        assertEquals(48,PhoneConfiguration.validate(a.draft,before,air(),Set.of()).layout.rainSettings.get(HomeLayout.RAIN).hours);
    }

    @Test public void theInverseRestoresTheDraftExactlyForSetsRemovesAndAdds()throws Exception {
        JSONObject d=draft();JSONObject notes=new JSONObject(widget(d,HomeLayout.RAIN).toString()).put("key",HomeLayout.RAIN+":2").put("page",1);
        PhoneOps.Applied a=PhoneOps.apply(d,ops(
            "{\"op\":\"set\",\"path\":"+rain(",\"settings\",\"hours\"")+",\"value\":12}",
            "{\"op\":\"set\",\"path\":[\"widgets\",\""+HomeLayout.RAIN+":2\"],\"value\":"+notes+"}",
            "{\"op\":\"remove\",\"path\":"+rain("")+"}",
            "{\"op\":\"set\",\"path\":[\"columns\"],\"value\":10}"),false);
        assertNull(widget(a.draft,HomeLayout.RAIN));assertNotNull(widget(a.draft,HomeLayout.RAIN+":2"));assertEquals(10,a.draft.getInt("columns"));
        PhoneOps.Applied back=PhoneOps.apply(a.draft,a.inverse,true);
        assertTrue(back.skipped.isEmpty());
        assertEquals(d.getInt("columns"),back.draft.getInt("columns"));assertNull(widget(back.draft,HomeLayout.RAIN+":2"));
        assertTrue(PhoneOps.same(widget(d,HomeLayout.RAIN),widget(back.draft,HomeLayout.RAIN)));
        // Redo is the inverse of the undo and brings the change back.
        PhoneOps.Applied again=PhoneOps.apply(back.draft,back.inverse,true);
        assertNull(widget(again.draft,HomeLayout.RAIN));assertEquals(10,again.draft.getInt("columns"));
    }

    @Test public void undoLeavesAnotherDevicesLaterChangeAloneAndSkipsAFieldChangedSince()throws Exception {
        JSONObject d=draft();
        PhoneOps.Applied mine=PhoneOps.apply(d,ops("{\"op\":\"set\",\"path\":"+rain(",\"settings\",\"hours\"")+",\"value\":12}"),false);
        // Another device changes a different field, then the same field.
        PhoneOps.Applied theirs=PhoneOps.apply(mine.draft,ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":10}"),false);
        PhoneOps.Applied undone=PhoneOps.apply(theirs.draft,mine.inverse,true);
        assertEquals("their column change survives",10,undone.draft.getInt("columns"));
        assertTrue(undone.skipped.isEmpty());
        assertNotEquals(12,widget(undone.draft,HomeLayout.RAIN).getJSONObject("settings").getInt("hours"));
        PhoneOps.Applied sameField=PhoneOps.apply(mine.draft,ops("{\"op\":\"set\",\"path\":"+rain(",\"settings\",\"hours\"")+",\"value\":6}"),false);
        PhoneOps.Applied skipped=PhoneOps.apply(sameField.draft,mine.inverse,true);
        assertEquals(List.of("widgets/"+HomeLayout.RAIN+"/settings/hours"),skipped.skipped);
        assertEquals(6,widget(skipped.draft,HomeLayout.RAIN).getJSONObject("settings").getInt("hours"));
    }

    @Test public void aPathNamesAListRecordByItsIdSoTwoDevicesEditingDifferentItemsKeepBoth()throws Exception {
        JSONObject d=draft();
        JSONObject list=new JSONObject().put("id","groceries").put("title","Groceries").put("products",new JSONArray())
            .put("items",new JSONArray().put(new JSONObject().put("id","milk").put("name","Milk").put("note","")).put(new JSONObject().put("id","eggs").put("name","Eggs").put("note","")));
        d.put("groceries",new JSONObject().put("groceries",list));
        // Device A writes a note on the milk; device B (starting from the same list) adds limes. Both reach the list.
        PhoneOps.Applied a=PhoneOps.apply(d,ops("{\"op\":\"set\",\"path\":[\"groceries\",\"groceries\",\"items\",\"milk\",\"note\"],\"value\":\"oat\"}"),false);
        PhoneOps.Applied b=PhoneOps.apply(a.draft,ops("{\"op\":\"set\",\"path\":[\"groceries\",\"groceries\",\"items\",\"limes\"],\"value\":{\"id\":\"limes\",\"name\":\"Limes\",\"note\":\"\"}}"),false);
        JSONArray items=b.draft.getJSONObject("groceries").getJSONObject("groceries").getJSONArray("items");
        assertEquals(3,items.length());assertEquals("oat",items.getJSONObject(0).getString("note"));assertEquals("limes",items.getJSONObject(2).getString("id"));
        // A record is removed by id, and its inverse puts it back.
        PhoneOps.Applied gone=PhoneOps.apply(b.draft,ops("{\"op\":\"remove\",\"path\":[\"groceries\",\"groceries\",\"items\",\"eggs\"]}"),false);
        assertEquals(2,gone.draft.getJSONObject("groceries").getJSONObject("groceries").getJSONArray("items").length());
        PhoneOps.Applied back=PhoneOps.apply(gone.draft,gone.inverse,true);assertTrue(back.skipped.isEmpty());
        assertEquals(3,back.draft.getJSONObject("groceries").getJSONObject("groceries").getJSONArray("items").length());
        // A record whose id does not match its path, or one that is not there, is refused.
        try{PhoneOps.apply(b.draft,ops("{\"op\":\"set\",\"path\":[\"groceries\",\"groceries\",\"items\",\"x\"],\"value\":{\"id\":\"y\"}}"),false);fail();}catch(PhoneConfiguration.Invalid expected){assertEquals("id",expected.field);}
        try{PhoneOps.apply(b.draft,ops("{\"op\":\"set\",\"path\":[\"groceries\",\"groceries\",\"items\",\"nope\",\"note\"],\"value\":\"z\"}"),false);fail();}catch(PhoneConfiguration.Invalid expected){assertEquals("gone",expected.field);}
    }

    @Test public void anEditToSomethingAnotherDeviceDeletedIsRefusedAsGone()throws Exception {
        JSONObject d=draft();
        PhoneOps.Applied removed=PhoneOps.apply(d,ops("{\"op\":\"remove\",\"path\":"+rain("")+"}"),false);
        PhoneConfiguration.Invalid e=assertThrows(PhoneConfiguration.Invalid.class,()->PhoneOps.apply(removed.draft,ops("{\"op\":\"set\",\"path\":"+rain(",\"settings\",\"hours\"")+",\"value\":6}"),false));
        assertEquals("gone",e.field);
        assertEquals("gone",assertThrows(PhoneConfiguration.Invalid.class,()->PhoneOps.apply(removed.draft,ops("{\"op\":\"remove\",\"path\":"+rain("")+"}"),false)).field);
    }

    @Test public void badOperationsAreRefused()throws Exception {
        JSONObject d=draft();
        for(String bad:new String[]{"{\"op\":\"set\",\"path\":[],\"value\":1}","{\"op\":\"set\",\"path\":[\"nothing\"],\"value\":1}","{\"op\":\"wipe\",\"path\":[\"columns\"]}",
                "{\"op\":\"set\",\"path\":[\"widgets\"],\"value\":[]}","{\"op\":\"set\",\"path\":[\"columns\"]}","{\"op\":\"set\",\"path\":[\"widgets\",\"widget:x\"],\"value\":{\"key\":\"widget:y\"}}"})
            assertThrows(bad,PhoneConfiguration.Invalid.class,()->PhoneOps.apply(d,ops(bad),false));
        JSONArray many=new JSONArray();for(int i=0;i<=PhoneOps.MAX_OPS;i++)many.put(new JSONObject("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":8}"));
        assertThrows(PhoneConfiguration.Invalid.class,()->PhoneOps.apply(d,many,false));
        assertThrows(PhoneConfiguration.Invalid.class,()->PhoneOps.apply(d,new JSONArray(),false));
    }

    @Test public void historyMergesADragKeepsTwentyAndSurvivesASave()throws Exception {
        PhoneUndoHistory h=new PhoneUndoHistory();JSONObject d=draft();long t=1000;
        JSONArray size1=ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":9}"),size2=ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":10}");
        PhoneOps.Applied a=PhoneOps.apply(d,size1,false),b=PhoneOps.apply(a.draft,size2,false);
        h.record("Pixel","Change grid",size1,a.inverse,t);h.record("Pixel","Change grid",size2,b.inverse,t+1000);
        assertEquals("a drag is one entry",1,h.undoCount());
        assertEquals("the earliest inverse is kept",8,h.peekUndo("Pixel").inverse.getJSONObject(0).getInt("value"));
        h.record("Tablet","Change grid",size2,b.inverse,t+2000);assertEquals("another device never merges",2,h.undoCount());
        h.record("Tablet","Change grid",size1,a.inverse,t+2000+PhoneUndoHistory.MERGE_MS+1);assertEquals("after the window it is a new entry",3,h.undoCount());
        for(int i=0;i<30;i++)h.record("Pixel","Move "+i,ops("{\"op\":\"set\",\"path\":[\"rows\"],\"value\":"+(5+i%3)+"}"),a.inverse,t+100_000+i*10_000L);
        assertEquals(PhoneUndoHistory.MAX,h.undoCount());
        PhoneUndoHistory loaded=PhoneUndoHistory.load(h.save());
        assertEquals(h.undoCount(),loaded.undoCount());assertEquals(h.peekUndo(null).label,loaded.peekUndo(null).label);
        assertEquals("Move 29",loaded.json().getJSONArray("undo").getJSONObject(0).getString("label"));
    }

    @Test public void undoIsPerDeviceAndTheTVCanUndoTheNewestOfAnyone()throws Exception {
        PhoneUndoHistory h=new PhoneUndoHistory();JSONObject d=draft();
        JSONArray cols=ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":10}"),rows=ops("{\"op\":\"set\",\"path\":[\"rows\"],\"value\":6}");
        PhoneOps.Applied a=PhoneOps.apply(d,cols,false),b=PhoneOps.apply(a.draft,rows,false);
        h.record("Pixel","Change grid",cols,a.inverse,0);h.record("Tablet","Change rows",rows,b.inverse,100_000);
        assertEquals("Pixel undoes its own change, not the Tablet's newer one","Change grid",h.peekUndo("Pixel").label);
        assertEquals("the TV remote undoes the newest by anyone","Change rows",h.peekUndo(null).label);
        assertNull(h.peekUndo("Nobody"));
        PhoneHistoryEntryCheck.undoAndRedo(h,b.draft);
    }

    @Test public void aNewChangeClearsOnlyThatDevicesRedo()throws Exception {
        PhoneUndoHistory h=new PhoneUndoHistory();JSONObject d=draft();
        JSONArray cols=ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":10}"),rows=ops("{\"op\":\"set\",\"path\":[\"rows\"],\"value\":6}");
        PhoneOps.Applied a=PhoneOps.apply(d,cols,false),b=PhoneOps.apply(a.draft,rows,false);
        h.record("Pixel","Change grid",cols,a.inverse,0);h.record("Tablet","Change rows",rows,b.inverse,100_000);
        PhoneUndoHistory.Entry mine=h.peekUndo("Pixel"),theirs=h.peekUndo("Tablet");
        h.undone(mine,PhoneOps.apply(b.draft,mine.inverse,true).inverse,200_000);h.undone(theirs,PhoneOps.apply(b.draft,theirs.inverse,true).inverse,200_001);
        assertEquals(2,h.redoCount());
        h.record("Pixel","Change grid",ops("{\"op\":\"set\",\"path\":[\"columns\"],\"value\":12}"),a.inverse,300_000);
        assertNull("Pixel's redo is gone",h.peekRedo("Pixel"));assertNotNull("Tablet's redo stays",h.peekRedo("Tablet"));
    }

    private static PhoneChangeLog.Event event(long rev){return new PhoneChangeLog.Event(rev,"ops","Pixel","Change grid","op"+rev,new JSONArray(),rev);}

    @Test public void aHeldRequestIsAnsweredTheMomentAChangeIsAppended()throws Exception {
        PhoneChangeLog log=new PhoneChangeLog();log.append(event(40));AtomicLong revision=new AtomicLong(40);   // this phone is up to date: it holds the newest event
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try{
            CountDownLatch waiting=new CountDownLatch(1);
            Future<PhoneChangeLog.Reply> held=pool.submit(()->{waiting.countDown();return log.since(40,revision::get,30_000);});
            waiting.await();
            revision.set(41);log.append(event(41));
            PhoneChangeLog.Reply reply=held.get(10,TimeUnit.SECONDS);   // a failure guard; the answer comes from the append
            assertFalse(reply.snapshot);assertEquals(41,reply.revision);assertEquals(1,reply.events.size());assertEquals("op41",reply.events.get(0).operation);
        }finally{pool.shutdownNow();}
    }

    @Test public void nothingNewAnswersEmptyAfterTheHoldAndAGapOrAnOldRevisionAsksForASnapshot()throws Exception {
        PhoneChangeLog log=new PhoneChangeLog();
        PhoneChangeLog.Reply quiet=log.since(5,()->5,20);assertTrue(quiet.events.isEmpty());assertFalse(quiet.snapshot);
        log.append(event(6));log.append(event(8));   // revision 7 changed without being logged
        assertTrue("a gap in the log",log.since(5,()->8,0).snapshot);
        assertTrue("event 7 is missing after 6, so this is a gap too",log.since(6,()->8,0).snapshot);
        PhoneChangeLog whole=new PhoneChangeLog();whole.append(event(6));whole.append(event(7));
        PhoneChangeLog.Reply part=whole.since(5,()->7,0);assertFalse(part.snapshot);assertEquals(2,part.events.size());
        for(long r=9;r<9+PhoneChangeLog.CAP+10;r++)log.append(event(r));
        long head=9+PhoneChangeLog.CAP+9;
        assertTrue("older than the log keeps",log.since(10,()->head,0).snapshot);
        PhoneChangeLog.Reply recent=log.since(head-3,()->head,0);assertFalse(recent.snapshot);assertEquals(3,recent.events.size());
        assertTrue("after a restart the log is empty but the TV is ahead",new PhoneChangeLog().since(1,()->9,0).snapshot);
    }

    @Test public void closingTheLinkReleasesHeldRequests()throws Exception {
        PhoneChangeLog log=new PhoneChangeLog();ExecutorService pool=Executors.newSingleThreadExecutor();
        try{
            CountDownLatch waiting=new CountDownLatch(1);
            Future<PhoneChangeLog.Reply> held=pool.submit(()->{waiting.countDown();return log.since(1,()->1,60_000);});
            waiting.await();log.closeAll();
            assertTrue(held.get(10,TimeUnit.SECONDS).events.isEmpty());
        }finally{pool.shutdownNow();}
    }

    @Test public void fiveDevicesHoldingEventRequestsDoNotStarveAnotherRequest()throws Exception {
        PhoneEditorSession session=new PhoneEditorSession(System::currentTimeMillis);
        CountDownLatch holding=new CountDownLatch(4);   // four held requests are in: the old pool was full
        PhoneEditorServer server=new PhoneEditorServer("127.0.0.1",0,new PhoneEditorServer.Host(){
            public JSONObject command(String p,JSONObject body,String credential)throws Exception{if(p.equals("/api/events")){holding.countDown();Thread.sleep(3000);}return new JSONObject().put("ok",true);}
            public void pairing(String request,String code){}
        },session,Map.of("/","Editor".getBytes(StandardCharsets.UTF_8)));
        server.open();
        ExecutorService phones=Executors.newFixedThreadPool(6);
        try{
            String token=session.request("");session.approve(token,true);
            for(int i=0;i<6;i++)phones.submit(()->post(server.url(),"/api/events",token));   // each device holds one request open
            assertTrue(holding.await(5,TimeUnit.SECONDS));
            long began=System.nanoTime();assertEquals(200,post(server.url(),"/api/status",token));
            long millis=(System.nanoTime()-began)/1_000_000;
            assertTrue("another request waited "+millis+" ms behind held ones",millis<1500);
        }finally{phones.shutdownNow();server.stop();}
    }

    private int post(String url,String path,String token)throws Exception {
        URL target=new URL(url);byte[] bytes="{\"since\":1}".getBytes(StandardCharsets.UTF_8);
        try(Socket socket=new Socket(target.getHost(),target.getPort())){
            socket.setSoTimeout(5000);OutputStream out=socket.getOutputStream();
            out.write(("POST "+path+" HTTP/1.1\r\nHost: "+target.getAuthority()+"\r\nOrigin: "+url+"\r\nContent-Type: application/json\r\nX-Homeboard-Session: "+token+"\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(bytes);out.flush();
            return Integer.parseInt(new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)).readLine().split(" ")[1]);
        }
    }

    @Test public void waitingForEventsNeverKeepsAnIdlePhoneAttachedButAChangeDoes()throws Exception {
        AtomicLong time=new AtomicLong();
        for(String path:List.of("/api/events","/api/ops")){
            PhoneEditorSession session=new PhoneEditorSession(time::get);
            PhoneEditorServer server=new PhoneEditorServer("127.0.0.1",0,new PhoneEditorServer.Host(){
                public JSONObject command(String p,JSONObject body,String credential)throws Exception{return new JSONObject().put("ok",true);}
                public void pairing(String request,String code){}
            },session,Map.of("/","Editor".getBytes(StandardCharsets.UTF_8)));
            server.open();
            try{
                String token=session.request("");session.approve(token,true);long start=time.get();
                time.set(start+PhoneEditorSession.IDLE-1000);assertEquals(path,200,post(server.url(),path,token));
                time.set(start+PhoneEditorSession.IDLE+1);
                // Polling for events is not activity, so the original expiry stands; a change is activity and moves it.
                assertEquals(path,path.equals("/api/events")?403:200,post(server.url(),path,token));
            }finally{server.stop();}
        }
    }

    /** Undo then redo one entry, as the TV does for a phone's Undo and Redo buttons. */
    static final class PhoneHistoryEntryCheck {
        static void undoAndRedo(PhoneUndoHistory h,JSONObject current)throws Exception {
            PhoneUndoHistory.Entry e=h.peekUndo("Pixel");int undoBefore=h.undoCount();
            PhoneOps.Applied undone=PhoneOps.apply(current,e.inverse,true);h.undone(e,undone.inverse,1);
            assertEquals(undoBefore-1,h.undoCount());assertEquals(1,h.redoCount());assertNotEquals(current.getInt("columns"),undone.draft.getInt("columns"));
            PhoneUndoHistory.Entry r=h.peekRedo("Pixel");PhoneOps.Applied redone=PhoneOps.apply(undone.draft,r.inverse,true);h.redone(r,redone.inverse,2);
            assertEquals(current.getInt("columns"),redone.draft.getInt("columns"));assertEquals(undoBefore,h.undoCount());assertEquals(0,h.redoCount());
        }
    }
}
