package app.iris;

import io.github.muntashirakon.adb.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.concurrent.TimeUnit;

/**
 * The only code in Iris that opens a network connection. It reaches this phone and nothing else, sends one fixed
 * command and closes. build.ps1 refuses any other use of the network or of this library.
 */
final class LocalAdb extends AbsAdbConnectionManager {
    private final AdbKey key;
    LocalAdb(AdbKey key){
        this.key=key;
        setApi(android.os.Build.VERSION.SDK_INT);
        setTimeout(12,TimeUnit.SECONDS);
        setThrowOnUnauthorised(true);
    }
    @Override protected PrivateKey getPrivateKey(){return key.secret;}
    @Override protected Certificate getCertificate(){return key.certificate;}
    @Override protected String getDeviceName(){return "Iris";}

    private static void own(String host)throws IOException{
        if(!Starting.host(host))throw new IOException("Iris connects to this phone only");
    }
    @Override public void setHostAddress(String host){
        if(!Starting.host(host))throw new IllegalArgumentException("Iris connects to this phone only");
        super.setHostAddress(host);
    }
    @Override public boolean connect(String host,int port)throws IOException,InterruptedException,AdbPairingRequiredException{
        own(host);return super.connect(host,port);
    }
    @Override public boolean pair(String host,int port,String code)throws Exception{own(host);return super.pair(host,port,code);}

    /** Runs the fixed command and returns what it printed, at most a few lines. */
    String start(String code,String token,boolean oneTap)throws Exception{
        try(AdbStream stream=openStream("shell:"+Starting.command(code,token,oneTap));InputStream in=stream.openInputStream()){
            StringBuilder out=new StringBuilder();
            byte[] part=new byte[256];
            for(int n;out.length()<4096 && out.indexOf(Starting.DONE)<0 && out.indexOf(Starting.FAILED)<0 && (n=in.read(part))>=0;)
                out.append(new String(part,0,n,StandardCharsets.UTF_8));
            return out.toString();
        }
    }
    /** The key stays usable for the next start, so only the connection is closed. */
    @Override public void close()throws IOException{disconnect();}
}
