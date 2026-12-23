package app.iris;

import android.app.*;
import android.content.*;

/** The quiet notification that says whether the next call can go to voicemail. No caller data. */
final class SessionNotice {
    static final long REFRESH_MS=15000;
    private static final int ID=129;
    static void ready(Context context){
        show(context,"Voicemail ready","Stays on until you stop it or the phone restarts.",true);
    }
    /** Voicemail is not running. Says whether the watcher is expected to bring it back. */
    static void down(Context context){
        if(KeepOn.wanted(context))show(context,"Voicemail off","Trying to restart it. If this stays, connect to the PC.",false);
        else show(context,"Voicemail off","Connect to the PC to start it.",false);
    }
    /** The watcher gave up. This one makes a sound, because nothing else will bring voicemail back. */
    static void gaveUp(Context context){
        show(context,"Voicemail stopped","Restarting it failed several times. Connect to the PC to start it.",
            "voicemail-stopped","Voicemail stopped",NotificationManager.IMPORTANCE_DEFAULT,false);
    }
    private static void show(Context context,String title,String text,boolean ready){
        show(context,title,text,"voicemail-state","Voicemail status",NotificationManager.IMPORTANCE_LOW,ready);
    }
    private static void show(Context context,String title,String text,String id,String name,int importance,boolean ready){
        try{
            NotificationManager nm=context.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel(id,name,importance);
            nm.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(context,ID,Screens.main(context).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder note=new Notification.Builder(context,channel.getId()).setSmallIcon(R.drawable.signal)
                .setContentTitle(title).setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(ready);
            // Three missed refreshes means the session is gone, so the claim is withdrawn.
            if(ready)note.setTimeoutAfter(3*REFRESH_MS);
            // A new channel does not apply to a notification that is already showing.
            if(importance>NotificationManager.IMPORTANCE_LOW)nm.cancel(ID);
            nm.notify(ID,note.build());
        }catch(RuntimeException unavailable){/* The app still shows the state. */}
    }
}
