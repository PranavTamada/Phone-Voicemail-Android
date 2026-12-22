package app.iris;

import android.app.role.RoleManager;
import android.content.*;
import android.media.*;
import android.os.*;
import app.iris.core.audio.PcmRates;
import app.iris.data.PcmFile;
import app.iris.domain.Catalog;
import app.iris.domain.Providers;
import android.content.pm.PackageManager;
import android.telephony.*;
import java.util.*;

/** A fresh, read-only snapshot. Never use diagnostics as evidence to authorize a call. */
final class Capabilities {
    enum State { SUPPORTED, UNSUPPORTED, ORDINARY_PERMISSION, SYSTEM_AUTHORIZATION,
        DEVELOPER_TEST, ACTIVE_CALL_REQUIRED, TEMPORARILY_UNAVAILABLE, UNVERIFIED }
    State tx=State.SYSTEM_AUTHORIZATION,rx=State.SYSTEM_AUTHORIZATION,bluetooth=State.UNVERIFIED;
    State greeting,preview;
    boolean dialer,roleOffered,radio,voice,voiceKnown,calling,telecom,session,ordinary=true,wantsReply=true;
    boolean storage,greetingOK,notice,enabled=true,saver,idle,notifications;
    Providers.Kind provider;
    Providers.Level level;
    int inputs,outputs,voiceSubscriptions=-1;
    String visual="Unverified";
    String recording="Library unavailable",permissions="",mediaRoutes="",callRoutes="Unverified";
    String localFailure="",trialFailure="",cleanup="No temporary access used",defaultAudio;
    boolean canCall,phoneState,mic;
    long capacity;
    static final String VERSION="0.31";
    String problem="",defaultStatus="Library unavailable",processing="",devices="";
    final String checked=java.time.Instant.now().toString();
    private void platform(Context context){
        PackageManager pm=context.getPackageManager();
        radio=pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        calling=Build.VERSION.SDK_INT>=33?pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_CALLING):radio;
        telecom=Build.VERSION.SDK_INT>=33?pm.hasSystemFeature(PackageManager.FEATURE_TELECOM):
            context.getSystemService(android.telecom.TelecomManager.class)!=null;
        try{
            TelephonyManager phone=context.getSystemService(TelephonyManager.class);
            if(phone!=null){
                voice=Build.VERSION.SDK_INT>=35?phone.isDeviceVoiceCapable():phone.isVoiceCapable();
                voiceKnown=true;
                if(calling && context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)==0){
                    try{visual=phone.getVisualVoicemailPackageName()==null?"None reported":"Handler present";}
                    catch(RuntimeException unsupported){visual="Unverified";}
                    if(Build.VERSION.SDK_INT>=35)voiceSubscriptions=Api35.voiceCount(context);
                }
            }
        }catch(RuntimeException unavailable){voiceKnown=false;}
        RoleManager roles=context.getSystemService(RoleManager.class);
        roleOffered=roles!=null && roles.isRoleAvailable(RoleManager.ROLE_DIALER);
        dialer=roles!=null && roles.isRoleHeld(RoleManager.ROLE_DIALER);
        PowerManager power=context.getSystemService(PowerManager.class);
        saver=power.isPowerSaveMode();idle=power.isDeviceIdleMode();
        notifications=context.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
        canCall=context.checkSelfPermission(android.Manifest.permission.CALL_PHONE)==0;
        mic=context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0;
        phoneState=context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)==0;
        permissions="Outgoing calls "+canCall+" · phone state "+phoneState+" · microphone "+mic+
            " · notifications "+notifications;
        processing=CallProcessing.label(Calls.current);
    }
    @android.annotation.TargetApi(35)
    private static class Api35 {
        static int voiceCount(Context context){
            try{
                List<SubscriptionInfo> active=context.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
                if(active==null)return -1;
                int count=0;
                for(SubscriptionInfo item:active)
                    if(item.getServiceCapabilities().contains(SubscriptionManager.SERVICE_CAPABILITY_VOICE))count++;
                return count;
            }catch(RuntimeException unavailable){return -1;}
        }
    }
    private void library(Context context){
        if(!(context instanceof Main))return;
        LocalMail mail=((Main)context).mail;
        if(!mail.ready || !mail.lock.open || mail.vault==null)return;
        try{
            Catalog c=mail.vault.load();
            enabled=c.voicemailEnabled;wantsReply=c.recordReplies;
            recording="Replies "+(c.recordReplies?"on":"off")+(c.silenceSeconds==0?
                " · until disconnect, no initial timer":" · speech wait "+c.waitSeconds+" s · silence "+c.silenceSeconds+" s");
            Catalog.Greeting g=c.greetings.get(c.fallback);
            if(g==null){defaultStatus="No default selected";return;}
            wantsReply=g.replies;
            notice=!g.replies || g.disclosed;
            if(!g.enabled){defaultStatus="Disabled";return;}
            try(PcmFile.Source src=mail.vault.source(g.audio)){
                greetingOK=src.millis()==g.duration && g.duration>=100 &&
                    g.duration<=PcmRates.GREETING_SECONDS*1000 && src.verify();
            }
            if(greetingOK)defaultAudio=g.audio;
            defaultStatus=!greetingOK?"Silent or invalid":!notice?"Review recording disclosure":
                !wantsReply?"Greeting only":!c.recordReplies?"Reply recording off":"Recording notice confirmed";
            if(wantsReply && !c.recordReplies)enabled=false;
        }catch(Exception damaged){defaultStatus="Cannot verify recording";}
    }
    int endpoints,headsets,telephonyIn,telephonyOut,activeType=-1;
    long free,heap;
    String rates="",authorization="No standalone call audio provider";
    static Capabilities inspect(Context context){
        Capabilities c=new Capabilities();
        c.platform(context);c.library(context);
        Runtime vm=Runtime.getRuntime();
        c.heap=vm.maxMemory()-vm.totalMemory()+vm.freeMemory();
        c.free=context.getNoBackupFilesDir().getUsableSpace();
        c.capacity=context.getNoBackupFilesDir().getTotalSpace();
        c.localFailure=PhoneChecks.localFailure(context);
        AudioManager audio=context.getSystemService(AudioManager.class);
        Set<String> media=new LinkedHashSet<>(),routes=new LinkedHashSet<>();
        TreeSet<Integer> inputTypes=new TreeSet<>(),outputTypes=new TreeSet<>();
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_ALL)){
            if(d.isSource()){c.inputs++;inputTypes.add(d.getType());}
            if(d.isSink()){c.outputs++;outputTypes.add(d.getType());}
            if(d.getType()==AudioDeviceInfo.TYPE_TELEPHONY){
                if(d.isSource())c.telephonyIn++;
                if(d.isSink())c.telephonyOut++;
            }
            if(d.isSink() && d.getId()>0 && PcmPlayer.allowed(d,true)){c.endpoints++;media.add(type(d.getType()));}
        }
        c.mediaRoutes=media.isEmpty()?"None reported":String.join(", ",media);
        c.devices="Inputs "+c.inputs+" · types "+inputTypes+"\nOutputs "+c.outputs+" · types "+outputTypes;
        if(Build.VERSION.SDK_INT>=31)try{
            for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices()){
                int type=d.getType();routes.add(type(type));
                if(type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO || type==AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        type==AudioDeviceInfo.TYPE_HEARING_AID)c.headsets++;
            }
            c.callRoutes=routes.isEmpty()?"None reported":String.join(", ",routes);
            c.bluetooth=c.headsets==0?State.TEMPORARILY_UNAVAILABLE:State.ACTIVE_CALL_REQUIRED;
            AudioDeviceInfo active=audio.getCommunicationDevice();
            if(active!=null && audio.getMode()==AudioManager.MODE_IN_CALL)c.activeType=active.getType();
        }catch(RuntimeException ignored){c.bluetooth=State.UNVERIFIED;}
        c.preview=c.endpoints==0 || audio.getMode()!=AudioManager.MODE_NORMAL?
            State.TEMPORARILY_UNAVAILABLE:State.UNVERIFIED;
        c.greeting=context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0?State.ORDINARY_PERMISSION:
            PcmRates.select(true)==0?State.UNSUPPORTED:audio.getMode()!=AudioManager.MODE_NORMAL ||
            PcmFile.remaining(c.free,16000)==0?State.TEMPORARILY_UNAVAILABLE:State.SUPPORTED;
        StringBuilder samples=new StringBuilder();
        for(int hz:PcmRates.RATES){
            samples.append("\n").append(hz).append(" Hz");
            for(int format:new int[]{AudioFormat.ENCODING_PCM_16BIT,AudioFormat.ENCODING_PCM_FLOAT}){
                samples.append("   ").append(min(hz,true,format)).append("/").append(min(hz,false,format));
            }
        }
        c.rates=samples.toString();
        c.storage=PcmFile.remaining(c.free,16000)>0;
        Voicemail.inspect(context,c);
        boolean configured=c.telecom && c.voiceKnown && c.voiceSubscriptions!=0 && c.dialer && c.ordinary && c.greetingOK && c.notice && c.enabled &&
            (!c.wantsReply || c.storage) && c.problem.isEmpty();
        c.level=Providers.level(c.calling && (!c.voiceKnown || c.voice),configured,c.provider,c.session,false);
        return c;
    }
    static String type(int kind){
        switch(kind){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return "Phone speaker";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:return "Earpiece";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:return "Wired headset";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return "Wired headphones";
            case AudioDeviceInfo.TYPE_USB_HEADSET:return "USB headset";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return "Bluetooth call audio";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:return "Bluetooth media";
            case AudioDeviceInfo.TYPE_BLE_HEADSET:return "Bluetooth LE headset";
            case AudioDeviceInfo.TYPE_HEARING_AID:return "Hearing aid";
            default:return "Other type "+kind;
        }
    }
    String routes(){
        return "Local greeting outputs · "+mediaRoutes+"\nCommunication devices · "+callRoutes+
            "\nCurrent call audio · "+(activeType<0?"Unverified":type(activeType))+
            "\n\nA listed device may be unavailable during calls. This check never changes the output.";
    }
    String failures(){
        return "Last local failure · "+localFailure+(trialFailure.isEmpty()?"":"\nLast test failure · "+trialFailure)+
            "\nLast cleanup · "+cleanup;
    }
    private static String min(int hz,boolean input,int format){
        int n=PcmRates.min(hz,input,format);return n>0?String.valueOf(n):"–";
    }
    String summary(){
        String status;
        if(level==Providers.Level.UNSUPPORTED)status="This device reports no cellular voice calling.";
        else if(voiceSubscriptions==0)status="No active voice subscription was reported.";
        else if(!voiceKnown)status="Cellular calling could not be verified.";
        else status=dialer?"Iris is your phone app.":roleOffered?"Choose Iris as your phone app to handle calls.":"Phone app selection is unavailable.";
        String access=provider==Providers.Kind.TRIAL?
            "SIM voicemail needs a computer-prepared test. "+(session?"A current trial still needs call and route checks.":"No call trial is active."):
            Providers.restriction(true);
        return status+"\n\n"+access+"\n\nDefault greeting · "+defaultStatus+
            "\nCall alerts · "+(notifications?"Allowed":"Off")+
            "\nStorage · "+(storage?"Available":"Low · free space before recording")+
            "\nBluetooth call outputs · "+(bluetooth==State.UNVERIFIED?"Unknown":headsets)+
            (provider==null?"":!enabled?"\nReview Manual Send and reply settings.":
                problem.isEmpty()?"":"\nTest setup · "+problem);
    }
    String report(){
        return (Voicemail.device()?"Iris Device ":"Iris ")+VERSION+" · "+checked+
            "\nNo-call snapshot · cellular delivery unverified\n"+Build.MANUFACTURER+" "+Build.MODEL+" · API "+Build.VERSION.SDK_INT+
            "\nHeap headroom "+(heap>>20)+" MiB · free disk "+(free>>20)+" of "+(capacity>>20)+" MiB"+
            "\nPermissions · "+permissions+"\nRecording · "+recording+
            "\nActive provider · "+(session?"Supervised session, recheck required":"None")+
            "\n"+failures()+
            "\nPhone setup needs no debugging. Debug settings and banking apps are not inspected." +
            "\nSIM voicemail · "+level+"\nInstalled SIM adapter · "+(provider==null?"None":provider)+
            "\nNative voicemail integration · No documented adapter"+
            "\nSystem audio processing · "+(processing.isEmpty()?"Not observed":processing)+
            "\nTelecom "+telecom+" · telephony "+radio+" · calling "+calling+
            "\nVoice capable "+(voiceKnown?String.valueOf(voice):"unverified")+" · role offered "+roleOffered+
            "\nVoice subscriptions · "+(voiceSubscriptions<0?"Unverified":voiceSubscriptions)+
            "\nCarrier visual voicemail · "+visual+" (separate from SIM audio)"+
            "\nDefault greeting · "+defaultStatus+" · alerts "+notifications+
            "\nReply storage · "+(storage?"Available":"Low")+
            (provider==null?"":"\nTest preferences · "+(enabled?"Enabled":"Check manual Send and replies"))+
            "\nBattery saver "+saver+" · idle "+idle+"\n"+devices+
            "\nDefault dialer "+(dialer?"yes":"no")+" · microphone "+greeting+
            "\nPreview "+preview+" · media outputs "+endpoints+"\nLast local player check · "+PcmPlayer.last+
            "\nBluetooth call candidates "+headsets+" · "+bluetooth+
            "\n"+routes()+
            "\nTelephony inputs/outputs "+telephonyIn+"/"+telephonyOut+
            "\nGreeting TX · "+tx+"\nCaller RX · "+rx+"\n"+authorization+(problem.isEmpty()?"":"\n"+problem)+
            "\nMono minimum bytes in/out · PCM16 then float. A dash means unavailable. Minima cannot verify a live route."+rates;
    }
    static void copy(Main m,String report){
        if(!m.mail.resumed || !m.mail.lock.open || m.getSystemService(android.app.KeyguardManager.class).isDeviceLocked())return;
        try{
            ClipData item=ClipData.newPlainText("Iris audio",report);
            PersistableBundle privacy=new PersistableBundle();
            privacy.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            item.getDescription().setExtras(privacy);
            m.getSystemService(ClipboardManager.class).setPrimaryClip(item);
            m.toast("Diagnostics copied");
        }catch(RuntimeException unavailable){m.toast("Could not copy diagnostics");}
    }
    static void show(Main m){
        m.mail.run(()->inspect(m).report(),report->{
            if(!m.mail.resumed || !m.mail.lock.open)return;
            m.sheet().setTitle("Advanced audio diagnostics").setMessage(report)
                .setNegativeButton("Refresh",(d,i)->show(m)).setNeutralButton("Copy Diagnostics",(d,i)->copy(m,report)).setPositiveButton("Done",null).show();
        },()->m.toast("Audio capabilities unavailable. Unlock Iris and try again."));
    }
}
