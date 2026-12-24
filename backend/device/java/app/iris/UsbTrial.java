package app.iris;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.telecom.*;

/**
 * The PC-started voicemail session: self-targeted Android instrumentation that serves calls until it is
 * stopped, the phone restarts or the process dies. No exported activity can create one. The watcher on the
 * phone may start it again with the token from the start the owner approved.
 */
public final class UsbTrial extends Instrumentation {
    // Same values as Activity.RESULT_CANCELED and RESULT_OK.
    private static final int CANCELED=0,OK=-1;
    static volatile UsbTrial live;
    SessionPermit session;
    TrialReport report;
    volatile Readiness readiness;
    String ticket;
    /** The watcher's token from this start. Never shown, logged or stored in the clear. */
    String token;
    /** Restarted by the watcher with a token that the owner's approval still covers. */
    boolean resumed;
    /** The first session after a tap in Iris. The start closed Iris, so Iris opens again. */
    boolean show;
    /** How often to ask whether the lending process is alive. Must stay well under 15 seconds. */
    static final long PING_MS=5000;
    private Context app;
    private DeviceChecks checks;
    UiAutomation automation;
    volatile boolean visible,close;
    volatile boolean baseTX,baseRX;
    /** Permissions are all we borrow, so accessibility stays out of it. */
    static final int AUTOMATION_FLAGS=UiAutomation.FLAG_DONT_USE_ACCESSIBILITY |
        UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES;
    private volatile boolean attached;
    /**
     * Android gave this session the object that lends permissions. We open it without accessibility, so it has
     * no state we may ask about. Only the permission probe before each answer proves that it still lends.
     */
    boolean linked(){return automation!=null;}
    static long now(){return SystemClock.elapsedRealtime();}

