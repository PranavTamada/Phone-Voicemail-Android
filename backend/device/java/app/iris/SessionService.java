package app.iris;

import android.app.*;
import android.content.*;
import android.os.IBinder;

/**
 * Carries the "Voicemail ready" notification. Android removes it the moment this process dies, so the phone
 * can never keep showing a session that is gone. It also tells Android that Iris is doing visible work, so
 * swiping Iris away does not end the process.
 */
public final class SessionService extends Service {
    static volatile boolean shown;
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        Faults.install(this);
        // Android restarts this by itself after a kill, with no intent. That is only a chance to look around.
        boolean asked=intent!=null;
        if(asked)try{
            startForeground(SessionNotice.READY,SessionNotice.ready(this));shown=true;
        }catch(RuntimeException refused){SessionNotice.plain(this);}
        if(!Voicemail.ready()){
            stopForeground(STOP_FOREGROUND_REMOVE);shown=false;
            if(!asked){CallRescue.check(this);OffWatch.look(this);}
            stopSelf();
        }
        return START_STICKY;
    }
    @Override public void onDestroy(){shown=false;super.onDestroy();}
    static void start(Context c){
        // The adb shell started this instrumentation, so Android allows this from the background.
        try{c.startForegroundService(new Intent(c,SessionService.class));}
        catch(RuntimeException refused){SessionNotice.plain(c);}
    }
    static void stop(Context c){
        c.stopService(new Intent(c,SessionService.class));shown=false;
    }
}
