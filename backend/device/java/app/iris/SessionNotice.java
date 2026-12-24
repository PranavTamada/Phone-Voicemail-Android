package app.iris;

import android.app.*;
import android.content.*;

/** What the phone says about voicemail while Iris is closed. No caller data. */
final class SessionNotice {
    static final int READY=129,STATE=130,SAVED=128,STARTING=132;
    /** Opens Iris at the one step that turns voicemail on again. */
    static final String FIX="app.iris.TURN_ON_VOICEMAIL";
    /** Belongs to SessionService, so it cannot outlive this process. */
    static Notification ready(Context c){
        channel(c,"voicemail-state","Voicemail status",NotificationManager.IMPORTANCE_LOW);
        return new Notification.Builder(c,"voicemail-state").setSmallIcon(R.drawable.signal)
            .setContentTitle("Voicemail is on").setContentText("It stays on until you turn it off or the phone restarts.")
            .setContentIntent(open(c,null)).setOngoing(true).setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE).build();
    }
    /** Only when Android refuses the service. It expires, so it needs refreshing. */
    static void plain(Context c){
        try{
            Notification.Builder note=Notification.Builder.recoverBuilder(c,ready(c));
            c.getSystemService(NotificationManager.class).notify(READY,note.setTimeoutAfter(90000).build());
        }catch(RuntimeException unavailable){/* The app still shows the state. */}
    }
    static void on(Context c){
        KeepOn.off(c,0,"");
        cancel(c,STATE);cancel(c,STARTING);
        SessionService.start(c);
        OffWatch.alive(c);
    }
    /** Voicemail is not running. The first minute is quiet, because it usually comes back within seconds. */
    static void down(Context c,String why){
        boolean wanted=KeepOn.wanted(c);
        SessionService.stop(c);cancel(c,READY);
        if(!wanted){
            KeepOn.off(c,0,"");OffWatch.quiet(c);cancel(c,STATE);
            return;
        }
        if(KeepOn.offSince(c)==Long.MAX_VALUE)KeepOn.off(c,android.os.SystemClock.elapsedRealtime(),why);
        OffWatch.look(c);
    }
    /** Off for more than a minute. This one makes a sound once, says why and has one button. */
    static void stopped(Context c){
        String blocked=DeviceChecks.blocked(c),why=KeepOn.why(c);
        if(!blocked.isEmpty()){
            show(c,STATE,"voicemail-stopped","Voicemail stopped","Voicemail is off",blocked+" Fix that and voicemail starts by itself.",FIX,"Fix");
            return;
        }
        show(c,STATE,"voicemail-stopped","Voicemail stopped","Voicemail is off",
            (why.isEmpty()?"":why+". ")+"Iris keeps trying. Calls ring normally.",FIX,"Turn on");
    }
    static void restarted(Context c){
        show(c,STATE,"voicemail-stopped","Voicemail stopped","Voicemail is off after the restart",
            "Calls work normally. Voicemail needs Wi-Fi or a hotspot for about a minute.",FIX,"Turn on");
    }
    static void notStarted(Context c,String why){
        cancel(c,STARTING);
        show(c,STATE,"voicemail-stopped","Voicemail stopped","Voicemail is still off",why,FIX,"Turn on");
    }
    /** Has its own number: Android would let the notice that replaces this one time out as well. */
    static void starting(Context c){
        try{
            cancel(c,STATE);
            channel(c,"voicemail-state","Voicemail status",NotificationManager.IMPORTANCE_LOW);
            c.getSystemService(NotificationManager.class).notify(STARTING,new Notification.Builder(c,"voicemail-state")
                .setSmallIcon(R.drawable.signal).setContentTitle("Turning voicemail on…").setContentText("This takes up to half a minute.")
                .setContentIntent(open(c,null)).setTimeoutAfter(60000).build());
        }catch(RuntimeException unavailable){/* The app still shows the state. */}
    }
    static void saved(Context c)throws RuntimeException{
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel("local-voicemail","Voicemail",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);nm.createNotificationChannel(channel);
        if(!nm.areNotificationsEnabled() || nm.getNotificationChannel(channel.getId()).getImportance()==NotificationManager.IMPORTANCE_NONE)
            throw new IllegalStateException();
        nm.notify(SAVED,new Notification.Builder(c,channel.getId()).setSmallIcon(R.drawable.signal)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle("New voicemail")
            .setContentText("Open Iris to listen privately").setAutoCancel(true).setContentIntent(open(c,"app.iris.VOICEMAIL")).build());
    }
    private static void show(Context c,int id,String channel,String name,String title,String text,String action,String button){
        try{
            channel(c,channel,name,NotificationManager.IMPORTANCE_DEFAULT);
            // A group of its own. Otherwise Android folds Iris's notices together and hides the button.
            c.getSystemService(NotificationManager.class).notify(id,new Notification.Builder(c,channel).setSmallIcon(R.drawable.signal).setGroup("voicemail")
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(c,action)).setOnlyAlertOnce(true).setAutoCancel(true)
                .addAction(fix(c,action,button)).build());
        }catch(RuntimeException unavailable){/* The app still shows the state. */}
    }
    /** One tap when this phone is paired. Otherwise Iris opens at the step that is missing. */
    private static Notification.Action fix(Context c,String action,String button){
        return DeviceChecks.blocked(c).isEmpty() && Phones.paired(c)?StarterReceiver.button(c):
            new Notification.Action.Builder((android.graphics.drawable.Icon)null,button,open(c,action)).build();
    }
    private static void channel(Context c,String id,String name,int importance){
        c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(id,name,importance));
    }
    private static void cancel(Context c,int id){
        try{c.getSystemService(NotificationManager.class).cancel(id);}catch(RuntimeException unavailable){/* Nothing to remove. */}
    }
    static PendingIntent open(Context c,String action){
        return PendingIntent.getActivity(c,action==null?0:action.hashCode(),Screens.main(c).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
