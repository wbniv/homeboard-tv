package com.gathin.tvhome;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import static org.junit.Assert.*;

public class TrelloBoardClientTest {
    static final class Fake extends HttpURLConnection {
        final int status; final String body; String authorization;
        Fake(URL url,int status,String body){super(url);this.status=status;this.body=body;}
        @Override public void disconnect(){} @Override public boolean usingProxy(){return false;} @Override public void connect(){}
        @Override public int getResponseCode(){return status;}
        @Override public void setRequestProperty(String key,String value){if(key.equals("Authorization"))authorization=value;}
        @Override public InputStream getInputStream(){return new ByteArrayInputStream(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    }
    @Test public void usesHeaderAndJoinsBoard() throws Exception {
        Fake[] captured=new Fake[1]; TrelloBoardClient client=new TrelloBoardClient(url -> captured[0]=new Fake(url,200,
            "{\"id\":\"abc\",\"name\":\"Board\",\"lists\":[{\"id\":\"l\",\"name\":\"Now\",\"pos\":1,\"closed\":false}],\"cards\":[{\"id\":\"c\",\"name\":\"Work\",\"idList\":\"l\",\"pos\":1}]}"));
        TrelloBoardSnapshot board=client.fetch("FqLtsSHz","abcdefgh","12345678");
        assertEquals("Work",board.lists.get(0).cards.get(0).name);
        assertFalse(captured[0].getURL().toString().contains("12345678"));
        assertTrue(captured[0].authorization.contains("12345678"));
        assertTrue(captured[0].getURL().getQuery().contains("lists=all"));
    }
    @Test public void errorsAreNotEmptyBoards() throws Exception {
        for (int code:new int[]{302,401,403,404,429,500}) {
            TrelloBoardClient client=new TrelloBoardClient(url->new Fake(url,code,""));
            TrelloBoardClient.Failure failure=assertThrows(TrelloBoardClient.Failure.class,()->client.fetch("FqLtsSHz","abcdefgh","12345678"));
            assertEquals(code==401||code==403?TrelloBoardClient.Failure.Reason.AUTHORIZATION:code==404?TrelloBoardClient.Failure.Reason.BOARD_NOT_FOUND:code==429?TrelloBoardClient.Failure.Reason.RATE_LIMIT:TrelloBoardClient.Failure.Reason.UNAVAILABLE,failure.reason);
        }
        assertThrows(IllegalArgumentException.class,()->new TrelloBoardClient().fetch("../../x","abcdefgh","12345678"));
    }
    @Test public void refusesRedirectsAndUsesBoundedTimeouts() throws Exception {
        Fake[] captured=new Fake[1];
        TrelloBoardClient client=new TrelloBoardClient(url->captured[0]=new Fake(url,302,""));
        assertThrows(TrelloBoardClient.Failure.class,()->client.fetch("FqLtsSHz","abcdefgh","12345678"));
        assertFalse(captured[0].getInstanceFollowRedirects());
        assertEquals(10000,captured[0].getConnectTimeout());
        assertEquals(15000,captured[0].getReadTimeout());
        assertEquals("https",captured[0].getURL().getProtocol());
    }
    @Test public void refusesOversizedResponse() throws Exception {
        String oversized=" ".repeat(TrelloBoardClient.MAX_RESPONSE_BYTES+1);
        TrelloBoardClient client=new TrelloBoardClient(url->new Fake(url,200,oversized));
        TrelloBoardClient.Failure failure=assertThrows(TrelloBoardClient.Failure.class,()->client.fetch("FqLtsSHz","abcdefgh","12345678"));
        assertEquals(TrelloBoardClient.Failure.Reason.INVALID_RESPONSE,failure.reason);
    }
}
