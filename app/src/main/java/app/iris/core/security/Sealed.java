package app.iris.core.security;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

public final class Sealed {
    private static final int MAX=8*1024*1024;
    public static void write(DataOutput out,SecretKey key,String purpose,byte[] data) throws Exception {
        if(data.length>MAX) throw new IOException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        cipher.updateAAD(purpose.getBytes(StandardCharsets.UTF_8));
        byte[] iv=cipher.getIV();
        if(iv.length!=12) throw new GeneralSecurityException();
        out.write(iv);out.writeInt(data.length+16);out.write(cipher.doFinal(data));
    }
    public static byte[] read(DataInput in,SecretKey key,String purpose) throws Exception {
        return read(in,key,purpose,MAX);
    }
    public static byte[] read(DataInput in,SecretKey key,String purpose,int limit) throws Exception {
        byte[] iv=new byte[12];in.readFully(iv);
        int length=in.readInt();if(length<16 || length>Math.min(MAX,limit)+16) throw new Damaged("Record length");
        byte[] data=new byte[length];in.readFully(data);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));
        cipher.updateAAD(purpose.getBytes(StandardCharsets.UTF_8));
        return cipher.doFinal(data);
    }
    public static SecretKey portable(char[] password,byte[] salt) throws Exception {
        if(password.length<12 || salt.length!=16) throw new GeneralSecurityException();
        PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
        Arrays.fill(password,'\0');
        try {
            byte[] bytes=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            try{return new SecretKeySpec(bytes,"AES");}finally{Arrays.fill(bytes,(byte)0);}
        } finally {spec.clearPassword();}
    }
}
