package app.iris;

import android.content.Context;
import android.os.*;
import app.iris.Starting.*;
import io.github.muntashirakon.adb.*;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Starts voicemail without a PC. Iris connects to this phone's own Wireless debugging, starts the two watchers and
 * leaves. The owner's tap is the approval. The watcher switches Wireless debugging off again as its first act.
 */
final class Starter {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->new Thread(r,"IrisStarter"));
    private static final ScheduledExecutorService CLOCK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"IrisStarterClock");t.setDaemon(true);return t;});
    /** Set while a start or a pairing runs. A second tap does nothing. */
    static volatile boolean working;
    /** Told on the main thread. Null means it worked. */
    static void pair(Context c,String typed,Consumer<Problem> done){run(c,done,()->pair(c,typed));}
    static void turnOn(Context c,Consumer<Problem> done){run(c,done,()->turnOn(c));}

    private interface Work {void run()throws Exception;}
    private static synchronized void run(Context context,Consumer<Problem> done,Work work){
        if(working)return;
        working=true;
        Handler main=new Handler(Looper.getMainLooper());
        WORK.execute(()->{
            Problem problem=null;
            try{work.run();}
            catch(Stopped stopped){problem=stopped.problem;}
            catch(Exception | LinkageError other){Faults.note("starter",other);problem=Problem.REFUSED;}
            Problem result=problem;
            working=false;
            if(result!=null)SessionLog.add(context,"Phone start stopped · "+result.name());
            main.post(()->done.accept(result));
        });
    }
    private static void ready(Context c)throws Stopped{
        if(Calls.current!=null || Calls.service!=null)throw new Stopped(Problem.BUSY);
        if(!Phones.developer(c))throw new Stopped(Problem.DEVELOPER_OFF);
        // Without it Android ends the watchers together with Wireless debugging.
        if(!Phones.usb(c))throw new Stopped(Problem.USB_OFF);
        if(!Phones.wifi(c))throw new Stopped(Problem.NO_WIFI);
    }
    private static LocalAdb open(Context c)throws Stopped{
        try{return new LocalAdb(AdbKey.get(c));}
        catch(Exception | LinkageError unreadable){Faults.note("starter key",unreadable);throw new Stopped(Problem.KEY);}
    }
    /** Closes a connection that hangs. Reading and writing have no limit of their own. */
    private static ScheduledFuture<?> limit(LocalAdb adb,int seconds){
        return CLOCK.schedule(()->{try{adb.disconnect();}catch(Exception closed){/* Gone already. */}},seconds,TimeUnit.SECONDS);
    }
    private static void pair(Context c,String typed)throws Exception{
        String code=Starting.code(typed);
        if(code==null)throw new Stopped(Problem.WRONG_CODE);
        ready(c);
        LocalAdb adb=open(c);
        try(Phones.Ports ports=new Phones.Ports(c,Phones.PAIRING,8000)){
            for(int port;(port=ports.next())!=0;)
                try{adb.pair(Starting.HOST,port,code);Phones.paired(c,true);return;}
                // A pop-up from before may still be announced. The open one is too.
                // Otherwise the phone says no by hanging up, and the library reports that in many ways.
                catch(Exception refused){if(!Starting.closed(refused))throw new Stopped(Problem.WRONG_CODE);}
        }
        throw new Stopped(Phones.wireless(c)?Problem.NO_POPUP:Problem.WIRELESS_OFF);
    }
    private static boolean connected(Context c,LocalAdb adb,long wait)throws Exception{
        try(Phones.Ports ports=new Phones.Ports(c,Phones.CONNECT,wait)){
            for(int port;(port=ports.next())!=0;)if(reach(adb,port))return true;
        }
        return false;
    }
    /** False when nobody listens there any more. */
    static boolean reach(LocalAdb adb,int port)throws Exception{
        for(int tries=0;;tries++)
            try{return adb.connect(Starting.HOST,port);}
            // The port answered and hung up. That is how a phone turns away a key it does not know.
            // Android versions differ in the words, so ask twice instead of reading them.
            catch(IOException refused){
                adb.close();
                if(Starting.closed(refused))return false;// The port from the last time. Android still announces it.
                if(tries>0)throw new AdbPairingRequiredException("Refused twice");
                Thread.sleep(1500);
            }
    }
    private static void turnOn(Context c)throws Exception{
        ready(c);
        if(!Phones.paired(c))throw new Stopped(Problem.PAIRING_LOST);
        boolean started=false;
        try{
            boolean mine=!Phones.wireless(c) && Phones.wireless(c,true);
            if(!mine && !Phones.wireless(c))throw new Stopped(Problem.WIRELESS_OFF);
            LocalAdb adb=open(c);
            ScheduledFuture<?> limit=limit(adb,45);
            try{
                if(!connected(c,adb,mine?20000:10000))
                    throw new Stopped(mine && !Phones.wireless(c)?Problem.NOT_ALLOWED:Problem.NOT_FOUND);
                byte[] random=new byte[16];
                SecureRandom source=new SecureRandom();source.nextBytes(random);
                StringBuilder token=new StringBuilder();
                for(byte b:random)token.append(Character.forDigit(b>>4&15,16)).append(Character.forDigit(b&15,16));
                String code=String.format(java.util.Locale.ROOT,"%06d",source.nextInt(1000000));
                // A call may have come in meanwhile. Nothing has been started yet.
                if(Calls.current!=null)throw new Stopped(Problem.BUSY);
                // The owner tapped. The watcher proves with this token that it belongs to that tap.
                KeepOn.approve(c,token.toString());
                started=adb.start(code,token.toString(),Phones.oneTap(c)).contains(Starting.DONE);
                if(!started){KeepOn.stop(c);throw new Stopped(Problem.REFUSED);}
                SessionLog.add(c,"Voicemail start sent from this phone");
            }catch(AdbPairingRequiredException | AdbAuthenticationFailedException forgotten){
                Phones.paired(c,false);throw new Stopped(Problem.PAIRING_LOST);
            }finally{limit.cancel(false);adb.close();}
        }finally{
            // The watcher does this after a start. Nothing else may leave the port open.
            if(!started)Phones.wireless(c,false);
        }
    }
}
