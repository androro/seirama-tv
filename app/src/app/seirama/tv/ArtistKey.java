package app.seirama.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Device-local personal key, separate from exported launcher preferences. */
final class ArtistKey {
    private static final String ALIAS="seirama-ambient-fanart";
    @SuppressWarnings("deprecation")
    private static SharedPreferences local(){
        return Prefs.context().getSharedPreferences("ambientAccess",Context.MODE_MULTI_PROCESS);
    }
    static boolean configured(){return local().contains("fan");}
    private static SecretKey key(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        SecretKey existing=(SecretKey)store.getKey(ALIAS,null);
        if(existing!=null || !create)return existing;
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return gen.generateKey();
    }
    static boolean save(String value){
        try{
            if(value.isEmpty())return local().edit().remove("fan").commit();
            if(!value.matches("[a-zA-Z0-9_-]{16,128}"))return false;
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));
            byte[] data=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            String encoded=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(data,Base64.NO_WRAP);
            return local().edit().putString("fan",encoded).commit();
        }catch(Exception failed){return false;}
    }
    static String read(){
        try{
            String[] parts=local().getString("fan","").split("\\.");
            if(parts.length!=2)return "";
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception failed){return "";}
    }
}
