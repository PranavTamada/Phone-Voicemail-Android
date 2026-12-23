package app.iris;

import android.content.*;
import android.media.AudioManager;
import android.telecom.TelecomManager;

/**
 * Fixed status codes for the PC script and the watcher. Only a holder of Android's DUMP permission can ask.
 * Nothing here can start voicemail: STOP switches it off, WATCH says whether a restart is still wanted.
 */
public final class TrialStatus extends BroadcastReceiver {
    static final int OFF=2800,BUSY=2806,UNKNOWN=2807,RESTARTING=2808;
    /** Answers to the watcher: restart now, ask again later, never ask again, the owner is using Iris. */
    static final int GO=2810,WAIT=2811,FORGET=2812,NOTED=2813,IN_USE=2814;
    @Override public void onReceive(Context context,Intent intent){
        if(!isOrderedBroadcast())return;
        String action=String.valueOf(intent.getAction()),token=intent.getStringExtra("token");
        switch(action){
            case "app.iris.device.CHECK":setResultCode(status(context));break;
            case "app.iris.device.STOP":
                UsbTrial running=UsbTrial.live;
                // Never stop in the middle of a call.
                if(running!=null){if(Calls.current==null)running.stop("Stopped from the PC");}
                else if(KeepOn.wanted(context)){
                    KeepOn.stop(context);
                    SessionLog.add(context,"Voicemail stopped · Stopped from the PC");
                    SessionNotice.down(context);
                }
                setResultCode(status(context));break;
            case "app.iris.device.WATCH":setResultCode(watch(context,token));break;
            case "app.iris.device.GAVE_UP":setResultCode(gaveUp(context,token));break;
            default:
        }
    }
    private static boolean idle(Context context){
        return Voicemail.finished() && Calls.current==null && !context.getSystemService(TelecomManager.class).isInCall() &&
            context.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
    }
    static int status(Context context){
        UsbTrial running=UsbTrial.live;
        if(running!=null){
            switch(running.session.stage){
                case APPROVAL:return 2801;
                case CHECKING:return 2802;
                case READY:return !running.ready()?UNKNOWN:Calls.current==null?2803:2804;
                default:return 2805;
            }
        }
        try{return !idle(context)?BUSY:KeepOn.wanted(context)?RESTARTING:OFF;}
        catch(RuntimeException denied){return UNKNOWN;}
    }
    /** The watcher asks this only after its "am instrument" has ended, so a session here has lost its lender. */
    static int watch(Context context,String token){
        if(!KeepOn.accepts(context,token))return FORGET;
        UsbTrial running=UsbTrial.live;
        // Another start is waiting for the owner. Its own watcher looks after it.
        if(running!=null && !token.equals(running.token))return WAIT;
        // A message that is still being recorded or saved keeps what it already borrowed.
        if(Calls.current!=null || !Voicemail.finished())return WAIT;
        if(running!=null)running.session.end(SessionPermit.LENDER_GONE);
        SessionLog.exits(context);
        SessionNotice.down(context);
        if(running!=null)return WAIT;
        // The restart ends this process, whoever is looking at it.
        if(MailStore.writing())return WAIT;
        try{return !idle(context)?WAIT:Screens.front || Screens.away(context)?IN_USE:GO;}
        catch(RuntimeException denied){return UNKNOWN;}
    }
    static int gaveUp(Context context,String token){
        if(!KeepOn.accepts(context,token))return FORGET;
        KeepOn.stop(context);
        SessionLog.add(context,"Gave up after repeated failures");
        SessionNotice.gaveUp(context);
        return NOTED;
    }
}
