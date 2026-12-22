package app.iris;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.telecom.*;
import static app.iris.TrialPermit.Stage.*;

/** Self-targeted Android instrumentation. No exported activity can create a session. */
public final class UsbTrial extends Instrumentation {
    // Same values as Activity.RESULT_CANCELED and RESULT_OK. The PC script reads them.
    private static final int CANCELED=0,OK=-1;
    static volatile UsbTrial live;
    TrialPermit permit;
    TrialReport report;
    volatile Readiness readiness;
    void event(String reason){if(report!=null)report.event(reason);}
    void step(TrialReport.Step stage){if(report!=null)report.step(stage);}
    String ticket;
    private Context app;
    private DeviceChecks checks;
    private UiAutomation automation;
    volatile boolean offPower,visible,close;
    volatile boolean baseTX,baseRX;
    private volatile boolean attached;
    private final BroadcastReceiver power=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_POWER_CONNECTED.equals(i.getAction())){
                offPower=false;
                permit.poll(now(),false);
            }else if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))permit.end("Screen locked or switched off");
        }
    };
    static long now(){return SystemClock.elapsedRealtime();}

    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        app=getTargetContext();
        ticket=args==null?null:args.getString("ticket");
        String mode=args==null?null:args.getString("mode");
        boolean diagnostic=args!=null && "CHECK_ONLY".equals(args.getString("approval"));
        if(ticket==null || !ticket.matches("[0-9]{6}") || mode==null || !mode.matches("[123][GR]") ||
            (!diagnostic && !"ONE_TRIAL".equals(args.getString("approval"))) || !"app.iris.device".equals(app.getPackageName()) || live!=null){
            finish(CANCELED,new Bundle());return;
        }
        permit=new TrialPermit(now(),mode.charAt(0)-'0',mode.charAt(1)=='R',diagnostic);
        report=new TrialReport(app,permit);
        permit.observe(report::event);
        checks=new DeviceChecks(app);
        live=this;
        event(diagnostic?"No-call instrumentation started":"One-call instrumentation started");
        baseTX=checks.granted(DeviceChecks.TX);baseRX=checks.granted(DeviceChecks.RX);
        start();
    }
    boolean idle(){
        try{
            return Calls.current==null && !app.getSystemService(TelecomManager.class).isInCall()
                && checks.audio.getMode()==android.media.AudioManager.MODE_NORMAL;
        }catch(RuntimeException denied){return false;}
    }
    private boolean idleForFinish(){
        if(checks.granted(android.Manifest.permission.READ_PHONE_STATE))return idle();
        // isInCall itself needs phone access. Do not hang on a refused permission.
        return Calls.current==null && Calls.service==null &&
            checks.audio.getMode()==android.media.AudioManager.MODE_NORMAL;
    }
    String prerequisite(){
        String reason=checks.ordinary(permit.replies);
        if(!reason.isEmpty())return reason;
        if(!checks.unlocked())return "Unlock the phone";
        if(checks.lowBattery())return "Battery too low or unavailable";
        if(!app.getSystemService(NotificationManager.class).areNotificationsEnabled())return "Call notifications are disabled";
        if(checks.audio.isMusicActive())return "Pause media first";
        if(!checks.audio.getActiveRecordingConfigurations().isEmpty())return "Another recording is active";
        if(!idle())return "Phone must be idle";
        return "";
    }
    void approve(){
        if(permit.stage!=APPROVAL)return;
        try{
            String reason=prerequisite();
            if(!reason.isEmpty()){permit.end(reason);return;}
            if(!visible || checks.power()<=0){permit.end("Start with USB connected");return;}
            permit.approve(now());
        }catch(RuntimeException error){permit.end("Unable to verify device state");}
    }
    void cancel(){
        permit.end("Cancelled by owner");
        close=true;
    }
    private boolean eligible(String permission){
        return checks.granted(permission) ||
            app.checkPermission(permission,-1,android.os.Process.SHELL_UID)==PackageManager.PERMISSION_GRANTED;
    }
    private void verify()throws Exception{
        if(permit.stage!=CHECKING)return;
        readiness=MailStore.IO.submit(()->Readiness.inspect(app,permit.replies)).get(12,java.util.concurrent.TimeUnit.SECONDS);
        if(permit.stage!=CHECKING)return;
        if(!readiness.failure.isEmpty()){permit.end(readiness.failure);return;}
        int count=Readiness.candidates(checks,permit.endpoint);
        if(count<=0){permit.end(count<0?"Communication devices unavailable":
            permit.endpoint==2?"No Bluetooth call headset available":permit.endpoint==3?"No wired call headset available":"No earpiece available");return;}
        event("Greeting, recording mode, output candidate and storage checked");
        if(!eligible(DeviceChecks.TX)){permit.end("Android test identity lacks MODIFY_PHONE_STATE");return;}
        if(permit.replies && !eligible(DeviceChecks.RX)){permit.end("Android test identity lacks CAPTURE_AUDIO_OUTPUT");return;}
        automation=getUiAutomation(UiAutomation.FLAG_DONT_USE_ACCESSIBILITY |
            UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        if(automation==null){permit.end("Android did not supply UiAutomation");return;}
        if(checks.power()!=0){permit.end("Power changed during authorization");return;}
        if(!visible){permit.end("Setup screen closed");return;}
        String missing=prerequisite();
        if(!missing.isEmpty()){permit.end(missing);return;}
        permit.verify(new TrialPermit.Platform(){
            public boolean available(boolean input){
                return live==UsbTrial.this && automation!=null && eligible(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public boolean granted(boolean input){return checks.granted(input?DeviceChecks.RX:DeviceChecks.TX);}
            public void open(boolean input){
                if(!offPower || !checks.unlocked() || checks.power()!=0)throw new IllegalStateException();
                // Only the explicitly requested permission, inside this instrumented process.
                automation.adoptShellPermissionIdentity(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public void close(){automation.dropShellPermissionIdentity();}
        },now());
    }
    private void loop()throws Exception{
        while(permit.stage!=DONE){
            long time=now();
            int powerState=checks.power();
            if(powerState<0){permit.end("Android power state unavailable");break;}
            offPower=powerState==0;
            permit.poll(time,offPower);
            TrialPermit.Stage phase=permit.stage;
            if(phase==DONE)break;
            if(!checks.unlocked()){permit.end("Phone locked");break;}
            String missing=checks.ordinary(permit.replies);
            if(!missing.isEmpty()){permit.end(missing);break;}
            if(phase==UNPLUG){
                if(!visible){permit.end("Setup screen closed");break;}
                if(permit.unplug(time,offPower))verify();
            }
            SystemClock.sleep(160);
        }
    }
    @Override public void onStart(){
        try{
            IntentFilter filter=new IntentFilter(Intent.ACTION_POWER_CONNECTED);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            app.registerReceiver(power,filter,Context.RECEIVER_NOT_EXPORTED);attached=true;
            String problem=prerequisite();
            if(!problem.isEmpty())permit.end(problem);
            else if(checks.power()<=0)permit.end("No USB power detected at startup");
            app.startActivity(Screens.main(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            loop();
        }catch(java.util.concurrent.TimeoutException slow){permit.end("Encrypted library check timed out");}
        catch(SecurityException denied){permit.end("Android denied instrumentation access");}
        catch(Exception denied){permit.end("Android instrumentation or device checks unavailable");}
        finally{
            permit.end("Instrumentation ended");
            if(permit.cleanupFailed && automation!=null){
                try{automation.dropShellPermissionIdentity();}catch(RuntimeException ignored){}
            }
            if(attached)app.unregisterReceiver(power);
            // Finishing instrumentation can stop the dialer. Release access first, then wait for idle.
            long limit=now()+90000,idleSince=0;
            while(true){
                if(!idleForFinish())idleSince=0;
                else if(idleSince==0)idleSince=now();
                else if(now()-idleSince>1800 && (permit.cleanupFailed || close || now()>limit))break;
                SystemClock.sleep(200);
            }
            if(live==this)live=null;
            Bundle result=new Bundle();
            result.putString("cleanup",permit.cleanup);
            finish(permit.cleanupFailed || !(permit.completed || permit.diagnosticPassed)?CANCELED:OK,result);
        }
    }
    @Override public void onDestroy(){
        if(permit!=null)permit.end("Instrumentation destroyed");
        if(live==this)live=null;
        super.onDestroy();
    }
}
