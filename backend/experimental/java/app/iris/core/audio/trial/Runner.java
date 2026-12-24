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
        /** The owner took the call. What the caller said so far belongs to that conversation, not to the inbox. */
        default boolean discard(){return false;}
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
    /** Voicemail was cut off and only the part received until then was saved. */
    volatile boolean cut;
    private Catalog.Message message;
    byte[] note(int rate)throws java.io.IOException{return Vault.note(message,rate);}
    /** The message is complete, but the process that lent the permission died before it could be given back. */
    volatile boolean unreleased;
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
    /** How long Telecom may take to say who ended a call whose audio Android has already closed. */
    static final int ENDING_MS=700;
    /**
     * Android closes the call's audio a moment before Telecom says that the caller hung up. Nothing is read
     * while this waits. Only that confirmation counts, so any other loss is still refused.
     */
    boolean remoteEnding(Trial.Stop lost)throws Exception{
        switch(String.valueOf(lost.getMessage())){
            case "accessLost":case "callerFinished":case "rxInactive":case "rxRouteLost":
            case "rxWrongDevice":case "rxDeviceUnknown":case "rxReadError":break;
            default:return false;
        }
        long limit=output.now()+ENDING_MS;
        while(!cleanEnd()){
            if(stopped || !evidence.live() || output.now()>=limit)return false;
            output.sleep(10);
        }
        return true;
    }
    private void saveGuard()throws Exception{
        // Nothing can be borrowed again without the lender. The recorder is closed and every block was checked.
        if(!cleanEnd() && !unreleased){
            try{guard();return;}
            catch(Trial.Stop lost){if(!remoteEnding(lost))throw lost;}
        }
        common();
        Session.Access a=evidence.access();
        Trial.require(a!=null && (a.authorized || unreleased) && a.dialer && !a.otherCall && !a.lowStorage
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
            if(choice.replies){
                writer=vault.create(in.rate());
                message=new Catalog.Message();
                message.contact=choice.contact;message.label="Voicemail · Incomplete";message.audio=writer.id;
            }
            try(PcmFile.Source source=vault.source(choice.audio);Clip clip=new Clip(source,choice.replies);
                AutoCloseable tx=evidence.permission(false)){
                guard();trial.play(clip);
            }
            if(!choice.replies)return null;
            guard();evidence.phase("opening");
            long retained;
            AutoCloseable rx=evidence.permission(true);
            try{
                guard();in.prepare();timing("Recorder ready");
                retained=capture.receive(writer);
            }catch(Throwable lost){
                try{rx.close();}catch(Exception alsoLost){lost.addSuppressed(alsoLost);}
                throw lost;
            }
            // A failed release ends the session, and Iris ends its process to give the permission back.
            // That is no reason to throw away what the caller said.
            unreleased=retained>0;
            try{rx.close();unreleased=false;}
            catch(Exception gone){if(retained<=0)throw gone;}
            if(retained<=0)return null;
            saveGuard();evidence.phase("saving");
            PcmFile.Item saved=writer.finish(retained);
            Catalog.Message msg=message;
            if(!incomplete && !limited)msg.label="Voicemail";
            msg.duration=saved.millis;
            saveGuard();
            vault.publish(vault.load(),msg);
            return msg.id;
        }catch(Exception lost){
            if(writer==null)throw lost;
            if(!writer.kept() || evidence.discard()){writer.close();vault.discard(writer.id);throw lost;}
            // Every block in the file passed the guard before it was written.
            Catalog.Message part;
            try{writer.leave();part=vault.salvage(writer.id);}
            catch(Exception later){lost.addSuppressed(later);throw lost;}
            if(part==null)throw lost;
            cut=true;timing("Kept the part received before the interruption");
            return part.id;
        }finally{
            try{if(writer!=null)writer.close();}finally{
                synchronized(gate){gate.finish();}
            }
        }
    }
}
