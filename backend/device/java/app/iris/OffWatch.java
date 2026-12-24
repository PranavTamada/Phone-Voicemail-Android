package app.iris;

import android.app.*;
import android.content.*;
import android.os.*;

/**
 * Notices that voicemail has been off for more than a minute although the owner wants it on, also when Iris and
 * both watchers are dead. The alarm never wakes a sleeping phone: nobody could read the notification then.
 */
public final class OffWatch extends BroadcastReceiver {
    static final long LIMIT=60000,REARM=30000;
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Runnable waiting;
    private static PendingIntent alarm(Context c){
        return PendingIntent.getBroadcast(c,130,new Intent(c,OffWatch.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    /** Pushed forward while voicemail works. It only fires when nobody is left to push it. */
    static void alive(Context c){
        try{c.getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+LIMIT+15000,alarm(c));}
        catch(RuntimeException unavailable){/* The watcher and the notification still tell. */}
    }
    static void quiet(Context c){
        try{c.getSystemService(AlarmManager.class).cancel(alarm(c));}catch(RuntimeException unavailable){/* Nothing to cancel. */}
        if(waiting!=null)main.removeCallbacks(waiting);
        waiting=null;
    }
    /** Voicemail stopped, or this process just started and does not know. */
    static void look(Context context){
        Context c=context.getApplicationContext()==null?context:context.getApplicationContext();
        main.post(()->{
            if(waiting!=null)main.removeCallbacks(waiting);
            waiting=null;
            if(Voicemail.ready() || !KeepOn.wanted(c)){if(Voicemail.ready())alive(c);else quiet(c);return;}
            long left=KeepOn.offSince(c)+LIMIT-SystemClock.elapsedRealtime();
            if(left<=0){SessionNotice.stopped(c);return;}
            alive(c);
            waiting=()->look(c);
            main.postDelayed(waiting,left+200);
        });
    }
    @Override public void onReceive(Context context,Intent intent){
        Faults.install(context);
        if(!Voicemail.ready())SessionLog.exits(context);
        CallRescue.check(context);
        look(context);
    }
}
