package app.iris;

import android.Manifest;
import android.app.AlertDialog;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.telecom.*;
import android.widget.*;
import app.iris.data.Vault;
import app.iris.domain.*;
import static app.iris.domain.Session.Event.*;

/** Main-thread owner of one fresh, manually requested incoming call. */
final class Voicemail extends MailControl {
    final Handler main=new Handler(Looper.getMainLooper());
    private Call fresh;
    private CallPlan pending;
    private Session.Choice preview;
    private boolean resolving;
    private CancellationSignal unlock;
    private boolean busy;
    private long expires;
    private ActiveMail active;
    private final Runnable watchOffer=new Runnable(){
        @Override public void run(){
            if(pending==null)return;
            try{
                if(!pending.current(calls) || !new DeviceChecks(calls).unlocked()){
                    clearRequest("Ringing screen, route or identity changed");return;
                }
                main.postDelayed(this,300);
            }catch(RuntimeException denied){clearRequest("Could not verify phone access");}
        }
    };
    private final Runnable timeout=()->clearRequest("Voicemail request expired");
    Voicemail(Calls service){super(service);}

    static boolean testing(){return UsbTrial.live!=null;}
    static boolean device(){return true;}
    static void inspect(android.content.Context context,Capabilities c){
        DeviceChecks now=new DeviceChecks(context);
        UsbTrial test=now.test;
        TrialReport.describe(context,c,test);
        c.permissions+=" · phone numbers "+now.granted(android.Manifest.permission.READ_PHONE_NUMBERS);
        TrialPermit p=test==null?null:test.permit;
        boolean live=p!=null && p.stage!=TrialPermit.Stage.DONE && UsbTrial.now()<p.until && !p.cleanupFailed;
        boolean tx=now.granted(DeviceChecks.TX),rx=now.granted(DeviceChecks.RX);
        c.authorization="Current protected access · greeting "+(tx?"yes":"no")+" / reply "+(rx?"yes":"no")+
            "\nDeveloper session · "+(live?p.stage.name():p!=null && UsbTrial.now()>=p.until?"expired":"inactive");
        c.provider=now.kind();
        c.session=live && !p.diagnostic && (p.stage==TrialPermit.Stage.ARMED || p.stage==TrialPermit.Stage.BOUND ||
            p.stage==TrialPermit.Stage.RUNNING);
        c.ordinary=now.ordinary(c.wantsReply).isEmpty();
        c.problem=now.ordinary(c.wantsReply);
        if(c.problem.isEmpty())c.problem=now.ports(c.wantsReply);
        if(c.problem.isEmpty() && c.session && p.replies!=c.wantsReply)c.problem="Session recording mode differs from default greeting";
        if(tx)c.tx=Capabilities.State.ACTIVE_CALL_REQUIRED;
        else if(live && p.capable(false))c.tx=Capabilities.State.DEVELOPER_TEST;
        if(rx)c.rx=Capabilities.State.ACTIVE_CALL_REQUIRED;
        else if(live && p.capable(true))c.rx=Capabilities.State.DEVELOPER_TEST;
        if(!now.granted(Manifest.permission.RECORD_AUDIO))c.rx=Capabilities.State.ORDINARY_PERMISSION;
    }
    static void settings(Main m){TestPanel.show(m);}
    static void paused(Main m){TestPanel.pause(m);}
    static void opened(Main m){
        if(UsbTrial.live!=null)TestPanel.show(m);
    }
    private UsbTrial session;
    private void closeTrial(String reason){
        if(session!=null && session.permit.stage!=TrialPermit.Stage.DONE){
            session.permit.end(reason);
            session.step(TrialReport.Step.CANCELLED);
        }
    }
    @Override void added(Call c){
        if(c==fresh && calls.active.size()==1)return;
        fresh=null;preview=null;resolving=false;
        session=UsbTrial.live;
        if(session!=null){
            // Reserve exactly the first ring. Telecom may populate the account and presentation
            // after onCallAdded. No audio or answer until the complete identity is verified.
            if(calls.active.size()!=1)closeTrial("Another call arrived");
            else if(c.getState()!=Call.STATE_RINGING || Calls.group(c))closeTrial("First call was not a single ring");
            else if(session.permit.bind(c,SystemClock.elapsedRealtime())){
                session.step(TrialReport.Step.RINGING);
                main.post(()->preview(c));
            }
        }
        if(active!=null){active.abort("Another call arrived");return;}
        if(calls.active.size()==1 && c.getState()==Call.STATE_RINGING)fresh=c;
        if(pending!=null)clearRequest("");
    }
    private void preview(Call c){
        if(session==null || c!=fresh || pending!=null || resolving || preview!=null || Calls.current!=c ||
            !session.permit.valid(c,UsbTrial.now()) || !CallPlan.eligible(c) ||
            calls.getSharedPreferences("iris",0).getBoolean("privateLock",false))return;
        CallPlan plan=new CallPlan(calls,c);
        resolving=true;
        LocalMail.IO.execute(()->{
            Session.Choice choice=null;
            try{choice=plan.resolve(calls,LocalMail.storage(calls),new DeviceChecks(calls,c),false);}
            catch(Exception ignored){/* A tap rechecks the actual caller, permissions and audio. */}
            Session.Choice result=choice;
            main.post(()->{
                if(c!=fresh)return;
                resolving=false;
                if(pending==null && result!=null && plan.sameCaller(calls)){
                    preview=result;render();
                }
            });
        });
    }
    @Override void normal(Call c){
        closeTrial("Ordinary answer or decline selected");
        fresh=null;
        if(pending!=null)clearRequest("");
    }
    @Override void removed(Call c){
        if(c==fresh)fresh=null;
        if(pending!=null && pending.call==c)clearRequest("");
        if(owns(c))active.disconnected();else if(active==null)closeTrial("Call ended before pickup");
    }
    @Override void changed(){
        if(fresh!=null && (fresh.getState()!=Call.STATE_RINGING || calls.active.size()!=1 || Calls.group(fresh))){
            fresh=null;
            if(active==null)closeTrial("Ringing call changed");
        }
        if(active!=null){active.check();return;}
        if(pending!=null && (pending.call!=fresh || !pending.current(calls)))clearRequest("Call changed");
    }
    @Override void interrupted(){
        if(active!=null && !active.remote)active.abort("Call screen closed");
        if(pending!=null && unlock==null){closeTrial("Call screen closed");clearRequest("");}
    }
    @Override void shutdown(){
        fresh=null;clearRequest("");
        if(active!=null && !active.remote)active.abort("Phone service closed");else if(active==null)closeTrial("Phone service closed");
    }
    @Override void cancel(){if(active!=null)active.abort("Voicemail stopped");}
    @Override boolean owns(Call call){return active!=null && active.plan.call==call;}
    @Override void controls(Phone phone,LinearLayout panel){active.controls(phone,panel);}
    @Override String label(Call call){
        if(owns(call))return "Connecting · Cancel";
        if(busy)return "Checking call · Cancel";
        return "Send to voicemail";
    }
    @Override void ringing(Phone phone,LinearLayout panel){
        if(session==null || session.permit.stage!=TrialPermit.Stage.BOUND || busy)return;
        TextView note=phone.center(session.permit.replies?"Send plays your greeting and records a reply with consent.":
            "Greeting only · no reply recording",14,phone.INK,false);
        if(preview!=null)note.append("\n"+preview.reason);
        note.setSingleLine(false);phone.put(panel,note,-2);
    }
    private void clearRequest(String reason){
        main.removeCallbacks(timeout);main.removeCallbacks(watchOffer);
        if(unlock!=null){unlock.cancel();unlock=null;}
        pending=null;busy=false;render();
        if(!reason.isEmpty() && active==null)closeTrial(reason);
        if(!reason.isEmpty() && Calls.screen!=null && Calls.current!=null)Calls.screen.toast(reason);
    }
    @Override void request(Phone phone,Call target,boolean explicitTap){
        if(owns(target)){cancel();return;}
        if(target==fresh && !CallPlan.eligible(target)){
            closeTrial("Caller identity, SIM or call type is not eligible");
            phone.toast("Caller identity, SIM or call type is not eligible");return;
        }
        if(active!=null || target!=fresh){
            phone.toast("Only a new, single incoming SIM call is eligible");return;
        }
        if(busy){closeTrial("Cancelled during checks");clearRequest("");return;}
        if(!phone.focused || Calls.screen!=phone){closeTrial("Call screen closed");return;}
        try{
            DeviceChecks checks=new DeviceChecks(calls,target);
            String missing=Providers.choose(false,true,false,checks).reason;
            if(!missing.isEmpty()){
                if(session==null)TrialReport.noSession(calls,missing);
                else if(session.permit.stage!=TrialPermit.Stage.DONE)closeTrial(missing);
                phone.toast(missing);return;
            }
            if(!checks.unlocked()){phone.toast("Unlock first. The call is still ringing.");return;}
            if(!explicitTap && !calls.getSharedPreferences("iris",0).getBoolean("declineToMail",false))return;
            if(pending!=null)return;
            if(DeviceChecks.endpoint(calls.outputs)==0){
                session.event("Waiting for a confirmed earpiece or headset");
                phone.toast("A confirmed earpiece or headset is required");return;
            }
            if(session==null || session!=checks.test || DeviceChecks.endpoint(calls.outputs)!=session.permit.endpoint){
                closeTrial("Call endpoint differs from the requested test route");
                phone.toast("Call route does not match the trial. Call keeps ringing.");return;
            }
            CallPlan plan=new CallPlan(calls,target);
            session.step(TrialReport.Step.VALIDATING);
            pending=plan;busy=true;expires=SystemClock.elapsedRealtime()+20000;
            main.postDelayed(timeout,20000);main.postDelayed(watchOffer,300);render();
            if(calls.getSharedPreferences("iris",0).getBoolean("privateLock",false))authenticate(phone,plan);
            else prepare(phone,plan);
        }catch(RuntimeException denied){clearRequest("Could not verify phone access");}
    }
    private void authenticate(Phone phone,CallPlan plan){
        unlock=new CancellationSignal();
        new BiometricPrompt.Builder(phone).setTitle("Unlock voicemail").setDeviceCredentialAllowed(true).build()
            .authenticate(unlock,phone.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){
                    if(pending!=plan)return;
                    unlock=null;
                    main.postDelayed(()->{if(pending==plan)prepare(phone,plan);},350);
                }
                public void onAuthenticationError(int code,CharSequence message){
                    if(pending==plan)clearRequest("Voicemail locked");
                }
            });
    }
    private void prepare(Phone phone,CallPlan plan){
        if(!phone.focused || phone!=Calls.screen || !plan.current(calls)){clearRequest("Ringing screen, route or identity changed");return;}
        busy=true;render();
        LocalMail.IO.execute(()->{
            try{
                DeviceChecks checks=new DeviceChecks(calls,plan.call);
                Vault vault=LocalMail.storage(calls);
                Session.Choice choice=plan.resolve(calls,vault,checks,true);
                boolean authorized=false;
                try{
                    authorized=checks.test!=null && checks.test==UsbTrial.live && checks.unplugged() &&
                        checks.test.permit.recheck(plan.call,SystemClock.elapsedRealtime());
                }catch(Exception denied){/* retain the specific reason on the diagnostics screen */}
                if(!authorized)throw new CallPlan.Unavailable("Test access changed. Call keeps ringing.");
                main.post(()->{
                    if(pending!=plan)return;
                    try{validated(phone,plan,choice,vault,checks);}
                    catch(RuntimeException error){
                        if(active!=null)active.abort("Call could not be connected");
                        else clearRequest("Phone access changed");
                    }
                });
            }catch(Exception failure){
                String why=failure instanceof CallPlan.Unavailable?failure.getMessage():"Check voicemail storage, calendar and phone access.";
                main.post(()->{if(pending==plan)clearRequest(why);});
            }
        });
    }
    void validated(Phone phone,CallPlan plan,Session.Choice choice,Vault vault,DeviceChecks checks){
        if(plan!=pending || !busy || plan==null)return;
        Call call=plan.call;
        if(fresh!=call || !plan.current(calls) || Calls.screen!=phone || !phone.focused ||
            SystemClock.elapsedRealtime()>=expires || !checks.unlocked()){clearRequest("Call changed");return;}
        if(preview!=null && (!choice.greetingId.equals(preview.greetingId) ||
            !choice.audio.equals(preview.audio) || choice.replies!=preview.replies)){
            clearRequest("Greeting changed before pickup");return;
        }
        Session.Access a=checks.access(choice.replies,call.getState()==Call.STATE_RINGING,false);
        if(!Pickup.canClaim(a,choice.replies,plan.current(calls),plan.account.equals(call.getDetails().getAccountHandle()),
            plan.route.equals(calls.outputs.active.id),true)){clearRequest("Call or audio access changed");return;}
        ActiveMail flow=new ActiveMail(this,plan,choice,vault,checks,phone);
        flow.step(EVALUATE,a);flow.step(READY,a);flow.step(SEND,a);flow.step(CONNECT,a);
        if(flow.session.state()!=Session.State.ANSWERING){clearRequest("Unable to connect voicemail");return;}
        if(session==null || session!=checks.test || session!=UsbTrial.live ||
            !session.permit.begin(call,plan.endpoint,choice.replies,SystemClock.elapsedRealtime())){
            closeTrial("Session expired or greeting mode changed");clearRequest("Session unavailable");return;
        }
        session.step(TrialReport.Step.ANSWERING_FOR_VOICEMAIL);
        active=flow;fresh=null;clearRequest("");
        if(!calls.answerForMail(call)){closeTrial("Call could not be answered");active=null;render();phone.toast("Call is no longer available");return;}
        flow.start();
    }
    void complete(ActiveMail flow){
        if(active==flow){active=null;render();}
    }
}
