package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONException;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Credentials stay separate from layout drafts and are encrypted by Android Keystore. */
final class TrelloCredentialStore {
    private static final String ALIAS="homeboard.trello.credentials.v1", PREFS="trello_credentials", VALUE="encrypted";
    private final SharedPreferences prefs;
    TrelloCredentialStore(Context context) { prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE); }
    static final class Credentials {
        final String board, key, token;
        Credentials(String board,String key,String token){this.board=board;this.key=key;this.token=token;}
    }
    private SecretKey key(boolean create) throws GeneralSecurityException, java.io.IOException {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        SecretKey existing=(SecretKey)store.getKey(ALIAS,null);
        if (existing!=null || !create) return existing;
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    synchronized void save(Credentials credentials) throws GeneralSecurityException, java.io.IOException, JSONException {
        JSONObject data=new JSONObject().put("board",credentials.board).put("key",credentials.key).put("token",credentials.token);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] encrypted=cipher.doFinal(data.toString().getBytes(StandardCharsets.UTF_8));
        JSONObject envelope=new JSONObject().put("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP))
                .put("ciphertext",Base64.encodeToString(encrypted,Base64.NO_WRAP));
        if (!prefs.edit().putString(VALUE,envelope.toString()).commit()) throw new java.io.IOException("Credential save failed");
    }
    synchronized Credentials load() throws GeneralSecurityException, java.io.IOException, JSONException {
        String saved=prefs.getString(VALUE,null); if(saved==null)return null;
        SecretKey secret=key(false); if(secret==null)throw new GeneralSecurityException("Credential key unavailable");
        JSONObject envelope=new JSONObject(saved);
        byte[] iv, ciphertext;
        try { iv=Base64.decode(envelope.getString("iv"),Base64.NO_WRAP); ciphertext=Base64.decode(envelope.getString("ciphertext"),Base64.NO_WRAP); }
        catch(IllegalArgumentException invalid){throw new GeneralSecurityException("Invalid credential data",invalid);}
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,secret,new GCMParameterSpec(128,iv));
        JSONObject data=new JSONObject(new String(cipher.doFinal(ciphertext),StandardCharsets.UTF_8));
        return new Credentials(data.getString("board"),data.getString("key"),data.getString("token"));
    }
    synchronized void clear() throws GeneralSecurityException, java.io.IOException {
        if (!prefs.edit().remove(VALUE).commit()) throw new java.io.IOException("Credential removal failed");
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);store.deleteEntry(ALIAS);
    }
}
