package app.iris;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.telecom.*;

/**
 * Android binds a phone app once per call. When Iris is killed during a call, Telecom gives the call to the
 * phone's own dialer and does not come back to Iris until the next one. This is what Iris can still do for the
 * call that is left: end it, mute it, change the speaker, or open the screen that now owns it.
 */
final class CallRescue {
    static final String TAKE="app.iris.TAKE_CALL",END="app.iris.END_CALL";
    static final int NOTICE=12;
    private static SharedPreferences store(Context c){return c.getSharedPreferences("iris-call",Context.MODE_PRIVATE);}
    /** On disk before voicemail answers, because a kill gives no warning. */
    static void answering(Context c){store(c).edit().putBoolean("voicemail",true).commit();}
    static void finished(Context c){
        if(store(c).getBoolean("voicemail",false))store(c).edit().remove("voicemail").commit();
    }
    /** A call is running that Telecom no longer shows to Iris. */
    static boolean orphaned(Context c){
        if(Calls.service!=null)return false;
        try{return c.getSystemService(TelecomManager.class).isInCall();}
        catch(SecurityException noPhoneAccess){return false;}
    }
    /** Voicemail had answered that call when Iris died. The caller hears nothing until the owner chooses. */
    static boolean voicemail(Context c){return store(c).getBoolean("voicemail",false);}
    static boolean ringing(Context c){
        return c.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_RINGTONE;
    }
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static boolean following;
    static boolean onScreen;
    /** Call after any start of the process. Returns true while a call needs the owner. */
    static boolean check(Context context){
        Context c=context.getApplicationContext()==null?context:context.getApplicationContext();
        if(!orphaned(c)){
            if(Calls.service==null){
                finished(c);
                if(store(c).getBoolean("muted",false))mute(c,false);
            }
            c.getSystemService(NotificationManager.class).cancel(NOTICE);
            return false;
        }
        // The microphone first. A screen can wait.
        if(voicemail(c))mute(c,true);
        show(c);
        if(!following){following=true;main.postDelayed(()->follow(c),2000);}
        return true;
    }
    /** Android tells nobody here that the call has ended. */
    private static void follow(Context c){
        following=false;
        if(orphaned(c)){
            show(c);following=true;main.postDelayed(()->follow(c),2000);
        }else check(c);
    }
    static boolean muted(Context c){return c.getSystemService(AudioManager.class).isMicrophoneMute();}
    /** Telecom listens for this and keeps its own state in step. */
    static boolean mute(Context c,boolean on){
        AudioManager audio=c.getSystemService(AudioManager.class);
        // Remembered, so that a rescued call can never leave the next one muted.
        store(c).edit().putBoolean("muted",on).commit();
        try{audio.setMicrophoneMute(on);}catch(RuntimeException refused){return false;}
        return audio.isMicrophoneMute()==on;
    }
    static void take(Context c){
        mute(c,false);finished(c);
        c.getSystemService(NotificationManager.class).cancel(NOTICE);
    }
    static boolean end(Context c){
        try{return c.getSystemService(TelecomManager.class).endCall();}
        catch(SecurityException refused){return false;}
    }
    static boolean answer(Context c){
        try{c.getSystemService(TelecomManager.class).acceptRingingCall();return true;}
        catch(SecurityException refused){return false;}
    }
    static boolean speaker(Context c){
        AudioDeviceInfo now=c.getSystemService(AudioManager.class).getCommunicationDevice();
        return now!=null && now.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
    }
    @SuppressWarnings("deprecation")
    static void speaker(Context c,boolean on){c.getSystemService(AudioManager.class).setSpeakerphoneOn(on);}
    /** The screen of whichever phone app Telecom is using for this call. */
    static void open(Context c){
        try{c.getSystemService(TelecomManager.class).showInCallScreen(false);}catch(SecurityException refused){/* The notification remains. */}
    }
    static boolean allowed(Context c){return c.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS)==0;}
    private static void show(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        // The one Iris left behind when it was killed describes the same call.
        nm.cancel(11);
        if(onScreen){nm.cancel(NOTICE);return;}
        NotificationChannel channel=new NotificationChannel("calls","Phone calls",NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null,null);nm.createNotificationChannel(channel);
        PendingIntent open=screen(c,null);
        boolean mail=voicemail(c),ringing=ringing(c);
        Notification.Builder note=new Notification.Builder(c,"calls").setSmallIcon(R.drawable.signal)
            .setContentTitle(ringing?"Incoming call":mail?"Voicemail stopped during this call":"Call in progress")
            .setContentText(ringing?"Tap to answer or decline":mail?"The caller cannot hear you. Take the call or end it.":"Iris was restarted. Tap for End, Mute and Speaker.")
            .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(open).setFullScreenIntent(open,true);
        if(!ringing)note.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"End call",screen(c,END)).build());
        if(mail && !ringing)note.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Take call",screen(c,TAKE)).build());
        try{nm.notify(NOTICE,note.build());}catch(SecurityException denied){/* The phone's own call screen is still there. */}
    }
    private static PendingIntent screen(Context c,String verb){
        return PendingIntent.getActivity(c,verb==null?20:TAKE.equals(verb)?21:22,Screens.phone(c).setAction(verb)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
