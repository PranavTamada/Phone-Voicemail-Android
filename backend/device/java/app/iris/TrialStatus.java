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
    /** Answers to the watcher: restart now, ask again later, never ask again, the owner is using Iris, only the owner can help. */
    static final int GO=2810,WAIT=2811,FORGET=2812,IN_USE=2814,RESCUE=2815,BLOCKED=2816;
    /** Long enough for the watcher to ask again and start a session. Its own process cannot keep a phone awake. */
    private static final long AWAKE_MS=20000;
    @Override public void onReceive(Context context,Intent intent){
        if(!isOrderedBroadcast())return;
        Faults.install(context);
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
                    SessionNotice.down(context,"");
                }
                setResultCode(status(context));break;
            case "app.iris.device.WATCH":setResultCode(watch(context,token));break;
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
    /** A watcher has seen "am instrument" end during the life of this process. */
    static volatile boolean asked;
    /** The watcher asks this only after its "am instrument" has ended, so a session here has lost its lender. */
    static int watch(Context context,String token){
        if(!KeepOn.accepts(context,token))return FORGET;
        asked=true;
        boolean left=CallRescue.check(context);
        UsbTrial running=UsbTrial.live;
        // Another start is waiting for the owner. Its own watcher looks after it.
        if(running!=null && !token.equals(running.token))return WAIT;
        // A message that is still being recorded or saved keeps what it already borrowed.
        if(Calls.current!=null || !Voicemail.finished())return WAIT;
        if(running!=null)running.session.end(SessionPermit.LENDER_GONE);
        String why=SessionLog.exits(context);
        SessionNotice.down(context,why.isEmpty()?"The program that keeps voicemail on was closed":SessionLog.sentence(why));
        stayAwake(context);
        if(left){
            // The message that was cut off. After an ordinary kill the restarted session does this.
            UsbTrial.recover(context);
            // Android lets the shell open a screen from the background, but not Iris.
            return RESCUE;
        }
        if(running!=null)return WAIT;
        // The restart ends this process, whoever is looking at it.
        if(MailStore.writing())return WAIT;
        // A session would end at once. The watcher asks again until the owner has allowed it.
        if(!DeviceChecks.blocked(context).isEmpty())return BLOCKED;
        try{return !idle(context)?WAIT:Screens.front || Screens.away(context)?IN_USE:GO;}
        catch(RuntimeException denied){return UNKNOWN;}
    }
    private static void stayAwake(Context context){
        try{
            android.os.PowerManager.WakeLock lock=context.getSystemService(android.os.PowerManager.class)
                .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"iris:restart");
            lock.setReferenceCounted(false);lock.acquire(AWAKE_MS);
        }catch(RuntimeException unavailable){/* The restart then waits until the phone wakes. */}
    }
}
