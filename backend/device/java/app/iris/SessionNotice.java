package app.iris;

import android.app.*;
import android.content.*;

/** The quiet notification that says whether the next call can go to voicemail. No caller data. */
final class SessionNotice {
    static final long REFRESH_MS=5*60000;
    private static final int ID=129;
    static void ready(Context context){
        show(context,"Voicemail ready","Stays on until you stop it or the phone restarts.",true);
    }
    static void off(Context context){
        show(context,"Voicemail off","Connect to the PC to start it.",false);
    }
    private static void show(Context context,String title,String text,boolean ready){
        try{
            NotificationManager nm=context.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel("voicemail-state","Voicemail status",NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(context,ID,Screens.main(context).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder note=new Notification.Builder(context,channel.getId()).setSmallIcon(R.drawable.signal)
                .setContentTitle(title).setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(ready);
            // Three missed refreshes means the session is gone, so the claim is withdrawn.
            if(ready)note.setTimeoutAfter(3*REFRESH_MS);
            nm.notify(ID,note.build());
        }catch(RuntimeException unavailable){/* The app still shows the state. */}
    }
}
