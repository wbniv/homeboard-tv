package com.gathin.tvhome;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrelloEnrollmentStatusTest {
    private static byte[] mac(byte[] key, String text) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));
        return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
    }
    private static String b64(byte[] bytes){return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    @Test public void repliesAreBoundToRequestAndTerminalState() throws Exception {
        byte[] secret=new byte[32];String session=b64(new byte[16]),nonce=b64(new byte[]{1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0});
        byte[] key=mac(secret,"homeboard-trello-status-v1");long[] now={100};
        TrelloEnrollmentStatus status=new TrelloEnrollmentStatus(secret,session,()->now[0]);
        String signature=b64(mac(key,"query|"+session+"|"+nonce));
        assertThrows(GeneralSecurityException.class,()->status.query(session,nonce,b64(new byte[32])));
        assertThrows(GeneralSecurityException.class,()->status.query(b64(new byte[]{2,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0}),nonce,signature));
        TrelloEnrollmentStatus.Reply pending=status.query(session,nonce,signature);
        assertEquals("pending",pending.state);assertEquals(b64(mac(key,"reply|"+session+"|"+nonce+"|pending")),pending.signature);
        status.finish(TrelloEnrollmentStatus.State.CONNECTED);status.finish(TrelloEnrollmentStatus.State.FAILED);
        TrelloEnrollmentStatus.Reply connected=status.query(session,nonce,signature);
        assertEquals("connected",connected.state);assertEquals(b64(mac(key,"reply|"+session+"|"+nonce+"|connected")),connected.signature);
        assertNotEquals(pending.signature,connected.signature);
        now[0]+=300000;assertThrows(GeneralSecurityException.class,()->status.query(session,nonce,signature));
    }
    @Test public void closeAndQueryLimitInvalidateCapability() throws Exception {
        byte[] secret=new byte[32];String session=b64(new byte[16]),nonce=session;
        String signature=b64(mac(mac(secret,"homeboard-trello-status-v1"),"query|"+session+"|"+nonce));
        TrelloEnrollmentStatus status=new TrelloEnrollmentStatus(secret,session,()->0L);
        for(int i=0;i<180;i++)status.query(session,nonce,signature);
        assertThrows(GeneralSecurityException.class,()->status.query(session,nonce,signature));
        TrelloEnrollmentStatus closed=new TrelloEnrollmentStatus(secret,session,()->0L);closed.close();
        assertThrows(GeneralSecurityException.class,()->closed.query(session,nonce,signature));
    }
}
