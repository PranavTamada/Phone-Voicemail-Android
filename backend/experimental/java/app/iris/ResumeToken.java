package app.iris;

import java.nio.charset.StandardCharsets;
import java.security.*;

/**
 * Lets the PC's watcher restart a session the owner already approved. It is a random value from that start,
 * kept only as a digest and good only until Stop or the next boot. It grants no permission by itself.
 */
final class ResumeToken {
    final String digest;
    final int boot;
    final long approved;
    ResumeToken(String digest,int boot,long approved){this.digest=digest;this.boot=boot;this.approved=approved;}

    static boolean wellFormed(String token){return token!=null && token.matches("[0-9a-f]{32}");}
    /** Null when the token or the boot count cannot be trusted. Every restart then needs approval. */
    static ResumeToken approve(String token,int boot,long now){
        return wellFormed(token) && boot>0?new ResumeToken(digest(token),boot,now):null;
    }
    /** The same boot, and a clock that has not gone back. */
    boolean current(int boot,long now){
        return digest!=null && digest.length()==64 && boot>0 && boot==this.boot && now>=approved;
    }
    boolean accepts(String token,int boot,long now){
        return current(boot,now) && wellFormed(token) && MessageDigest.isEqual(
            digest(token).getBytes(StandardCharsets.US_ASCII),digest.getBytes(StandardCharsets.US_ASCII));
    }
    static String digest(String token){
        try{
            StringBuilder out=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)))
                out.append(Character.forDigit(b>>4&15,16)).append(Character.forDigit(b&15,16));
            return out.toString();
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
