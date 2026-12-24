package app.iris;

import android.app.*;
import android.content.*;

/**
 * The starter's notifications. The 6-digit code is typed here, so the phone's pairing pop-up stays open. After a
 * restart of the phone it says that voicemail is off. Not exported: only Android and Iris's own buttons reach it.
 */
public final class StarterReceiver extends BroadcastReceiver {
    static final String CODE="app.iris.device.PAIRING_CODE",ON="app.iris.device.TURN_ON";
    static final int PAIRING=131;
    @Override public void onReceive(Context c,Intent intent){
        Faults.install(c);
        String action=String.valueOf(intent.getAction());
        switch(action){
            case Intent.ACTION_BOOT_COMPLETED:
                // Only for an owner who used voicemail before. The restart ended it, and Iris must not pretend otherwise.
                if(c.getSharedPreferences("iris",0).getBoolean("voicemailSessionUsed",false))
                    SessionNotice.restarted(c);
                break;
            case CODE:{
                android.os.Bundle typed=RemoteInput.getResultsFromIntent(intent);
                PendingResult wait=goAsync();
                note(c,"Checking the code…","Leave the pop-up open.",false);
                Starter.pair(c,typed==null?"":String.valueOf(typed.getCharSequence("code")),problem->{
                    if(problem==null){
                        note(c,"Paired","Tap here to go back to Iris and turn voicemail on.",false);
                    }else note(c,"Not paired yet",problem.text,problem==Starting.Problem.WRONG_CODE || problem==Starting.Problem.NO_POPUP);
                    wait.finish();
                });
                break;
            }
            case ON:{
                PendingResult wait=goAsync();
                SessionNotice.starting(c);
                Starter.turnOn(c,problem->{
                    // A start that worked closes this process a moment later.
                    if(problem!=null)SessionNotice.notStarted(c,problem.text);
                    wait.finish();
                });
                break;
            }
            default:
        }
    }
    /** Shown while the owner is on the phone's own pairing page. */
    static void askForCode(Context c){
        note(c,"Type the 6-digit code here","Tap Pair device with pairing code. Leave the pop-up open, pull this down and tap Enter code.",true);
    }
    static void done(Context c){c.getSystemService(NotificationManager.class).cancel(PAIRING);}
    private static void note(Context c,String title,String text,boolean input){
        try{
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel("voicemail-setup","Voicemail setup",NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(null,null);channel.enableVibration(false);
            nm.createNotificationChannel(channel);
            Notification.Builder n=new Notification.Builder(c,"voicemail-setup").setSmallIcon(R.drawable.signal).setGroup("voicemail-setup")
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(SessionNotice.open(c,SessionNotice.FIX)).setTimeoutAfter(10*60000).setAutoCancel(!input);
            if(input)n.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Enter code",
                    PendingIntent.getBroadcast(c,1,new Intent(c,StarterReceiver.class).setAction(CODE),
                        PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
                .addRemoteInput(new RemoteInput.Builder("code").setLabel("6-digit code").build()).build());
            nm.notify(PAIRING,n.build());
        }catch(RuntimeException unavailable){/* The setup screen says that notifications are needed. */}
    }
    /** The button that turns voicemail on. Android asks for the screen lock first. */
    static Notification.Action button(Context c){
        return new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Turn on",
            PendingIntent.getBroadcast(c,2,new Intent(c,StarterReceiver.class).setAction(ON),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).setAuthenticationRequired(true).build();
    }
}
