package com.gathin.tvhome;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.Assert.*;

public class TrelloEnrollmentSessionTest {
    private static String enc(byte[] data){return Base64.getUrlEncoder().withoutPadding().encodeToString(data);}
    @Test public void authenticatedHandoffIsSingleUse() throws Exception {
        long[] now={1000};TrelloEnrollmentSession session=new TrelloEnrollmentSession(()->now[0],new SecureRandom());
        byte[] secret=Base64.getUrlDecoder().decode(session.qrSecret()),id=Base64.getUrlDecoder().decode(session.id()),iv=new byte[12];new SecureRandom().nextBytes(iv);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(secret,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(id);
        String payload=enc(cipher.doFinal("{\"board\":\"FqLtsSHz\",\"key\":\"abcdefgh\",\"token\":\"12345678\"}".getBytes(StandardCharsets.UTF_8)));
        assertThrows(GeneralSecurityException.class,()->session.accept("wrong",enc(iv),payload));
        byte[] damaged=Base64.getUrlDecoder().decode(payload);damaged[0]^=1;
        assertThrows(GeneralSecurityException.class,()->session.accept(session.id(),enc(iv),enc(damaged)));
        assertEquals("FqLtsSHz",session.accept(session.id(),enc(iv),payload).board);
        assertThrows(GeneralSecurityException.class,()->session.accept(session.id(),enc(iv),payload));
    }
    @Test public void expiryAndCancelPreventSecretReuse(){
        long[] now={1000};TrelloEnrollmentSession session=new TrelloEnrollmentSession(()->now[0],new SecureRandom());
        now[0]+=300000;assertTrue(session.expired());assertThrows(IllegalStateException.class,session::qrSecret);
        TrelloEnrollmentSession cancelled=new TrelloEnrollmentSession(()->now[0],new SecureRandom());cancelled.cancel();assertTrue(cancelled.expired());
    }
}
