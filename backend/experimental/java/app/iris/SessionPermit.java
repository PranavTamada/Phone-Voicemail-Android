package app.iris;

/**
 * One PC-started session: an owner approval, one access check, then any number of calls.
 * It holds no permission itself. Every call gets a fresh CallPermit. Never serialized.
 * After a restart the watcher's token can stand in for the approval. The access check always runs again.
 */
final class SessionPermit {
    enum Stage { APPROVAL, CHECKING, READY, ENDED }
    static final long APPROVAL_MS=180000;
    static final String LENDER_GONE="The program that keeps voicemail on was closed";
    volatile Stage stage=Stage.APPROVAL;
    volatile String result="",cleanup="No temporary access used";
    volatile boolean cleanupFailed;
    /** Calls that received a permit, for diagnostics. */
    volatile int calls;
    private final long deadline;
    private CallPermit.Platform platform;
    private volatile CallPermit call;
    private java.util.function.Consumer<String> observer=ignored->{};
    SessionPermit(long now){deadline=now+APPROVAL_MS;}
    synchronized void observe(java.util.function.Consumer<String> output){observer=output;}
    private void event(String message){observer.accept(message);}

    synchronized boolean approve(long now){
        poll(now);
        if(stage!=Stage.APPROVAL)return false;
        stage=Stage.CHECKING;
        event("Owner authorized setup");
        return true;
    }
    /** Only for a restart whose token the owner's earlier approval still covers. */
    synchronized boolean resume(boolean accepted){
        if(stage!=Stage.APPROVAL || !accepted)return false;
        stage=Stage.CHECKING;
        event("Voicemail session resumed");
        return true;
    }
    /** Between calls only. A call in progress has its own checks and may be holding a permission. */
    synchronized void ping(){
        if(stage!=Stage.READY || call!=null && call.stage!=CallPermit.Stage.DONE)return;
        try{platform.ping();}
        catch(RuntimeException gone){end(LENDER_GONE);}
    }
    /** Proves both permissions can be borrowed and given back before calling the session ready. */
    synchronized boolean check(CallPermit.Platform driver,long now){
        if(stage!=Stage.CHECKING)return false;
        platform=driver;
        CallPermit probe=new CallPermit(now,1,true,driver);
        probe.observe(observer);
        try{probe.probe();}
        catch(Exception denied){
            keep(probe);
            end(probe.result.isEmpty()?"Android test access could not be verified":probe.result);
            return false;
        }
        keep(probe);
        stage=Stage.READY;
        event("Voicemail session ready");
        return true;
    }
    /** A fresh permit for one ringing call, or null while the session cannot take it. */
    synchronized CallPermit call(long now,int endpoint,boolean replies){
        poll(now);
        if(stage!=Stage.READY || call!=null && call.stage!=CallPermit.Stage.DONE)return null;
        call=new CallPermit(now,endpoint,replies,platform);
        call.observe(observer);
        calls++;
        return call;
    }
    /** The latest call's permit, finished or not. Null before the first call. */
    CallPermit current(){return call;}
    synchronized void poll(long now){
        if(stage==Stage.APPROVAL && now>=deadline)end("Owner approval timed out");
        if(call!=null){
            call.poll(now);
            keep(call);
        }
        // A permission that may still be held ends the whole session.
        if(cleanupFailed)end("Release could not be verified");
        // Access that stopped working will not work for the next caller either. Never stay ready on it.
        if(call!=null && call.accessLost)end(call.result);
    }
    synchronized void end(String message){
        if(stage==Stage.ENDED)return;
        stage=Stage.ENDED;
        result=message;
        if(call!=null){
            call.end(message);
            keep(call);
        }
        event(message);
    }
    private void keep(CallPermit permit){
        cleanup=permit.cleanup;
        cleanupFailed|=permit.cleanupFailed;
    }
}
