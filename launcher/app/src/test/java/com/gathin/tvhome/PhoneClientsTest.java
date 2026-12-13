package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Several devices on one TV (docs/plans/2026-12-12-live-sync-multi-client.md, decision 5). */
public class PhoneClientsTest {
    private static String join(PhoneEditorSession s,AtomicLong time,String name){
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);String token=s.request("",name);assertTrue(s.approve(token,true));return token;
    }

    @Test public void aDeviceThatSaysDoneLeavesAloneAndTheOthersStayConnected(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        String a=join(s,time,"A"),b=join(s,time,"B");
        assertEquals(1,s.leave(a));assertFalse(s.authorized(a,false));assertTrue(s.authorized(b,false));
        assertEquals("leaving twice, or with an unknown token, changes nothing",1,s.leave(a));assertEquals(1,s.leave("nobody"));
        assertEquals(0,s.leave(b));
    }

    @Test public void fiveDevicesConnectTheSixthIsRefusedAndDisconnectingFreesASlot(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        List<String> tokens=new ArrayList<>();for(int i=0;i<PhoneEditorSession.MAX_CLIENTS;i++)tokens.add(join(s,time,"Device"+i));
        assertEquals(PhoneEditorSession.MAX_CLIENTS,s.clientCount());
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);String sixth=s.request("","Sixth");assertFalse("the TV is full",s.approve(sixth,true));assertEquals("the page is told why","full",s.reason(sixth));assertFalse(s.authorized(sixth,false));
        for(String t:tokens)assertTrue(s.authorized(t,false));
        assertTrue(s.disconnect(s.clients().get(0).tag));assertFalse(s.authorized(tokens.get(0),false));assertTrue(s.authorized(tokens.get(1),false));
        assertEquals(PhoneEditorSession.MAX_CLIENTS-1,s.clientCount());
        assertFalse(s.disconnect("zzzz"));
        join(s,time,"Sixth");assertEquals(PhoneEditorSession.MAX_CLIENTS,s.clientCount());
    }

    @Test public void eachDeviceHasItsOwnIdleClockAndTheLinkStaysWhileAnyIsActive(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        String a=join(s,time,"Pixel"),b=join(s,time,"Tablet");
        time.addAndGet(PhoneEditorSession.IDLE-1000);assertTrue(s.authorized(b,true));   // Tablet makes a change; Pixel does not
        time.addAndGet(2000);
        assertFalse("Pixel idle for 15 minutes is dropped",s.authorized(a,false));assertTrue("Tablet stays",s.authorized(b,false));
        assertEquals("expired",s.status(a));assertEquals("approved",s.status(b));assertTrue(s.running());
        assertEquals(0,s.remaining(a));assertTrue(s.remaining(b)>PhoneEditorSession.IDLE-5000);
        time.addAndGet(PhoneEditorSession.IDLE);assertFalse("nobody active: the link closes",s.running());
    }

    @Test public void statusPollingTouchesNobody(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        String a=join(s,time,"Pixel");long expiry=time.get()+PhoneEditorSession.IDLE;
        time.set(expiry-1);assertEquals("approved",s.status(a));assertTrue(s.authorized(a,false));time.set(expiry);assertEquals("expired",s.status(a));
    }

    @Test public void namesAreUniqueAndCodesBelongToTheirRequest(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        String a=join(s,time,"Pixel"),b=join(s,time,"Pixel");
        assertEquals("Pixel",s.name(a));assertEquals("a second Pixel is told apart","Pixel 2",s.name(b));assertEquals("",s.name("nobody"));
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);String x=s.request("","iPad");time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);String y=s.request("","Mac");
        assertEquals("iPad",s.pendingName(x));assertEquals("Mac",s.pendingName(y));assertEquals(6,s.code(x).length());assertEquals(6,s.code(y).length());
        assertEquals("",s.code("unknown"));
        assertTrue(s.approve(y,true));assertFalse("approving one leaves the other waiting",s.authorized(x,false));assertTrue(s.pending(x));
    }

    @Test public void atMostThreeDevicesWaitAndRequestsAreSpacedOut(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        for(int i=0;i<PhoneEditorSession.MAX_PENDING;i++){time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);s.request("","D"+i);}
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);assertThrows(IllegalArgumentException.class,()->s.request("","Fourth"));
        assertThrows("two requests in the same moment",IllegalArgumentException.class,()->{s.request("","x");s.request("","y");});
        time.addAndGet(PhoneEditorSession.PENDING);String fresh=s.request("","After expiry");assertEquals("After expiry",s.pendingName(fresh));
    }

    @Test public void theInvitationStaysValidAndAWrongOneIsRefused(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);String invitation=s.invitation();
        join(s,time,"A");time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);assertNotNull(s.request(invitation,"B"));
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);assertThrows(IllegalArgumentException.class,()->s.request("not-the-invitation","C"));
    }

    @Test public void aDeviceThatScannedTheCodeIsConnectedAtOnceAndTheCodeChanges(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);String scanned=s.invitation();
        String a=s.join(scanned,"Pixel");
        assertTrue("no Allow step",s.authorized(a,false));assertEquals("approved",s.status(a));assertEquals("Pixel",s.name(a));
        assertNotEquals("a photo of the code is dead once anyone used it",scanned,s.invitation());
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);
        assertThrows("the old code no longer works",IllegalArgumentException.class,()->s.join(scanned,"Tablet"));
        String b=s.join(s.invitation(),"Tablet");assertTrue(s.authorized(b,false));assertEquals(2,s.clientCount());
    }

    @Test public void aDeviceWithoutTheInvitationStillWaitsForAnAllowOnTheTv(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        assertThrows("joining needs the invitation",IllegalArgumentException.class,()->s.join("","Typed by hand"));
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);
        String request=s.request("","Typed by hand");assertEquals("pending",s.status(request));assertFalse(s.authorized(request,false));
        assertTrue(s.approve(request,true));assertTrue(s.authorized(request,false));
    }

    @Test public void aSixthDeviceThatScannedTheCodeIsTurnedAwayWithTheReasonFull(){
        AtomicLong time=new AtomicLong();PhoneEditorSession s=new PhoneEditorSession(time::get);
        for(int i=0;i<PhoneEditorSession.MAX_CLIENTS;i++){time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);assertTrue(s.authorized(s.join(s.invitation(),"D"+i),false));}
        time.addAndGet(PhoneEditorSession.REQUEST_GAP+1);String code=s.invitation();
        String sixth=s.join(code,"Sixth");
        assertFalse(s.authorized(sixth,false));assertEquals("expired",s.status(sixth));assertEquals("full",s.reason(sixth));
        assertEquals("a refused device does not use up the code",code,s.invitation());
    }

    @Test public void deviceNamesComeFromThePageOrTheBrowserAndAreCleaned(){
        assertEquals("Will's Pixel",PhoneEditorSession.deviceName("Will's Pixel","anything"));
        String cleaned=PhoneEditorSession.deviceName("  Pixel <b>8</b> Pro  ",null);assertFalse(cleaned.contains("<")||cleaned.contains(">")||cleaned.contains("/"));assertTrue(cleaned.startsWith("Pixel"));
        assertEquals(24,PhoneEditorSession.deviceName("x".repeat(80),"").length());
        assertEquals("iPhone",PhoneEditorSession.deviceName("","Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)"));
        assertEquals("Android phone",PhoneEditorSession.deviceName("","Mozilla/5.0 (Linux; Android 14; K) Chrome/120 Mobile Safari/537.36"));
        assertEquals("Android tablet",PhoneEditorSession.deviceName("","Mozilla/5.0 (Linux; Android 11; K) Chrome/120 Safari/537.36"));
        assertEquals("Device",PhoneEditorSession.deviceName(null,null));
    }
}
