package app.iris.core.audio.trial;

import app.iris.domain.Session;
import app.iris.domain.Catalog;
import app.iris.data.Vault;
import app.iris.data.PcmFile;
import app.iris.core.audio.Wave;
import java.util.Arrays;

/**
 * One manually approved attempt for an already authorized test owner. No Telecom controls.
 * The existing owner supplies live evidence and serializes this operation with vault writes.
 */
final class Runner {
    interface Evidence {
        // Re-evaluate eligibility, including ownership, expiry, focus, power and revocation.
        Session.Access access();
        default void phase(String phase){}
        default void timing(String event){}
        default boolean progress(long now){return true;}
        AutoCloseable permission(boolean input)throws Exception;
        /** The owner still holds this call for voicemail. */
        boolean live();
        /** Another call is waiting. Keep what was verified, then end this one. */
        default boolean secondCall(Object owner){return false;}
        boolean consent();
        // Positive confirmation from the original Telecom owner. Never infer this from read errors.
        boolean cleanRemoteEnd(Object owner);
    }
    final Gate gate;
    private final long revision;
    private final Evidence evidence;
    private final Session.Choice choice;
    private long expires;
    private final Object owner;
    private volatile boolean stopped;
    volatile boolean saveRequested,heard,limited,incomplete;
    volatile long frames,quietMs,recordedMillis;
    private long lastProgress;
    void progress(long now,long samples,int rate)throws Trial.Stop{
        recordedMillis=samples*1000/rate;
        if(lastProgress==0 || now-lastProgress>=1000){
            Trial.require(now<expires && evidence.progress(now),"expired");
            expires=now+30000;lastProgress=now;
        }
    }
    private Trial.Port output;
    volatile Trial trial;
    private boolean used;

    Runner(Gate gate,Object owner,long revision,Evidence evidence,Session.Choice choice,long expires){
        this.gate=gate;this.owner=owner;this.revision=revision;
        this.evidence=evidence;this.choice=choice;this.expires=expires;
    }
    void stop(){stopped=true;}
    boolean stopped(){return stopped;}
    void timing(String event){evidence.timing(event);}
    void recording(){evidence.phase("recording");}
    boolean cleanEnd(){return evidence.cleanRemoteEnd(owner);}
    boolean secondCall(){return evidence.secondCall(owner);}
    private void common()throws Trial.Stop{
        Trial.require(!stopped && !Thread.currentThread().isInterrupted(),"stopped");
        Trial.require(output.now()<expires,"expired");
        Trial.require(evidence.live(),"sessionChanged");
        Trial.require(!choice.replies || evidence.consent(),"consentMissing");
    }
    void guard()throws Trial.Stop{
        common();
        Session.Access a=evidence.access();
        Trial.require(!cleanEnd(),"callerFinished");
        Trial.require(a!=null && a.available(choice.replies) && a.muted && !a.ringing,"accessLost");
        synchronized(gate){
            Trial.require(gate.checking && gate.owner==owner && gate.revision==revision &&
                gate.barrier==null && gate.muted && gate.active && gate.available && gate.stable,"sessionChanged");
        }
        Trial.require(!cleanEnd(),"callerFinished");
    }
    private void saveGuard()throws Trial.Stop{
        if(!cleanEnd()){guard();return;}
        common();
        Session.Access a=evidence.access();
        Trial.require(a!=null && a.authorized && a.dialer && !a.otherCall && !a.lowStorage
            && !a.emergency && !a.conference && !a.blocked && !a.voip,"unsafeEnd");
        synchronized(gate){
            Trial.require(gate.checking && gate.owner==owner && gate.revision==revision && gate.barrier==null,"unsafeEnd");
        }
    }
    /** Must execute on a worker in the isolated developer environment. */
    String execute(Trial.Port out,Capture.Port in,Vault vault)throws Exception{
        synchronized(this){Trial.require(!used,"alreadyUsed");used=true;output=out;trial=new Trial(out);trial.progress=phase->{
            if(phase.equals("beep"))timing("Greeting completed");
            evidence.phase(phase);
        };trial.drained=()->timing(choice.replies?"Beep completed":"Greeting completed");}
        synchronized(gate){Trial.require(gate.begin(owner,revision),"ineligible");}
        PcmFile.Writer writer=null;
        try{
            guard();
            Catalog library=vault.load();
            Catalog.Greeting greeting=library.greetings.get(choice.greetingId);
            Trial.require(greeting!=null && greeting.enabled && choice.audio.equals(greeting.audio)
                && (!choice.replies || greeting.accepts()),"greetingChanged");
            Trial.require(!choice.replies || (in!=null && vault.roomForReply()),"rxNotReady");
            Trial.require(library.voicemailEnabled && (!choice.replies || library.recordReplies),"disabled");
            Capture capture=choice.replies?new Capture(this,in,library.waitSeconds,library.silenceSeconds):null;
            if(choice.replies)writer=vault.create(in.rate());
            try(PcmFile.Source source=vault.source(choice.audio);Clip clip=new Clip(source,choice.replies);
                AutoCloseable tx=evidence.permission(false)){
                guard();trial.play(clip);
            }
            if(!choice.replies)return null;
            guard();evidence.phase("opening");
            long retained;
            try(AutoCloseable rx=evidence.permission(true)){
                guard();in.prepare();timing("Recorder ready");
                retained=capture.receive(writer);
            }
            if(retained<=0)return null;
            saveGuard();evidence.phase("saving");
            PcmFile.Item saved=writer.finish(retained);
            Catalog.Message msg=new Catalog.Message();
            msg.contact=choice.contact;msg.label=incomplete||limited?"Voicemail · Incomplete":"Voicemail";
            msg.duration=saved.millis;msg.audio=saved.id;
            try{saveGuard();}catch(Exception failure){vault.discard(msg.audio);throw failure;}
            vault.publish(library,msg);
            return msg.id;
        }finally{
            try{if(writer!=null)writer.close();}finally{
                synchronized(gate){gate.finish();}
            }
        }
    }
}
