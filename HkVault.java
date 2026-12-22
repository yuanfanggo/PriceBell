package app.price.bell;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class HkVault {
    private static final String ALIAS="PriceBell.HK.v1";
    private static final String KS="AndroidKeyStore";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("hk_private",0);}
    static boolean configured(Context c){return prefs(c).contains("sealed");}
    static long revision(Context c){return prefs(c).getLong("revision",0);}
    private static KeyStore store() throws Exception {
        KeyStore ks=KeyStore.getInstance(KS);
        ks.load(null);
        return ks;
    }
    static synchronized void save(Context c,String value) throws Exception {
        SecretKey key=(SecretKey)store().getKey(ALIAS,null);
        if(key==null){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,KS);
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            key=kg.generateKey();
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        try {
            String sealed=Base64.encodeToString(cipher.doFinal(bytes),Base64.NO_WRAP);
            if(!prefs(c).edit().putString("sealed",sealed)
                    .putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP))
                    .putLong("revision",revision(c)+1).commit())throw new java.io.IOException();
        } finally {Arrays.fill(bytes,(byte)0);}
    }
    static synchronized String read(Context c) throws Exception {
        SharedPreferences p=prefs(c);
        if(!configured(c))return null;
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,store().getKey(ALIAS,null),
                new GCMParameterSpec(128,Base64.decode(p.getString("iv",""),Base64.NO_WRAP)));
        byte[] bytes=cipher.doFinal(Base64.decode(p.getString("sealed",""),Base64.NO_WRAP));
        try {return new String(bytes,StandardCharsets.UTF_8);}
        finally {Arrays.fill(bytes,(byte)0);}
    }
    static synchronized void remove(Context c) throws Exception {
        store().deleteEntry(ALIAS);
        if(!prefs(c).edit().clear().putLong("revision",revision(c)+1).commit())throw new java.io.IOException();
    }
}
