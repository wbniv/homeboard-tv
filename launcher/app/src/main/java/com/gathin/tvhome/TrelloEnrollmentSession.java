package com.gathin.tvhome;

import org.json.JSONException;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.LongSupplier;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** One-use QR pairing secret. The HTTPS phone page encrypts before using any transport. */
final class TrelloEnrollmentSession {
    private static final long LIFETIME_MS=5*60*1000L;
    private final byte[] secret=new byte[32], id=new byte[16];
    private final LongSupplier clock;
    private final long expiresAt;
    private boolean used;
    TrelloEnrollmentSession(){this(()->java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()),new SecureRandom());}
    TrelloEnrollmentSession(LongSupplier clock,SecureRandom random){
        this.clock=clock;random.nextBytes(secret);random.nextBytes(id);expiresAt=clock.getAsLong()+LIFETIME_MS;
    }
    private static String encode(byte[] value){return Base64.getUrlEncoder().withoutPadding().encodeToString(value);}
    String id(){return encode(id);}
    /** Put only in the HTTPS page's URL fragment; never send in a request or log. */
    synchronized String qrSecret(){if(expired())throw new IllegalStateException("Session expired");return encode(secret);}
    synchronized boolean expired(){if(!used&&clock.getAsLong()>=expiresAt)cancel();return used;}
    synchronized void cancel(){used=true;Arrays.fill(secret,(byte)0);}
    /** JSON payload contains only an IV and ciphertext; session ID is authenticated as AAD. */
    synchronized TrelloCredentialStore.Credentials accept(String sessionId,String iv64,String cipher64)
            throws GeneralSecurityException,JSONException {
        if(expired()||!id().equals(sessionId))throw new GeneralSecurityException("Invalid or expired session");
        final byte[] iv,ciphertext;
        try{iv=Base64.getUrlDecoder().decode(iv64);ciphertext=Base64.getUrlDecoder().decode(cipher64);}
        catch(IllegalArgumentException invalid){throw new GeneralSecurityException("Invalid envelope",invalid);}
        if(iv.length!=12||ciphertext.length<16||ciphertext.length>4096)throw new GeneralSecurityException("Invalid envelope");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(secret,"AES"),new GCMParameterSpec(128,iv));
        cipher.updateAAD(id);
        JSONObject data=new JSONObject(new String(cipher.doFinal(ciphertext),StandardCharsets.UTF_8));
        String board=data.getString("board"),key=data.getString("key"),token=data.getString("token");
        if(!board.matches("[A-Za-z0-9]{8}|[A-Za-z0-9]{24}")||!valid(key)||!valid(token))throw new GeneralSecurityException("Invalid connection");
        cancel();return new TrelloCredentialStore.Credentials(board,key,token);
    }
    private static boolean valid(String value){return value.length()>=8&&value.length()<=256&&value.matches("[A-Za-z0-9_-]+");}
}
