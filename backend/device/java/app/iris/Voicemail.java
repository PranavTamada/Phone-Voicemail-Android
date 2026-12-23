package app.iris;

import android.Manifest;
import android.os.*;
import android.telecom.*;
import app.iris.data.Vault;
import app.iris.domain.*;
import static app.iris.domain.Session.Event.*;

/** Main-thread owner of the incoming call that was sent to voicemail. One call at a time, many per session. */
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
    /** The reply being played, recorded or saved. It can outlast its call by a few seconds. */
    private static volatile ActiveMail working;
    /** Nothing would be lost if this process ended now. */
    static boolean finished(){return working==null;}
    /** The ringing call that automatic voicemail is waiting on, and whether the open request is automatic. */
    private Call armed;
    private boolean automatic;
    private PowerManager.WakeLock waiting;
    private String unavailable="";
    private final Runnable fire=this::answerUnanswered;
    /** Automatic answering needs no screen. Messages go to whichever call screen is open. */
    private final CallScreen quiet=new CallScreen(){
        public void toast(String message){if(Calls.screen!=null)Calls.screen.toast(message);}
        public void finish(){}
        public boolean isFinishing(){return false;}
        public void refresh(){}
        public void audioChanged(){}
        public void renameCaller(String key,String name){}
        public boolean ready(){return true;}
        public void keepOn(boolean on){}
        public void explain(String title,String message){toast(message);}
        public CancellationSignal unlock(Runnable done,Runnable failed){failed.run();return new CancellationSignal();}
    };
    private final Runnable watchOffer=new Runnable(){
        @Override public void run(){
            if(pending==null)return;
            try{
                if(!pending.current(calls)){
                    clearRequest("Call changed");return;
                }
                main.postDelayed(this,300);
            }catch(RuntimeException denied){clearRequest("Could not verify phone access");}
        }
    };
    private final Runnable timeout=()->clearRequest("Voicemail request expired");
    Voicemail(Calls service){super(service);}

    /** A session is being set up. Ordinary checks that use audio wait for it. */
    static boolean testing(){
        UsbTrial running=UsbTrial.live;
        return running!=null && running.session.stage!=SessionPermit.Stage.READY;
    }
    static boolean device(){return true;}
    static boolean ready(){
        UsbTrial running=UsbTrial.live;
        return running!=null && running.ready();
    }
    static void inspect(android.content.Context context,Capabilities c){
        DeviceChecks now=new DeviceChecks(context);
        UsbTrial running=now.test;
        TrialReport.describe(context,c,running);
        SessionLog.exits(context);
        c.sessionLog=SessionLog.read(context);
        c.permissions+=" · phone numbers "+now.granted(android.Manifest.permission.READ_PHONE_NUMBERS);
        boolean live=ready();
        boolean tx=now.granted(DeviceChecks.TX),rx=now.granted(DeviceChecks.RX);
        c.authorization="Current protected access · greeting "+(tx?"yes":"no")+" / reply "+(rx?"yes":"no")+
            "\nVoicemail session · "+(running==null?"inactive":live?"ready":running.session.stage.name());
        c.provider=now.kind();
        c.session=live;
        c.ordinary=now.ordinary(c.wantsReply).isEmpty();
        c.problem=now.ordinary(c.wantsReply);
        if(c.problem.isEmpty())c.problem=now.ports(c.wantsReply);
        CallPermit permit=running==null?null:running.permit();
        if(tx)c.tx=Capabilities.State.ACTIVE_CALL_REQUIRED;
        else if(live && permit!=null && permit.capable(false))c.tx=Capabilities.State.DEVELOPER_TEST;
        if(rx)c.rx=Capabilities.State.ACTIVE_CALL_REQUIRED;
        else if(live && permit!=null && permit.capable(true))c.rx=Capabilities.State.DEVELOPER_TEST;
        if(!now.granted(Manifest.permission.RECORD_AUDIO))c.rx=Capabilities.State.ORDINARY_PERMISSION;
    }
    private void note(TrialReport.Step step){
        UsbTrial running=UsbTrial.live;
        if(running!=null)running.step(step);
    }
    private void reason(String reason){
        UsbTrial running=UsbTrial.live;
        if(running!=null)running.event(reason);
        else TrialReport.noSession(calls,reason);
    }
    /** Ends the permit of a call that will not reach voicemail. The session stays. */
    private void closeCall(String why){
        UsbTrial running=UsbTrial.live;
        CallPermit permit=running==null?null:running.permit();
        if(active==null && permit!=null && permit.stage!=CallPermit.Stage.DONE){
            permit.end(why);
            running.step(TrialReport.Step.CANCELLED);
        }
    }
    private boolean setting(String key){return calls.getSharedPreferences("iris",0).getBoolean(key,false);}
    private int delay(){return AutoAnswer.delay(calls.getSharedPreferences("iris",0).getInt("autoAnswerDelay",0));}
    /** Starts the owner's wait for one ringing call. Every check is made again when it ends. */
    private void arm(Call c){
        disarm();
        if(!setting("autoAnswer"))return;
        armed=c;
        long wait=delay()*1000L;
        // Ringing does not promise a running processor, and the wait must end on time.
        waiting=calls.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"iris:auto-answer");
        waiting.setReferenceCounted(false);
        waiting.acquire(wait+5000);
        main.postDelayed(fire,wait);
    }
    private void disarm(){
        main.removeCallbacks(fire);armed=null;
        if(waiting!=null && waiting.isHeld())waiting.release();
        waiting=null;
    }
    private void answerUnanswered(){
        Call c=armed;
        disarm();
        try{
            if(c==null || c!=fresh || pending!=null || active!=null || !ready() || !setting("autoAnswer") ||
                calls.active.size()!=1 || Calls.current!=c || c.getState()!=Call.STATE_RINGING)return;
            if(setting("privateLock")){reason("Automatic voicemail does not run while app lock is on");return;}
            begin(quiet,c,true);
        }catch(RuntimeException denied){clearRequest("Could not verify phone access");}
    }
    @Override void added(Call c){
        if(c==fresh && calls.active.size()==1)return;
        disarm();
        fresh=null;preview=null;resolving=false;unavailable="";
        // A second call saves what was verified, ends the first and is left to ring.
        if(active!=null){active.anotherCall();return;}
        if(pending!=null)clearRequest("Another call arrived");
        else closeCall("Another call arrived");
        if(calls.active.size()!=1 || c.getState()!=Call.STATE_RINGING || Calls.group(c))return;
        fresh=c;
        if(ready()){
            note(TrialReport.Step.RINGING);
            arm(c);
            main.post(()->preview(c));
        }else if(calls.getSharedPreferences("iris",0).getBoolean("voicemailSessionUsed",false)){
            SessionNotice.down(calls);
        }
    }
    private void preview(Call c){
        if(!ready() || c!=fresh || pending!=null || resolving || preview!=null || Calls.current!=c ||
            !CallPlan.eligible(c) || calls.getSharedPreferences("iris",0).getBoolean("privateLock",false))return;
        CallPlan plan=new CallPlan(calls,c);
        resolving=true;
        MailStore.IO.execute(()->{
            Session.Choice choice=null;
            String why="";
            try{choice=plan.resolve(calls,MailStore.storage(calls),new DeviceChecks(calls,c),false);}
            catch(CallPlan.Unavailable refused){why=refused.getMessage();}
            catch(Exception ignored){/* A tap rechecks the actual caller, permissions and audio. */}
            Session.Choice result=choice;
            String refusal=why;
            main.post(()->{
                if(c!=fresh)return;
                resolving=false;
                if(pending==null && plan.sameCaller(calls)){
                    preview=result;unavailable=refusal;render();
                }
            });
        });
    }
    @Override void normal(Call c){
        // Answering the second call must not disturb the first one while it is being saved.
        if(active!=null && active.plan.call!=c)return;
        fresh=null;disarm();
        if(pending!=null)clearRequest("");
        closeCall("Ordinary answer or decline selected");
    }
    /** Answer or Decline on a call that voicemail has already claimed. The owner wins. */
    @Override boolean ownerChose(Call call,boolean answering){
        return owns(call) && active.ownerChose(answering);
    }
    @Override void removed(Call c){
        if(c==armed)disarm();
        if(c==fresh)fresh=null;
        if(owns(c)){active.disconnected();return;}
        if(pending!=null && pending.call==c)clearRequest("");
        if(pending==null)closeCall("Call ended before pickup");
    }
    @Override void changed(){
        if(fresh!=null && (fresh.getState()!=Call.STATE_RINGING || calls.active.size()!=1 || Calls.group(fresh))){
            fresh=null;disarm();
            if(pending==null)closeCall("Ringing call changed");
        }
        if(active!=null){active.check();return;}
        if(pending!=null && (pending.call!=fresh || !pending.current(calls)))clearRequest("Call changed");
    }
    @Override void shutdown(){
        fresh=null;disarm();clearRequest("");
        if(active!=null){if(!active.remote)active.abort("Phone service closed");}
        else closeCall("Phone service closed");
    }
    @Override void cancel(){if(active!=null)active.abort("Voicemail stopped");}
    @Override boolean owns(Call call){return active!=null && active.plan.call==call;}
    @Override Progress progress(){return active;}
    @Override String label(Call call){
        if(owns(call))return "Connecting · Cancel";
        if(busy)return "Checking call · Cancel";
        // No button without a live session that could honor it.
        return call==fresh && ready() && CallPlan.eligible(call)?"Send to voicemail":"";
    }
    @Override String note(){
        if(fresh==null || busy || !ready())return "";
        if(preview==null)return unavailable.isEmpty()?"Send plays your greeting.":unavailable;
        String manual=preview.replies?"Send plays your greeting and records a reply with consent.":"Greeting only · no reply recording";
        if(armed!=fresh)return manual;
        return manual+"\n"+(preview.replies && !setting("privateLock")?
            "Iris answers after "+delay()+" seconds.":
            "Iris will not answer by itself. "+(preview.replies?"App lock is on.":"The greeting does not explain recording."));
    }
    private void clearRequest(String why){
        main.removeCallbacks(timeout);main.removeCallbacks(watchOffer);
        if(unlock!=null){unlock.cancel();unlock=null;}
        pending=null;busy=false;automatic=false;render();
        if(!why.isEmpty()){
            reason(why);
            closeCall(why);
            if(Calls.screen!=null && Calls.current!=null)Calls.screen.toast(why);
        }
    }
    @Override void request(CallScreen phone,Call target,boolean explicitTap){
        if(owns(target)){cancel();return;}
        if(active!=null || target!=fresh){
            phone.toast("Only a new, single incoming SIM call is eligible");return;
        }
        if(busy){disarm();clearRequest("Cancelled during checks");return;}
        // The owner's own tap replaces the wait. A swipe only does so when it means voicemail.
        if(explicitTap || setting("declineToMail"))disarm();
        begin(phone,target,false,explicitTap);
    }
    private void begin(CallScreen phone,Call target,boolean auto){begin(phone,target,auto,false);}
    /** One path for the button and for automatic voicemail, with the same checks and permission probe. */
    private void begin(CallScreen phone,Call target,boolean auto,boolean explicitTap){
        if(!CallPlan.eligible(target)){
            reason("Caller identity, SIM or call type is not eligible");
            phone.toast("Caller identity, SIM or call type is not eligible");return;
        }
        try{
            DeviceChecks checks=new DeviceChecks(calls,target);
            String missing=Providers.choose(false,true,false,checks).reason;
            if(!missing.isEmpty()){
                reason(missing);
                phone.toast(missing);return;
            }
            if(!auto && !explicitTap && !setting("declineToMail"))return;
            if(pending!=null)return;
            if(DeviceChecks.endpoint(calls.outputs)==0){
                reason("A confirmed earpiece or headset is required");
                phone.toast("A confirmed earpiece or headset is required");return;
            }
            CallPlan plan=new CallPlan(calls,target);
            note(TrialReport.Step.VALIDATING);
            pending=plan;busy=true;automatic=auto;expires=SystemClock.elapsedRealtime()+20000;
            main.postDelayed(timeout,20000);main.postDelayed(watchOffer,300);render();
            if(!auto && setting("privateLock"))authenticate(phone,plan);
            else prepare(phone,plan);
        }catch(RuntimeException denied){clearRequest("Could not verify phone access");}
    }
    private void authenticate(CallScreen phone,CallPlan plan){
        unlock=phone.unlock(()->{
            if(pending!=plan)return;
            unlock=null;
            main.postDelayed(()->{if(pending==plan)prepare(phone,plan);},350);
        },()->{if(pending==plan)clearRequest("Voicemail locked");});
    }
    // The tap already happened. The screen may now switch off without changing anything.
    private void prepare(CallScreen phone,CallPlan plan){
        if(!plan.current(calls)){clearRequest("Call changed");return;}
        busy=true;render();
        boolean auto=automatic;
        MailStore.IO.execute(()->{
            try{
                DeviceChecks checks=new DeviceChecks(calls,plan.call);
                Vault vault=MailStore.storage(calls);
                Session.Choice choice=plan.resolve(calls,vault,checks,true);
                if(auto && !choice.replies)throw new CallPlan.Unavailable(NO_DISCLOSURE);
                if(!authorize(checks,plan,choice))throw new CallPlan.Unavailable("Session access changed. Call keeps ringing.");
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
    private static final String NO_DISCLOSURE="Automatic voicemail needs a greeting that explains recording";
    /** A fresh permit for this call, with both permissions borrowed once and given back. */
    boolean authorize(DeviceChecks checks,CallPlan plan,Session.Choice choice){
        UsbTrial running=checks.test;
        if(running==null || running!=UsbTrial.live)return false;
        long now=SystemClock.elapsedRealtime();
        CallPermit permit=running.session.call(now,plan.endpoint,choice.replies);
        if(permit==null)return false;
        if(running.report!=null)permit.observe(running.report::event);
        try{
            return permit.bind(plan.call,now) && permit.recheck(plan.call,SystemClock.elapsedRealtime());
        }catch(Exception denied){
            /* The specific reason stays on the status sheet. */
            return false;
        }finally{
            // A refused probe ends the session now, before anything can offer this call again.
            running.session.poll(SystemClock.elapsedRealtime());
        }
    }
    void validated(CallScreen phone,CallPlan plan,Session.Choice choice,Vault vault,DeviceChecks checks){
        if(plan!=pending || !busy || plan==null)return;
        Call call=plan.call;
        if(fresh!=call || !plan.current(calls) || SystemClock.elapsedRealtime()>=expires){clearRequest("Call changed");return;}
        if(preview!=null && (!choice.greetingId.equals(preview.greetingId) ||
            !choice.audio.equals(preview.audio) || choice.replies!=preview.replies)){
            clearRequest("Greeting changed before pickup");return;
        }
        if(automatic && !choice.replies){clearRequest(NO_DISCLOSURE);return;}
        if(automatic && (!setting("autoAnswer") || setting("privateLock"))){clearRequest("Automatic voicemail was turned off");return;}
        Session.Access a=checks.access(choice.replies,call.getState()==Call.STATE_RINGING,false);
        if(!Pickup.canClaim(a,choice.replies,plan.current(calls),plan.account.equals(call.getDetails().getAccountHandle()),
            plan.route.equals(calls.outputs.active.id),true)){clearRequest("Call or audio access changed");return;}
        ActiveMail flow=new ActiveMail(this,plan,choice,vault,checks,phone);
        flow.step(EVALUATE,a);flow.step(READY,a);flow.step(SEND,a);flow.step(CONNECT,a);
        if(flow.session.state()!=Session.State.ANSWERING){clearRequest("Unable to connect voicemail");return;}
        CallPermit permit=checks.test==UsbTrial.live?checks.test.permit():null;
        if(permit==null || !permit.begin(call,plan.endpoint,choice.replies,SystemClock.elapsedRealtime())){
            clearRequest("Session unavailable");return;
        }
        note(TrialReport.Step.ANSWERING_FOR_VOICEMAIL);
        active=working=flow;fresh=null;clearRequest("");
        if(!calls.answerForMail(call)){
            permit.end("Call could not be answered");
            active=working=null;render();phone.toast("Call is no longer available");return;
        }
        flow.start();
    }
    void complete(ActiveMail flow){
        if(working==flow)working=null;
        if(active==flow){active=null;render();}
    }
}
