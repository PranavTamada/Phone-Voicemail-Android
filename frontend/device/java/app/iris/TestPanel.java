package app.iris;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.lang.ref.WeakReference;
import static app.iris.SessionPermit.Stage.*;

/** The secure voicemail status sheet. A session can only be started from the PC. */
final class TestPanel {
    private static WeakReference<AlertDialog> current=new WeakReference<>(null);
    private final Main main;
    private final DeviceChecks checks;
    private final UsbTrial test;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LinearLayout body;
    private TextView state,report,approve,run;
    private AlertDialog dialog;
    private Readiness local;
    private String previous="",failure="",checked="";
    private boolean scanning;
    private TestPanel(Main m){
        main=m;checks=new DeviceChecks(m);test=checks.test;body=m.form();
    }
    static void show(Main m){
        AlertDialog old=current.get();
        if(old!=null && old.isShowing())return;
        new TestPanel(m).open();
    }
    static void pause(Main m){
        AlertDialog dialog=current.get();
        // Closing the sheet changes nothing about the session. An unapproved one simply expires.
        if(dialog!=null && dialog.isShowing() && dialog.getOwnerActivity()==m)dialog.dismiss();
    }
    static String yes(boolean value){return value?"Yes":"No";}
    static String route(int endpoint){return endpoint==1?"Earpiece":endpoint==2?"Bluetooth":endpoint==3?"Wired":"Unverified";}
    static String status(UsbTrial t){
        if(t==null)return "Voicemail off. Connect to the PC to start it.";
        switch(t.session.stage){
            case APPROVAL:return "Match the code with your PC, then start voicemail. Keep USB connected.";
            case CHECKING:return "Checking temporary access… Keep the phone idle.";
            case READY:return t.ready()?"Voicemail ready. You can unplug. It stays on until you stop it or the phone restarts.":
                "Voicemail session is not responding. Stop it and start again from the PC.";
            default:return "Session ended · "+SafeReasons.filter(t.session.result);
        }
    }
    static String diagnostics(DeviceChecks checks,UsbTrial test){
        StringBuilder out=new StringBuilder("Iris Device "+Capabilities.VERSION+" · API ").append(Build.VERSION.SDK_INT);
        try{
            out.append("\nDefault dialer · ").append(yes(checks.dialer()));
            out.append("\nPhone state / numbers · ").append(yes(checks.granted(Manifest.permission.READ_PHONE_STATE)))
                .append(" / ").append(yes(checks.granted(Manifest.permission.READ_PHONE_NUMBERS)));
            out.append("\nRECORD_AUDIO · ").append(yes(checks.granted(Manifest.permission.RECORD_AUDIO)));
            out.append("\nNotifications · ").append(yes(checks.context.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()));
            int power=checks.power();
            out.append("\nUSB power · ").append(power<0?"Unverified":power==0?"Disconnected":
                (power&BatteryManager.BATTERY_PLUGGED_USB)!=0?"Connected":"Other external power");
            SessionPermit s=test==null?null:test.session;
            CallPermit p=test==null?null:test.permit();
            boolean live=test!=null && test.ready();
            out.append("\nAutomatic voicemail · ").append(checks.context.getSharedPreferences("iris",0).getBoolean("autoAnswer",false)?
                "On · "+app.iris.domain.AutoAnswer.delay(checks.context.getSharedPreferences("iris",0).getInt("autoAnswerDelay",0))+" s":"Off")
                .append(" · worked on live calls in 0.34");
            out.append("\nSession · ").append(s==null?"Inactive":s.stage.name());
            out.append("\nReady for the next call · ").append(yes(live));
            if(s!=null)out.append("\nCalls handled this session · ").append(s.calls);
            if(p!=null){
                out.append("\nLast call · ").append(route(p.endpoint)).append(p.replies?" with reply":" greeting only");
                out.append(" · ").append(p.stage.name());
            }
            out.append("\nMODIFY_PHONE_STATE · ").append(access(checks.granted(DeviceChecks.TX),live,p,false));
            out.append("\nCAPTURE_AUDIO_OUTPUT · ").append(access(checks.granted(DeviceChecks.RX),live,p,true));
            if(p!=null){
                out.append("\nLast permission probes · greeting ").append(yes(p.verifiedTX));
                out.append(" / reply ").append(p.replies?yes(p.verifiedRX):"Not requested");
            }
            if(s!=null)out.append("\nCleanup · ").append(s.cleanup);
            int count=Readiness.candidates(checks,2);
            out.append("\nBluetooth call devices · ").append(count<0?"Unverified":String.valueOf(count));
            Calls service=Calls.service;
            out.append("\nCall route · ").append(service==null || Calls.current==null?"Requires active call":
                route(DeviceChecks.endpoint(service.outputs)));
            out.append("\nDelivery and caller downlink · Unverified until physical test");
            out.append("\n").append(status(test));
            String missing=checks.ordinary(true);
            if(!missing.isEmpty())out.append("\n").append(missing);
        }catch(RuntimeException denied){out.append("\nAndroid status query denied");}
        return out.toString();
    }
    private static String access(boolean granted,boolean live,CallPermit p,boolean input){
        if(p!=null && p.cleanupFailed)return "Cleanup unverified · current grant "+yes(granted);
        if(granted)return live && p.held(input)?"Currently authorized · live scope":"Granted to process";
        if(p!=null && (input?p.verifiedRX:p.verifiedTX))return "Released · authorized at preflight only";
        return "Unavailable now";
    }
    private String lastFailure(){
        if(test!=null && test.report!=null && !test.report.lastFailure.isEmpty())return test.report.lastFailure;
        return failure.isEmpty()?"No failure recorded":failure;
    }
    private String detail(){
        Readiness r=local!=null?local:test==null?null:test.readiness;
        String s=diagnostics(checks,test);
        if(test==null && KeepOn.wanted(main))s+="\nRestart · Expected from the watcher on this phone";
        if(r!=null){
            s+="\nDefault greeting · "+r.greeting+"\nRecording · "+r.recording+
                "\nStorage · "+(r.free<0?"Unverified":r.free/1048576+" MiB available");
            if(!r.failure.isEmpty())s+="\n"+r.failure;
            if(!checked.isEmpty())s+="\nLocal check · "+checked;
        }else s+="\nGreeting, recording and storage · Checking…";
        s+="\nLast failure · "+lastFailure();
        if(test!=null && test.report!=null)s+="\n\nCurrent timeline\n"+test.report.lines();
        else if(!previous.isEmpty())s+="\n\nPrevious session only\n"+previous;
        return s+"\n\nStops and restarts\n"+SessionLog.read(main);
    }
    private void scan(){
        if(scanning || !main.mail.lock.open || !main.mail.resumed)return;
        scanning=true;
        run.setText("Checking…");
        MailStore.IO.execute(()->{
            Readiness r=Readiness.inspect(main);
            SharedPreferences memory=TrialReport.store(main);
            String history=memory.getString("history",""),last=memory.getString("failure","");
            boolean interrupted=!history.isEmpty() && !memory.getBoolean("ended",false) && test==null;
            String lines=history;
            handler.post(()->{
                if(!dialog.isShowing())return;
                scanning=false;run.setText("Run readiness check");
                checked=TrialReport.now();previous=lines;failure=last;local=r;
                if(interrupted)failure=checked+" · Resume · Prior process ended without a terminal report. Cleanup unverified.";
                if(!r.failure.isEmpty())failure=checked+" · Local readiness · "+r.failure;
                else if(test==null && !checks.ordinary(true).isEmpty())failure=checked+" · Local readiness · "+checks.ordinary(true);
                refresh();
            });
        });
    }
    private void copy(boolean onlyFailure){
        if(!main.mail.lock.open || !main.mail.resumed || !checks.unlocked())return;
        try{
            ClipboardManager clipboard=main.getSystemService(ClipboardManager.class);
            String value=onlyFailure?lastFailure():TrialReport.now()+"\n"+detail();
            ClipData item=ClipData.newPlainText("Iris device diagnostics",value);
            PersistableBundle privacy=new PersistableBundle();
            privacy.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            item.getDescription().setExtras(privacy);
            clipboard.setPrimaryClip(item);
            main.toast("Diagnostics copied");
        }catch(RuntimeException unavailable){main.toast("Clipboard unavailable");}
    }
    private TextView text(String label,int size,int color){
        TextView row=main.text(label,size,color,false);row.setSingleLine(false);
        main.put(body,row,-2);main.gap(body,8);return row;
    }
    final Runnable tick=this::refresh;
    private void refresh(){
        if(!dialog.isShowing() || main.isFinishing())return;
        if(test!=UsbTrial.live){dialog.dismiss();return;}
        state.setText(test==null?VoicemailScreens.state(main):status(test));report.setText(detail());
        if(test!=null && test.session.stage==ENDED)dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Close");
        // Only setting up needs the screen. A ready session works with it off.
        if(test!=null && test.session.stage!=APPROVAL && test.session.stage!=CHECKING)
            dialog.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(approve!=null)approve.setVisibility(test.session.stage==APPROVAL?View.VISIBLE:View.GONE);
        handler.removeCallbacks(tick);handler.postDelayed(tick,1000);
    }
    private void open(){
        if(test!=null){
            text("USB "+test.ticket,19,main.V);
            text("After you start it, Send to voicemail answers a call with your greeting. A reply is recorded only when the greeting says so.",15,main.SUB);
        }
        state=text("",16,main.INK);
        if(test!=null){
            approve=main.button("Start voicemail",()->{
                if(main.mail.lock.open && main.mail.resumed)test.approve();
                refresh();
            });
            main.put(body,approve,52);
        }
        run=main.button("Run readiness check",this::scan);main.put(body,run,52);
        main.put(body,main.button("Copy Diagnostics",()->copy(false)),52);
        main.put(body,main.button("Copy last voicemail failure",()->copy(true)),52);
        report=text("",14,main.SUB);
        AlertDialog.Builder builder=main.sheet().setTitle("Voicemail").setView(main.scroll(body));
        if(test!=null){
            if(main.mail.failed)test.session.end("Private library unavailable");
            test.visible=true;
            builder.setNegativeButton("Stop voicemail",(dialog,which)->test.stop("Stopped by owner"));
            builder.setPositiveButton("Close",null);
        }else{
            if(KeepOn.wanted(main))builder.setNegativeButton("Stop voicemail",(dialog,which)->{
                KeepOn.stop(main);SessionLog.add(main,"Voicemail stopped · Stopped by owner");SessionNotice.down(main,"");main.render();
            });
            else builder.setNegativeButton("Close",null);
            if(!checks.dialer())builder.setPositiveButton("Phone settings",(dialog,which)->main.setup());
            else if(!checks.ordinary(true).isEmpty())
                builder.setPositiveButton("Allow phone and audio",(dialog,which)->main.requestPermissions(new String[]{
                    Manifest.permission.READ_PHONE_STATE,Manifest.permission.READ_PHONE_NUMBERS,Manifest.permission.RECORD_AUDIO},87));
        }
        dialog=builder.show();dialog.setOwnerActivity(main);current=new WeakReference<>(dialog);
        if(test!=null && test.session.stage!=READY)dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dialog.setOnDismissListener(d->{
            handler.removeCallbacksAndMessages(null);
            if(test!=null)test.visible=false;
        });
        refresh();scan();
    }
}
