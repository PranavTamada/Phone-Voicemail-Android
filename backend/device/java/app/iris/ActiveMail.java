package app.iris;

import android.os.*;
import android.app.*;
import android.content.Intent;
import android.telecom.*;
import app.iris.core.audio.trial.AndroidTrial;
import app.iris.data.Vault;
import app.iris.domain.Session;
import static app.iris.domain.Session.Event.*;
import static app.iris.domain.Session.State.*;

/** One confirmed call. Telecom callbacks stay on main. PCM, capture and vault work stay on the worker. */
final class ActiveMail implements AndroidTrial.Host, MailControl.Progress {
    final Voicemail control;
    final Calls service;
    final CallPlan plan;
    final DeviceChecks checks;
    final Session session=new Session();
    private final String token;
    private final Vault vault;
    private final CallScreen phone;
    private final CallPermit permit;
    private PowerManager.WakeLock awake;
    private volatile boolean second;
    private volatile boolean cancelled,visible=true,muted,takingOver;
    private boolean priorMute;
    volatile boolean remote;
    private boolean started,muteRequested,working,finishing;
    private long deadline,stableSince;
    private String path="",title="Connecting voicemail…";
    private volatile AndroidTrial trial;
    private volatile Session.Access verified;
    private final Runnable poll=this::check;

