package com.gathin.tvhome;

import org.junit.Test;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.Assert.*;

public class TrelloEnrollmentServerTest {
    static String enc(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static int post(int port,String origin,String body) throws Exception {
        return post(port,origin,"/enroll",body);
    }
    static int post(int port,String origin,String path,String body) throws Exception {
        return Integer.parseInt(postResponse(port,origin,path,body).split(" ")[1]);
    }
    static String postResponse(int port,String origin,String path,String body) throws Exception {
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        try(java.net.Socket socket=new java.net.Socket("127.0.0.1",port)){
            socket.setSoTimeout(2000);java.io.OutputStream out=socket.getOutputStream();
            String headers="POST "+path+" HTTP/1.1\r\nHost: 127.0.0.1:"+port+"\r\nOrigin: "+origin+"\r\nContent-Type: application/json\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\n\r\n";
            out.write(headers.getBytes(StandardCharsets.US_ASCII));out.write(bytes);out.flush();
            return new String(socket.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    @Test public void onlyTrustedOriginAndAuthenticatedOneUsePayloadAreAccepted() throws Exception {
        int port;try(ServerSocket socket=new ServerSocket(0)){port=socket.getLocalPort();}
        TrelloEnrollmentSession session=new TrelloEnrollmentSession();AtomicReference<TrelloCredentialStore.Credentials> received=new AtomicReference<>();
        TrelloEnrollmentServer server=new TrelloEnrollmentServer("127.0.0.1",port,"https://setup.example",session,received::set);
        byte[] key=Base64.getUrlDecoder().decode(session.qrSecret()),iv=new byte[12];new SecureRandom().nextBytes(iv);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(Base64.getUrlDecoder().decode(session.id()));
        String encrypted=enc(cipher.doFinal("{\"board\":\"FqLtsSHz\",\"key\":\"abcdefgh\",\"token\":\"12345678\"}".getBytes(StandardCharsets.UTF_8)));
        String body="{\"session\":\""+session.id()+"\",\"iv\":\""+enc(iv)+"\",\"ciphertext\":\""+encrypted+"\"}";
        try{server.start(2000,false);assertEquals(403,post(port,"https://evil.example",body));assertNull(received.get());
            assertEquals(200,post(port,"https://setup.example",body));assertEquals("FqLtsSHz",received.get().board);
            assertEquals(403,post(port,"https://setup.example",body));
            javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));
            byte[] statusKey=mac.doFinal("homeboard-trello-status-v1".getBytes(StandardCharsets.UTF_8));
            String nonce=enc(new byte[16]);mac.init(new SecretKeySpec(statusKey,"HmacSHA256"));
            String signature=enc(mac.doFinal(("query|"+session.id()+"|"+nonce).getBytes(StandardCharsets.UTF_8)));
            String query="{\"session\":\""+session.id()+"\",\"nonce\":\""+nonce+"\",\"signature\":\""+signature+"\"}";
            assertEquals(403,post(port,"https://evil.example","/status",query));
            assertEquals(400,post(port,"https://setup.example","/status",query.replace(signature,enc(new byte[32]))));
            server.finish(TrelloEnrollmentStatus.State.CONNECTED);
            String response=postResponse(port,"https://setup.example","/status",query);
            assertEquals(200,Integer.parseInt(response.split(" ")[1]));
            org.json.JSONObject result=new org.json.JSONObject(response.substring(response.indexOf("\r\n\r\n")+4));
            assertEquals("connected",result.getString("state"));mac.init(new SecretKeySpec(statusKey,"HmacSHA256"));
            assertEquals(enc(mac.doFinal(("reply|"+session.id()+"|"+nonce+"|connected").getBytes(StandardCharsets.UTF_8))),result.getString("signature"));
            assertFalse(response.contains("12345678"));
        }finally{server.stop();}
    }
}