    void event(String reason){if(report!=null)report.event(reason);}
    void step(TrialReport.Step stage){if(report!=null)report.step(stage);}
    /** The latest call's permit, or null before the first call. */
    CallPermit permit(){return session==null?null:session.current();}
    /** A live answer to "can the next call be handled", never a remembered one. */
    boolean ready(){
        if(live!=this || session==null || session.stage!=SessionPermit.Stage.READY || !linked())return false;
        try{return checks.ordinary(false).isEmpty();}
        catch(RuntimeException denied){return false;}
    }
    /** Ends the session for good. Access is released at once; the process ends once the phone is idle. */
    void stop(String reason){
        KeepOn.stop(app);
        session.end(reason);
        close=true;
    }
    void attach(Context context){
        app=context;
        checks=new DeviceChecks(context);
    }

    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        if(begin(args))start();
    }
    /** False when the arguments are not a start this app accepts. */
    boolean begin(Bundle args){
        ticket=args==null?null:args.getString("ticket");
        if(ticket==null || !ticket.matches("[0-9]{6}") || !"SESSION".equals(args.getString("approval")) ||
            !"app.iris.device".equals(getTargetContext().getPackageName()) || live!=null){
            finish(CANCELED,new Bundle());return false;
        }
        session=new SessionPermit(now());
        report=new TrialReport(getTargetContext(),this);
        session.observe(report::event);
        attach(getTargetContext());
        live=this;
        event("Voicemail session started");
        Faults.install(app);
        // A new instrumentation removed every alarm of this app. This one covers a start that dies at once.
        if(KeepOn.wanted(app))OffWatch.alive(app);
        token=args.getString("token");
        boolean restart=args.getString("restart")!=null;
        // A new start from the PC replaces the last approval, whatever its watcher was waiting for.
        if(!restart)KeepOn.stop(app);
        resumed=session.resume(restart && KeepOn.accepts(app,token));
        show=resumed && args.getString("show")!=null;
        baseTX=checks.granted(DeviceChecks.TX);baseRX=checks.granted(DeviceChecks.RX);
        return true;
    }
    boolean idle(){
        try{
            return Voicemail.finished() && Calls.current==null && !app.getSystemService(TelecomManager.class).isInCall()
                && checks.audio.getMode()==android.media.AudioManager.MODE_NORMAL;
        }catch(RuntimeException denied){return false;}
    }
    private boolean idleForFinish(){
        if(checks.granted(android.Manifest.permission.READ_PHONE_STATE))return idle();
        // isInCall itself needs phone access. Do not hang on a refused permission.
        return Voicemail.finished() && Calls.current==null && Calls.service==null &&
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
            if(session.approve(now()))KeepOn.approve(app,token);
        }catch(RuntimeException error){session.end("Unable to verify device state");}
    }
    private boolean eligible(String permission){
        return checks.granted(permission) ||
            app.checkPermission(permission,-1,android.os.Process.SHELL_UID)==PackageManager.PERMISSION_GRANTED;
    }
    void verify(){
        if(!eligible(DeviceChecks.TX)){session.end("Android test identity lacks MODIFY_PHONE_STATE");return;}
        if(!eligible(DeviceChecks.RX)){session.end("Android test identity lacks CAPTURE_AUDIO_OUTPUT");return;}
        automation=getUiAutomation(AUTOMATION_FLAGS);
        if(automation==null){session.end("Android did not supply UiAutomation");return;}
        boolean checked=session.check(new CallPermit.Platform(){
            public boolean available(boolean input){
                return live==UsbTrial.this && linked() && eligible(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public boolean granted(boolean input){return checks.granted(input?DeviceChecks.RX:DeviceChecks.TX);}
            public void open(boolean input){
                if(live!=UsbTrial.this)throw new IllegalStateException();
                // Only the explicitly requested permission, inside this instrumented process.
                automation.adoptShellPermissionIdentity(input?DeviceChecks.RX:DeviceChecks.TX);
            }
            public void close(){automation.dropShellPermissionIdentity();}
            public void ping(){askLender();}
        },now());
        if(checked){
            tellWatcher();
            SessionNotice.on(app);
            SessionLog.add(app,resumed?"Voicemail ready again after a restart":"Voicemail ready · approved by you");
        }
    }
    /**
     * "am instrument" prints this into the watcher's result file at once. If the phone then closes Iris, the watcher
     * knows that voicemail had worked and does not wait as long as after a failed start.
     */
    private void tellWatcher(){
        Bundle on=new Bundle();on.putString(REPORT_KEY_STREAMRESULT,"ready=yes\n");
        try{sendStatus(0,on);}catch(RuntimeException gone){/* Only the next wait is longer. */}
    }
    /**
     * Gives back a permission we do not hold. That changes nothing, and Android passes it through the
     * "am instrument" process, so it throws when that process has died.
     */
    void askLender(){automation.dropShellPermissionIdentity();}
    private void loop(){
        long shown=now(),asked=now();
        while(session.stage!=SessionPermit.Stage.ENDED){
            session.poll(now());
            if(session.stage==SessionPermit.Stage.ENDED)break;
            // Losing the phone role or phone access ends the session. Calls then ring normally.
            if(session.stage!=SessionPermit.Stage.READY || now()-asked>=PING_MS){
                String missing=checks.ordinary(false);
                if(!missing.isEmpty()){session.end(missing);break;}
            }
            if(session.stage==SessionPermit.Stage.CHECKING && idle())verify();
            if(session.stage==SessionPermit.Stage.READY){
                if(now()-asked>=PING_MS){
                    session.ping();asked=now();
                    if(session.stage!=SessionPermit.Stage.READY)continue;
                }
                if(now()-shown>OffWatch.REARM){
                    OffWatch.alive(app);
                    if(!SessionService.shown)SessionNotice.plain(app);
                    if(unsaved && idle())recover(app);
                    shown=now();
                }
            }
            // Android does not count sleep here, so this never wakes the phone.
            SystemClock.sleep(session.stage==SessionPermit.Stage.READY?1000:300);
        }
    }
    /** A kill or a full phone may have cut off a message. True until its finished part is a message. */
    static volatile boolean unsaved=true;
    static void recover(Context context){
        if(!unsaved)return;
        unsaved=false;
        Context app=context.getApplicationContext()==null?context:context.getApplicationContext();
        MailStore.IO.execute(()->{
            try{if(!MailStore.storage(app).recover().isEmpty())SessionNotice.saved(app);}
            // Still no room. The idle session, the next start and the Voicemail page try again.
            catch(Exception later){unsaved=true;}
        });
    }
    @Override public void onStart(){
        try{
            SessionLog.exits(app);
            String problem=checks.ordinary(false);
            if(!problem.isEmpty())session.end(problem);
            app.getSharedPreferences("iris",0).edit().putBoolean("voicemailSessionUsed",true).apply();
            // The owner approved this already. Whatever is on the screen stays there.
            recover(app);
            if(!resumed || show)app.startActivity(Screens.main(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            loop();
        }catch(SecurityException denied){session.end("Android denied instrumentation access");}
        catch(Exception denied){session.end("Android instrumentation or device checks unavailable");}
        finally{
            session.end("Instrumentation ended");
            if(session.cleanupFailed && automation!=null){
                try{automation.dropShellPermissionIdentity();}catch(RuntimeException ignored){}
            }
            SessionLog.add(app,"Voicemail stopped · "+SafeReasons.filter(session.result));
            SessionNotice.down(app,SafeReasons.filter(session.result));
            // Finishing instrumentation can stop the dialer. Release access first, then wait for idle.
            long limit=now()+90000,idleSince=0;
            while(true){
                if(!idleForFinish())idleSince=0;
                else if(idleSince==0)idleSince=now();
                // The watcher is waiting to start again, so there is no reason to linger.
                else if(now()-idleSince>1800 && (session.cleanupFailed || close || KeepOn.wanted(app) || now()>limit))break;
                SystemClock.sleep(200);
            }
            if(live==this)live=null;
            leave();
        }
    }
    /** Longer than either watcher needs to notice that "am instrument" has ended. */
    private static final long NOTICED_MS=25000;
    /**
     * Android can refuse the connection, for example while another automation tool holds it, and finish() then
     * fails as well. "am instrument" would wait for ever and the watcher with it. Only the end of this process
     * ends that wait. A watcher that has asked is not waiting any more.
     */
    private boolean stuck(){
        if(!KeepOn.wanted(app))return false;
        long since=now();
        while(!TrialStatus.asked && automation!=null && now()-since<NOTICED_MS)SystemClock.sleep(200);
        if(TrialStatus.asked)return false;
        while(!idleForFinish())SystemClock.sleep(200);
        return !TrialStatus.asked && KeepOn.wanted(app);
    }
    /** Finishes the instrumentation, or carries on as an ordinary dialer when nobody is left to finish it with. */
    private void leave(){
        boolean lends=true;
        if(automation!=null)try{askLender();}catch(RuntimeException gone){lends=false;}
        if(lends)try{
            Bundle result=new Bundle();
            result.putString("cleanup",session.cleanup);
            // The watcher reads this. After Stop it must not start again.
            result.putString("keep",KeepOn.wanted(app)?"yes":"no");
            finish(session.cleanupFailed?CANCELED:OK,result);
            return;
        }catch(RuntimeException gone){/* The lending process died in between. */}
        // finish() would throw here and take the dialer down with it. Without it the process simply stays.
        boolean borrowed=!baseTX && checks.granted(DeviceChecks.TX) || !baseRX && checks.granted(DeviceChecks.RX);
        boolean stuck=!borrowed && stuck();
        SessionLog.add(app,borrowed?"Iris closed itself to give back a permission":
            stuck?"Iris closed itself so that voicemail can start again":"The dialer stays on without voicemail");
        // Nobody can give a borrowed permission back any more. Android does when the process ends. The phone is idle.
        if(borrowed || stuck)android.os.Process.killProcess(android.os.Process.myPid());
    }
    @Override public void onDestroy(){
        if(session!=null)session.end("Instrumentation destroyed");
        if(live==this)live=null;
        super.onDestroy();
    }
}
