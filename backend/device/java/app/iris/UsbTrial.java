package app.iris;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.telecom.*;

/**
 * The PC-started voicemail session: self-targeted Android instrumentation that serves calls until it is
 * stopped, the phone restarts or the process dies. No exported activity can create one.
 */
public final class UsbTrial extends Instrumentation {
    // Same values as Activity.RESULT_CANCELED and RESULT_OK.
    private static final int CANCELED=0,OK=-1;
    static volatile UsbTrial live;
    SessionPermit session;
    TrialReport report;
    volatile Readiness readiness;
    String ticket;
    private Context app;
    private DeviceChecks checks;
    private UiAutomation automation;
    volatile boolean visible,close;
    volatile boolean baseTX,baseRX;
    private volatile boolean attached;
    /** Whether Android still answers the connection that lends permissions. */
    java.util.function.BooleanSupplier link=()->false;
    static long now(){return SystemClock.elapsedRealtime();}

    void event(String reason){if(report!=null)report.event(reason);}
    void step(TrialReport.Step stage){if(report!=null)report.step(stage);}
    /** The latest call's permit, or null before the first call. */
    CallPermit permit(){return session==null?null:session.current();}
    /** A live answer to "can the next call be handled", never a remembered one. */
    boolean ready(){
        if(live!=this || session==null || session.stage!=SessionPermit.Stage.READY || !link.getAsBoolean())return false;
        try{return checks.ordinary(false).isEmpty();}
        catch(RuntimeException denied){return false;}
    }
    /** Ends the session. Access is released at once; the process ends once the phone is idle. */
    void stop(String reason){
        session.end(reason);
        close=true;
    }
    void attach(Context context){
        app=context;
        checks=new DeviceChecks(context);
    }

    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        ticket=args==null?null:args.getString("ticket");
        if(ticket==null || !ticket.matches("[0-9]{6}") || !"SESSION".equals(args.getString("approval")) ||
            !"app.iris.device".equals(getTargetContext().getPackageName()) || live!=null){
            finish(CANCELED,new Bundle());return;
        }
        session=new SessionPermit(now());
        report=new TrialReport(getTargetContext(),this);
        session.observe(report::event);
        attach(getTargetContext());
        live=this;
        event("Voicemail session started");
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
    /** What must be true when the owner approves. Each call is checked again on its own. */
    String prerequisite(){
        String reason=checks.ordinary(true);
        if(!reason.isEmpty())return reason;
        if(!checks.unlocked())return "Unlock the phone";
        if(!app.getSystemService(NotificationManager.class).areNotificationsEnabled())return "Call notifications are disabled";
        if(!idle())return "Phone must be idle";
        return "";
    }
    void approve(){
        if(session.stage!=SessionPermit.Stage.APPROVAL)return;
        try{
            String reason=prerequisite();
            if(!reason.isEmpty()){session.end(reason);return;}
            if(!visible){session.end("Setup screen closed");return;}
            session.approve(now());
        }catch(RuntimeException error){session.end("Unable to verify device state");}
    }
    private boolean eligible(String permission){
        return checks.granted(permission) ||
            app.checkPermission(permission,-1,android.os.Process.SHELL_UID)==PackageManager.PERMISSION_GRANTED;
    }
    private void verify(){
        if(!eligible(DeviceChecks.TX)){session.end("Android test identity lacks MODIFY_PHONE_STATE");return;}
        if(!eligible(DeviceChecks.RX)){session.end("Android test identity lacks CAPTURE_AUDIO_OUTPUT");return;}
        automation=getUiAutomation(UiAutomation.FLAG_DONT_USE_ACCESSIBILITY |
            UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        if(automation==null){session.end("Android did not supply UiAutomation");return;}
        link=()->{
            try{return automation.getServiceInfo()!=null;}
            catch(RuntimeException lost){return false;}
        };
        boolean checked=session.check(new CallPermit.Platform(){
            public boolean available(boolean input){
                return live==UsbTrial.this && link.getAsBoolean() && eligible(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public boolean granted(boolean input){return checks.granted(input?DeviceChecks.RX:DeviceChecks.TX);}
            public void open(boolean input){
                if(live!=UsbTrial.this)throw new IllegalStateException();
                // Only the explicitly requested permission, inside this instrumented process.
                automation.adoptShellPermissionIdentity(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public void close(){automation.dropShellPermissionIdentity();}
        },now());
        if(checked)SessionNotice.ready(app);
    }
    private void loop(){
        long shown=now();
        while(session.stage!=SessionPermit.Stage.ENDED){
            session.poll(now());
            if(session.stage==SessionPermit.Stage.ENDED)break;
            // Losing the phone role or phone access ends the session. Calls then ring normally.
            String missing=checks.ordinary(false);
            if(!missing.isEmpty()){session.end(missing);break;}
            if(session.stage==SessionPermit.Stage.CHECKING && idle())verify();
            if(session.stage==SessionPermit.Stage.READY){
                if(!link.getAsBoolean()){session.end("Android session connection was lost");break;}
                // The notice expires by itself, so it cannot outlive a session that died.
                if(now()-shown>SessionNotice.REFRESH_MS){SessionNotice.ready(app);shown=now();}
            }
            SystemClock.sleep(500);
        }
    }
    @Override public void onStart(){
        try{
            String problem=checks.ordinary(false);
            if(!problem.isEmpty())session.end(problem);
            app.getSharedPreferences("iris",0).edit().putBoolean("voicemailSessionUsed",true).apply();
            app.startActivity(Screens.main(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            loop();
        }catch(SecurityException denied){session.end("Android denied instrumentation access");}
        catch(Exception denied){session.end("Android instrumentation or device checks unavailable");}
        finally{
            session.end("Instrumentation ended");
            if(session.cleanupFailed && automation!=null){
                try{automation.dropShellPermissionIdentity();}catch(RuntimeException ignored){}
            }
            SessionNotice.off(app);
            // Finishing instrumentation can stop the dialer. Release access first, then wait for idle.
            long limit=now()+90000,idleSince=0;
            while(true){
                if(!idleForFinish())idleSince=0;
                else if(idleSince==0)idleSince=now();
                else if(now()-idleSince>1800 && (session.cleanupFailed || close || now()>limit))break;
                SystemClock.sleep(200);
            }
            if(live==this)live=null;
            Bundle result=new Bundle();
            result.putString("cleanup",session.cleanup);
            finish(session.cleanupFailed?CANCELED:OK,result);
        }
    }
    @Override public void onDestroy(){
        if(session!=null)session.end("Instrumentation destroyed");
        if(live==this)live=null;
        super.onDestroy();
    }
}
