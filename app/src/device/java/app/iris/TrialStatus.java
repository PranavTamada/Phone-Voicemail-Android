package app.iris;

import android.content.*;
import android.media.AudioManager;
import android.telecom.TelecomManager;

/** Read-only fixed codes for the authorized USB host. No commands, credentials or call data. */
public final class TrialStatus extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!isOrderedBroadcast() || !"app.iris.device.CHECK".equals(intent.getAction()))return;
        setResultCode(status(context));
    }
    static int status(Context context){
        UsbTrial test=UsbTrial.live;
        if(test!=null){
            switch(test.permit.stage){
                case APPROVAL:return 2801;
                case UNPLUG:case CHECKING:return 2802;
                case ARMED:return 2803;
                case BOUND:case RUNNING:return 2804;
                default:return 2805;
            }
        }
        try{
            return Calls.current==null && !context.getSystemService(TelecomManager.class).isInCall() &&
                context.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL?2800:2806;
        }catch(RuntimeException denied){return 2807;}
    }
}
