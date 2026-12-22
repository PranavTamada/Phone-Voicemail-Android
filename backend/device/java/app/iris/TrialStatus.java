package app.iris;

import android.content.*;
import android.media.AudioManager;
import android.telecom.TelecomManager;

/** Fixed status codes for the PC script, and one command that can only switch voicemail off. */
public final class TrialStatus extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!isOrderedBroadcast())return;
        if("app.iris.device.STOP".equals(intent.getAction())){
            UsbTrial running=UsbTrial.live;
            // Never stop in the middle of a call.
            if(running!=null && Calls.current==null)running.stop("Stopped from the PC");
        }else if(!"app.iris.device.CHECK".equals(intent.getAction()))return;
        setResultCode(status(context));
    }
    static int status(Context context){
        UsbTrial running=UsbTrial.live;
        if(running!=null){
            switch(running.session.stage){
                case APPROVAL:return 2801;
                case CHECKING:return 2802;
                case READY:return !running.ready()?2807:Calls.current==null?2803:2804;
                default:return 2805;
            }
        }
        try{
            return Calls.current==null && !context.getSystemService(TelecomManager.class).isInCall() &&
                context.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL?2800:2806;
        }catch(RuntimeException denied){return 2807;}
    }
}