    ActiveMail(Voicemail owner,CallPlan plan,Session.Choice choice,Vault vault,DeviceChecks checks,CallScreen phone){
        control=owner;service=owner.calls;this.plan=plan;this.vault=vault;this.checks=checks;this.phone=phone;
        token=session.ring(plan.session,choice);
        permit=checks.test.permit();
    }
    void step(Session.Event event,Session.Access a){
        if(!session.send(token,plan.session,event,a) || session.state()==FAILED)
            throw new IllegalStateException("stale call");
    }
    void start(){
        started=true;
        deadline=SystemClock.elapsedRealtime()+6500;
        // The screen may switch off. The processor must not sleep while the call is handled.
        awake=service.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"iris:voicemail");
        awake.setReferenceCounted(false);
        awake.acquire();
        check();
    }
    void check(){
        if(!started || cancelled || remote || finishing || takingOver)return;
        control.main.removeCallbacks(poll);
        int state=plan.call.getState();
        if(state==Call.STATE_DISCONNECTED || state==Call.STATE_DISCONNECTING){disconnected();return;}
        try{
            if(audioEnding()){schedule();return;}
            // The session is over, but the recorder is closed and only the save is left.
            if(trial!=null && trial.unreleased()){schedule();return;}
            if(!(second?plan.stillConnected(service):plan.current(service))){abort("Call identity, account or endpoint changed");return;}
            if(checks.test!=UsbTrial.live){abort("Android session connection was lost");return;}
            String missing=checks.missing(session.choice().replies);
            if(!missing.isEmpty()){abort(missing);return;}
            long now=SystemClock.elapsedRealtime();
            if(!working && now>=deadline){abort("Could not verify the muted call route");return;}
            if(state==Call.STATE_RINGING && !muteRequested){schedule();return;}
            if(state!=Call.STATE_ACTIVE){abort("Call is no longer active");return;}
            if(!muteRequested){
                priorMute=service.outputs.muted;
                muteRequested=true;
                checks.test.step(TrialReport.Step.SECURING_AUDIO_ROUTE);
                step(ACTIVE,checks.access(session.choice().replies,false,service.outputs.muted));
                title="Verifying mute and call audio…";
                service.setMuted(true);control.render();schedule();return;
            }
            boolean off=service.outputs.muted && checks.audio.isMicrophoneMute();
            String current=checks.path(plan.endpoint);
            if(muted && !off){abort("Microphone mute was lost");return;}
            if(!path.isEmpty() && !path.equals(current)){abort("Active communication device changed");return;}
            if(!off || current.isEmpty()){schedule();return;}
            muted=true;
            if(path.isEmpty()){path=current;stableSince=now;}
            if(!working && now-stableSince>=500){
                verified=access();
                if(!verified.available(session.choice().replies) || !verified.muted){abort("Audio is unavailable");return;}
                permit.greeting(plan.call,now,session.choice().durationMs);
                trial=AndroidTrial.ready(service,this,plan.call,plan.route,path,plan.sim,plan.endpoint,
                    session.choice(),now+sessionDuration());
                working=true;
                MailStore.IO.execute(this::perform);
            }
            schedule();
        }catch(Exception failure){abort("Voicemail access was interrupted");}
    }
    /**
     * The call's audio is gone but Telecom has not yet said who hung up. The worker has stopped reading by itself.
     * Aborting now would throw away a finished message, so this waits a moment for the answer.
     */
    private boolean audioEnding(){
        Session.State now=session.state();
        if(now!=RECORDING_REPLY && now!=SAVING_REPLY ||
            checks.audio.getMode()==android.media.AudioManager.MODE_IN_CALL){endingSince=0;return false;}
        long time=SystemClock.elapsedRealtime();
        if(endingSince==0)endingSince=time;
        return time-endingSince<ENDING_MS;
    }
    private static final long ENDING_MS=800;
    private long endingSince;
    private long sessionDuration(){
        // Bound permission checks even if a platform operation stalls. Trial enforces the clip's own budget.
        return session.choice().durationMs+30000;
    }
    @Override public boolean progress(long now){
        return !cancelled && !takingOver && checks.test==UsbTrial.live && permit.progress(plan.call,now);
    }
    private void schedule(){
        if(!cancelled && !remote && !finishing)control.main.postDelayed(poll,100);
    }
    @Override public AutoCloseable permission(boolean input)throws Exception{
        if(cancelled || checks.test==null || checks.test!=UsbTrial.live)throw new IllegalStateException();
        return permit.scope(plan.call,input,SystemClock.elapsedRealtime());
    }
    @Override public boolean live(){return visible && !cancelled && checks.test==UsbTrial.live;}
    @Override public boolean secondCall(Object call){return call==plan.call && second && !cancelled;}
    @Override public boolean consent(){return !cancelled && session.choice().replies;}
    @Override public boolean cleanRemoteEnd(Object call){return call==plan.call && remote && !cancelled;}
    @Override public Session.Access access(){
        if(cancelled || (!remote && ((!second && Calls.current!=plan.call) || plan.call.getState()!=Call.STATE_ACTIVE ||
            !plan.account.equals(plan.call.getDetails().getAccountHandle()) || !plan.number.equals(Calls.number(plan.call)) ||
            !CallPlan.eligible(plan.call))))return null;
        return checks.access(session.choice().replies,false,muted);
    }
    @Override public void timing(String event){checks.test.report.mark(event);}
    @Override public void phase(String phase){
        if(cancelled || takingOver)throw new IllegalStateException("cancelled");
        String text;
        switch(phase){
            case "greeting":step(VERIFIED,verified);checks.test.step(TrialReport.Step.PLAYING_GREETING);text="Playing greeting";break;
            case "beep":step(GREETED,verified);checks.test.step(TrialReport.Step.PLAYING_BEEP);text="Playing tone";break;
            case "opening":text="Checking caller audio…";break;
            case "recording":step(BEEPED,verified);checks.test.step(TrialReport.Step.RECORDING_REPLY);text="Recording reply";break;
            case "saving":step(remote?REMOTE:SAVE,verified);checks.test.step(TrialReport.Step.FINALIZING);text="Saving reply…";break;
            default:return;
        }
        control.main.post(()->{
            if(!cancelled && !takingOver && !finishing && !remote){title=text;control.render();}
        });
    }
    private void perform(){
        try{
            String id=trial.execute(vault);
            if(id!=null){step(STORED,verified);notifySaved();}
            else if(!session.choice().replies)step(GREETED,verified);
            else if(session.state()==RECORDING_REPLY)step(EMPTY,verified);
            String outcome=id!=null?(trial.incomplete()?"Incomplete voicemail saved":trial.limited()?"Partial voicemail saved · check storage":"Voicemail saved"):trial.limited()?"Storage too slow or full":session.choice().replies?"No verified speech to save":"Greeting finished";
            control.main.post(()->workerFinished(outcome,true));
        }catch(Exception failure){
            String issue=AndroidTrial.problem(failure);
            control.main.post(()->workerFinished(issue,false));
        }
    }
    private void notifySaved(){
        try{
            NotificationManager nm=service.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel("local-voicemail","Voicemail",NotificationManager.IMPORTANCE_DEFAULT);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);nm.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(service,128,Screens.main(service)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if(!nm.areNotificationsEnabled() || nm.getNotificationChannel(channel.getId()).getImportance()==NotificationManager.IMPORTANCE_NONE)
                throw new IllegalStateException();
            nm.notify(128,new Notification.Builder(service,channel.getId()).setSmallIcon(R.drawable.signal)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle("New voicemail")
                .setContentText("Open Iris to listen privately").setAutoCancel(true).setContentIntent(open).build());
        }catch(RuntimeException denied){checks.test.event("Notification unavailable. Reply remains saved");}
    }
    @Override public void takeOver(){
        if(finishing || cancelled || takingOver || remote || trial==null ||
            !plan.current(service) || plan.call.getState()!=Call.STATE_ACTIVE)return;
        if(!session.send(token,plan.session,TAKE_OVER,verified) || session.state()!=TAKING_OVER)return;
        takingOver=true;visible=false;trial.stop();
        control.main.removeCallbacks(poll);
        checks.test.step(TrialReport.Step.TAKEOVER);
        title="Stopping voicemail audio…";control.render();
        control.main.postDelayed(()->{
            if(takingOver && !finishing)abort("Takeover timed out waiting for audio release");
        },3000);
    }
    private void workerFinished(String outcome,boolean complete){
        if(finishing)return;
        if(!takingOver){finish(outcome,complete);return;}
        // The worker has exited both audio scopes and their finally blocks. Only now may the
        // ordinary conversation resume. An in-flight reply is discarded on takeover.
        CallPermit p=permit;
        try{
            if(!trial.audioReleased() || p.cleanupFailed || p.held(false) || p.held(true) ||
                !p.valid(plan.call,UsbTrial.now()) || !plan.stillConnected(service) ||
                plan.call.getState()!=Call.STATE_ACTIVE || !path.equals(checks.path(plan.endpoint)) ||
                !service.outputs.muted || !checks.audio.isMicrophoneMute()){
                abort("Takeover could not verify audio release or route");return;
            }
            p.end("Takeover complete");
            session.send(token,plan.session,EMPTY,verified);
            service.setMuted(priorMute);
            finishing=true;
            awake.release();
            control.complete(this);
        }catch(RuntimeException denied){abort("Takeover could not restore call audio");}
    }
    private boolean running(){
        return trial!=null && !remote && !cancelled && !finishing && !takingOver;
    }
    @Override public String title(){return title;}
    @Override public boolean canTakeOver(){
        Session.State now=session.state();
        return running() && (now==PLAYING_GREETING || now==PLAYING_BEEP || now==RECORDING_REPLY);
    }
    @Override public boolean canSave(){return running() && session.state()==RECORDING_REPLY;}
    @Override public long elapsed(){
        if(trial==null || finishing || cancelled || takingOver)return -1;
        if(session.state()==RECORDING_REPLY)return trial.recordedMillis();
        return Math.min(session.choice().durationMs,trial.greetingMillis());
    }
    @Override public long total(){return session.state()==RECORDING_REPLY?0:session.choice().durationMs;}
    @Override public void saveNow(){if(canSave())trial.saveNow();}
    /**
     * Answer or Decline, however late. Declining ends voicemail and the call. Answering hands the call over,
     * unmuted only once voicemail has let go of the audio.
     */
    boolean ownerChose(boolean answering){
        if(finishing || remote || cancelled)return true;
        if(!answering){abort("Ordinary answer or decline selected");return true;}
        if(takingOver)return true;
        if(trial!=null){takeOver();return true;}
        cancelled=true;visible=false;finishing=true;
        control.main.removeCallbacks(poll);
        session.send(token,plan.session,END,new Session.Access());
        try{if(muteRequested)service.setMuted(priorMute);}
        catch(RuntimeException failure){phone.toast("Unmute the call manually");}
        if(awake!=null && awake.isHeld())awake.release();
        permit.end("Ordinary answer or decline selected");
        checks.test.step(TrialReport.Step.CANCELLED);
        control.complete(this);
        return true;
    }
    /** A second call is ringing. Keep the verified part of a reply, then end this call. */
    void anotherCall(){
        if(cancelled || finishing || remote || takingOver || second)return;
        Session.State now=session.state();
        if(trial==null || now!=RECORDING_REPLY && now!=SAVING_REPLY){abort("Another call arrived");return;}
        second=true;
        control.main.postDelayed(()->{if(!finishing)abort("Another call arrived");},3000);
    }
    void disconnected(){
        if(finishing){control.complete(this);return;}
        if(cancelled || remote)return;
        checks.test.step(TrialReport.Step.DISCONNECTED);
        DisconnectCause cause=plan.call.getDetails().getDisconnectCause();
        if(working && (session.state()==RECORDING_REPLY || session.state()==SAVING_REPLY) &&
            cause!=null && cause.getCode()==DisconnectCause.REMOTE && service.active.size()==1 &&
            plan.account.equals(plan.call.getDetails().getAccountHandle()) && plan.number.equals(Calls.number(plan.call))){
            remote=true;control.main.removeCallbacks(poll);
        }else abort("Call ended");
    }
    void abort(String reason){
        if(cancelled || finishing)return;
        cancelled=true;visible=false;
        if(trial!=null)trial.stop();
        session.send(token,plan.session,UNSAFE,new Session.Access());
        finish(reason,false);
    }
    private void finish(String outcome,boolean complete){
        if(finishing)return;
        finishing=true;control.main.removeCallbacks(poll);
        if(awake!=null && awake.isHeld())awake.release();
        if(service.active.contains(plan.call) && Calls.top(plan.call) && !remote){
            title="Ending call…";
            try{plan.call.disconnect();}catch(RuntimeException failure){phone.toast("End the call manually");}
        }
        if(complete){
            checks.test.step(TrialReport.Step.COMPLETED);
            permit.complete(outcome);
        }else{
            permit.end(outcome);
            checks.test.step("Voicemail stopped".equals(outcome)?TrialReport.Step.CANCELLED:TrialReport.Step.FAILED);
        }
        control.complete(this);
        if(!cancelled || Calls.current==plan.call)
            phone.toast(outcome);
    }
}
