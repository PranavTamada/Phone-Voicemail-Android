package app.iris;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.telecom.*;
import app.iris.core.audio.trial.AndroidTrial;
import app.iris.domain.Session;

/** Read current Android evidence. Only UsbTrial can supply an instrumentation session. */
final class DeviceChecks implements app.iris.domain.Providers.Provider {
    public app.iris.domain.Providers.Kind kind(){return app.iris.domain.Providers.Kind.TRIAL;}
    public String check(boolean replies,boolean prepare){
        return prepare?ready(replies):missing(replies);
    }
    static final String TX="android.permission.MODIFY_PHONE_STATE";
    static final String RX="android.permission.CAPTURE_AUDIO_OUTPUT";
    final Context context;
    final AudioManager audio;
    private final BatteryManager battery;
    final Call call;
    final UsbTrial test;
    DeviceChecks(Context context){this(context,null);}
    DeviceChecks(Context context,Call call){
        this.call=call;
        test=UsbTrial.live;
        this.context=context;
        audio=context.getSystemService(AudioManager.class);
        battery=context.getSystemService(BatteryManager.class);
    }
    boolean granted(String permission){
        return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }
    boolean dialer(){return context.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);}
    boolean unlocked(){
        return context.getSystemService(PowerManager.class).isInteractive()
            && !context.getSystemService(KeyguardManager.class).isDeviceLocked();
    }
    int power(){
        Intent state=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return state==null?-1:state.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
    }
    boolean lowBattery(){
        int level=battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return level<10 || level>100;
    }
    String ordinary(boolean replies){
        if(!dialer())return "Select Iris Device as the default phone app.";
        if(!granted(Manifest.permission.READ_PHONE_STATE))return "READ_PHONE_STATE missing";
        if(!granted(Manifest.permission.READ_PHONE_NUMBERS))return "READ_PHONE_NUMBERS missing";
        if(replies && !granted(Manifest.permission.RECORD_AUDIO))return "Allow recording access for caller replies.";
        return "";
    }
    /** What only the owner can give back, in plain words. No restart helps until then. Empty when nothing is missing. */
    static String blocked(Context c){
        try{
            DeviceChecks checks=new DeviceChecks(c);
            if(!checks.dialer())return "Iris is not your phone app any more.";
            return checks.ordinary(false).isEmpty()?"":"Iris lost the Phone permission.";
        }catch(RuntimeException unknown){return "";}
    }
    String missing(boolean replies){
        String basic=ordinary(replies);
        if(!basic.isEmpty())return basic;
        if(test==null || test!=UsbTrial.live)return "Voicemail is off.";
        if(!test.ready()){
            if(test.session.stage==SessionPermit.Stage.ENDED)return "Session ended · "+SafeReasons.filter(test.session.result);
            return "Voicemail session is not ready";
        }
        CallPermit permit=test.permit();
        // Before pickup there is no permit for this call yet. An open one must belong to it.
        if(permit==null || permit.stage==CallPermit.Stage.DONE)return "";
        if(!permit.valid(call,SystemClock.elapsedRealtime()))return "This call does not own the active session permit";
        if(replies && !permit.replies)return "This call was prepared for greeting only.";
        return "";
    }
    String ports(boolean replies){
        int sinks=0,sources=0;
        for(AudioDeviceInfo port:audio.getDevices(AudioManager.GET_DEVICES_ALL)){
            if(port.getType()!=AudioDeviceInfo.TYPE_TELEPHONY || port.getId()<=0)continue;
            if(port.isSink())sinks++;
            if(port.isSource())sources++;
        }
        if(sinks!=1)return "Android must expose exactly one phone-call output.";
        if(replies && sources==0)return "Android has not exposed a caller-audio input.";
        int tx=AudioTrack.getMinBufferSize(48000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(tx<=0 || tx>24576)return "The phone does not support this greeting format.";
        if(replies){
            int rx=app.iris.core.audio.PcmRates.select(false);
            if(rx<=0 || rx>64000)return "The phone does not support this recording format.";
        }
        return "";
    }
    String ready(boolean replies){
        String missing=missing(replies);
        if(!missing.isEmpty())return missing;
        if(lowBattery())return "Battery too low or unavailable";
        if(audio.isMusicActive())return "Pause other media first.";
        if(!audio.getActiveRecordingConfigurations().isEmpty())return "Another recording is active.";
        return ports(replies);
    }
    static int endpoint(CallOutputs outputs){
        CallOutputs.Option active=outputs.active;
        if(active==null || outputs.pending!=null || outputs.find(active.id)==null)return 0;
        if(active.endpoint==null){
            // Android sometimes sends a new call only the older audio state, and its endpoints much later.
            // Telecom named this route too. A Bluetooth device cannot be identified this way.
            if(outputs.modern)return 0;
            return active.route==android.telecom.CallAudioState.ROUTE_EARPIECE?CallEndpoint.TYPE_EARPIECE:
                active.route==android.telecom.CallAudioState.ROUTE_WIRED_HEADSET?CallEndpoint.TYPE_WIRED_HEADSET:0;
        }
        int kind=((CallEndpoint)active.endpoint).getEndpointType();
        return kind==CallEndpoint.TYPE_EARPIECE || kind==CallEndpoint.TYPE_WIRED_HEADSET ||
            kind==CallEndpoint.TYPE_BLUETOOTH?kind:0;
    }
    /** Names the private output of a call. Stays the same when Android replaces the older audio state with endpoints. */
    static String output(CallOutputs outputs){
        int kind=endpoint(outputs);
        return kind==0?"":kind==CallEndpoint.TYPE_BLUETOOTH?outputs.active.id:"private:"+kind;
    }
    String path(int endpoint){
        if(audio.getMode()!=AudioManager.MODE_IN_CALL)return "";
        AudioDeviceInfo d=audio.getCommunicationDevice();
        if(d==null || d.getId()<=0 || !AndroidTrial.matches(endpoint,d.getType()))return "";
        return d.getType()+"-"+d.getId();
    }
    Session.Access access(boolean replies,boolean ringing,boolean muted){
        Session.Access a=new Session.Access();
        a.ringing=ringing;
        a.dialer=dialer();a.authorized=missing(replies).isEmpty();
        CallPermit permit=a.authorized?test.permit():null;
        a.tx=permit!=null && permit.capable(false);
        a.rx=permit!=null && replies && permit.capable(true) && granted(Manifest.permission.RECORD_AUDIO);
        a.lowBattery=lowBattery();a.muted=muted && audio.isMicrophoneMute();
        a.route=!audio.isMusicActive();
        for(AudioRecordingConfiguration input:audio.getActiveRecordingConfigurations()){
            if(ringing || !replies || input.getClientAudioSource()!=MediaRecorder.AudioSource.VOICE_DOWNLINK ||
                input.isClientSilenced())a.micBusy=true;
        }
        return a;
    }
}
