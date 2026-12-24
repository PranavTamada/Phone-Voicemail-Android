package app.iris.core.audio.trial;

import android.app.role.RoleManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import app.iris.data.Vault;
import app.iris.domain.Session;

/**
 * Source adapter for an already authorized external developer test host, API 31+.
 * No component, permission requests, automatic answer, endpoint changes or grant mechanism.
 * The host remains responsible for Telecom identity, foreground focus and positive consent.
 */
public final class AndroidTrial implements Runner.Evidence {
    public interface Host extends Runner.Evidence {}
    public static AndroidTrial ready(Context context,Host host,Object call,String route,String path,String sim,
                                     int endpoint,Session.Choice choice,long expires)throws Exception{
        Gate gate=new Gate(call,true);
        gate.update(true,true,route,path,sim,true);
        Trial.require(gate.stabilize(gate.revision),"unstableRoute");
        return new AndroidTrial(context,host,gate,call,gate.revision,endpoint,choice,expires);
    }
    public AutoCloseable permission(boolean input)throws Exception{return host.permission(input);}
    public boolean progress(long now){return host.progress(now);}
    public boolean limited(){return runner.limited;}
    public boolean discard(){return host.discard();}
    public boolean cut(){return runner.cut;}
    public long recordedMillis(){return runner.recordedMillis;}
    public long greetingMillis(){
        Trial t=runner.trial;
        return t==null?0:Math.max(0L,t.head-t.pre-Trial.LEAD)*1000/Trial.HZ;
    }
    public void timing(String event){host.timing(event);}
    public void phase(String phase){host.phase(phase);}
    private final Context context;
    private final AudioManager audio;
    private final Runner.Evidence host;
    private final Runner runner;
    private final Gate gate;
    private final int endpoint;
    private final boolean replies;

    AndroidTrial(Context context,Runner.Evidence host,Gate gate,Object owner,long revision,
                 int endpoint,Session.Choice choice,long expires){
        this.context=context;
        audio=context.getSystemService(AudioManager.class);
        this.host=host;this.gate=gate;this.endpoint=endpoint;replies=choice.replies;
        runner=new Runner(gate,owner,revision,this,choice,expires);
    }
    public static boolean matches(int endpoint,int port){
        switch(endpoint){
            case 1:return port==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
            case 2:return port==AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                port==AudioDeviceInfo.TYPE_BLE_HEADSET || port==AudioDeviceInfo.TYPE_HEARING_AID;
            case 3:return port==AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                port==AudioDeviceInfo.TYPE_WIRED_HEADPHONES || port==AudioDeviceInfo.TYPE_USB_HEADSET;
            default:return false;
        }
    }
    // The screen may be off and the phone locked. The call, mute, route and source are checked instead.
    public boolean live(){return host.live();}
    public boolean secondCall(Object owner){return host.secondCall(owner);}
    public boolean incomplete(){return runner.incomplete;}
    /** A complete message is being saved although the lending process died. */
    public boolean unreleased(){return runner.unreleased;}
    public boolean consent(){return host.consent();}
    public boolean cleanRemoteEnd(Object owner){return host.cleanRemoteEnd(owner);}
    public Session.Access access(){
        if(Build.VERSION.SDK_INT<31 || !context.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER))return null;
        Session.Access access=host.access();
        if(access==null || !access.authorized || !access.dialer)return null;
        if(replies && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return null;
        if(cleanRemoteEnd(gate.owner))return access;
        AudioDeviceInfo device=audio.getCommunicationDevice();
        if(device==null || device.getId()<=0 || !matches(endpoint,device.getType()) ||
            !audio.isMicrophoneMute() || audio.getMode()!=AudioManager.MODE_IN_CALL)return null;
        synchronized(gate){
            if(!gate.path.equals(device.getType()+"-"+device.getId()))return null;
        }
        return access;
    }
    private volatile boolean closed;
    public boolean audioReleased(){return closed;}
    public String execute(Vault vault)throws Exception{
        Downlink input=replies?new Downlink(runner):null;
        Handset output=new Handset(audio,runner);
        try{return runner.execute(output,input,vault);}
        finally{
            try{if(input!=null)input.close();}
            finally{closed=output.released && (input==null || input.released);}
        }
    }
    public static String problem(Exception error){
        if(error instanceof SecurityException)return "Android denied call audio access";
        if(error instanceof java.io.IOException || error instanceof java.security.GeneralSecurityException)
            return "Private storage or recording verification failed";
        if(error instanceof Trial.Stop){
            String code=error.getMessage();
            if(code.startsWith("rx"))return "Caller audio unavailable · "+code;
            if(code.equals("routeChanged") || code.equals("preferenceFailed") || code.equals("noUniqueTX"))
                return "Android did not confirm the call output";
            return "Audio stopped · "+code;
        }
        return "Voicemail interrupted. Check phone access.";
    }
    public void stop(){runner.stop();}
    public void saveNow(){runner.saveRequested=true;}
}
