package app.iris;

/** Temporary access for one incoming call inside a checked session. Never reused or serialized. */
final class CallPermit {
    enum Stage { ARMED, BOUND, RUNNING, DONE }
    interface Platform {
        boolean granted(boolean input);
        boolean available(boolean input);
        void open(boolean input);
        void close();
        /** Asks the process that lends permissions for something harmless. Throws when it has gone. */
        void ping();
    }
    final int endpoint;
    final boolean replies;
    private java.util.function.Consumer<String> observer=ignored->{};
    synchronized void observe(java.util.function.Consumer<String> output){observer=output;}
    private void event(String message){observer.accept(message);}
    volatile Stage stage=Stage.ARMED;
    volatile String result="",cleanup="No temporary access used";
    volatile long until;
    volatile boolean verifiedTX,verifiedRX,cleanupFailed,completed;
    /** Android refused or withdrew test access. The whole session ends, not only this call. */
    volatile boolean accessLost;
    private long rechecked=-1;
    private Object owner;
    private final Platform platform;
    private int held;
    private boolean temporary,transmitted,receiving;

    CallPermit(long now,int endpoint,boolean replies,Platform platform){
        this.endpoint=endpoint;
        this.replies=replies;
        this.platform=platform;
        until=now+60000;
    }
    private boolean expired(long now){
        if(stage!=Stage.DONE && now>=until){
            end(stage==Stage.RUNNING?"Call audio deadline expired":"Bound ringing call expired");
        }
        return stage==Stage.DONE;
    }
    synchronized void poll(long now){expired(now);}
    /** Borrows each needed permission once and gives it back before anything else happens. */
    synchronized void probe()throws Exception{
        verifiedTX=verifiedRX=false;
        try(AutoCloseable ignored=acquire(false)){}
        verifiedTX=true;event("Greeting probe passed and closed");
        if(replies){
            try(AutoCloseable ignored=acquire(true)){}
            verifiedRX=true;event("Reply probe passed and closed");
        }
    }
    // Nothing checked earlier can by itself authorize pickup. Check again on the worker.
    synchronized boolean recheck(Object call,long now)throws Exception{
        if(stage!=Stage.BOUND || rechecked>=0 || !valid(call,now))return false;
        probe();rechecked=now;
        return stage==Stage.BOUND && verifiedTX && (!replies || verifiedRX);
    }
    synchronized boolean bind(Object call,long now){
        if(stage!=Stage.ARMED || call==null || expired(now)){
            end("Call arrived outside the prepared window");return false;
        }
        owner=call;until=now+60000;stage=Stage.BOUND;event("Incoming call bound");return true;
    }
    synchronized boolean valid(Object call,long now){
        if(expired(now)||owner!=call || call==null || (stage!=Stage.BOUND && stage!=Stage.RUNNING))return false;
        if(held!=0 && !platform.granted(held==2)){accessLost=true;end("Android revoked test access");return false;}
        if(held==0 && stage==Stage.BOUND){
            if(!platform.available(false)){accessLost=true;end("Live greeting authorization provider unavailable");return false;}
            if(replies && !platform.available(true)){accessLost=true;end("Live reply authorization provider unavailable");return false;}
        }
        return platform!=null && !cleanupFailed;
    }
    synchronized boolean begin(Object call,int route,boolean record,long now){
        if(stage!=Stage.BOUND || !valid(call,now) || route!=endpoint || record!=replies ||
            rechecked<0 || now<rechecked || now-rechecked>2000)return false;
        until=now+30000;stage=Stage.RUNNING;event("Permission recheck passed. Answer requested");return true;
    }
    synchronized boolean progress(Object call,long now){
        if(held!=2 || !receiving || !valid(call,now))return false;
        until=now+30000;return true;
    }
    synchronized void greeting(Object call,long now,long duration){
        if(stage==Stage.RUNNING && !transmitted && owner==call && !expired(now))until=now+duration+30000;
    }
    synchronized void limit(Object call,long deadline){
        if(stage==Stage.RUNNING && owner==call)until=Math.min(until,deadline);
    }
    synchronized AutoCloseable scope(Object call,boolean input,long now){
        if(stage!=Stage.RUNNING || !valid(call,now) || held!=0 || (input?(!replies||!transmitted||receiving):transmitted))
            throw new IllegalStateException();
        AutoCloseable result=acquire(input);
        if(input)receiving=true;else transmitted=true;
        event(input?"Live caller authorization verified":"Live greeting authorization verified");
        return result;
    }
    private AutoCloseable acquire(boolean input){
        if(held!=0 || cleanupFailed)throw new IllegalStateException();
        boolean original=platform.granted(input);
        held=input?2:1;temporary=!original;
        try{
            if(temporary)platform.open(input);
            if(!platform.granted(input))throw new IllegalStateException();
            cleanup=temporary?(input?"Caller access active":"Greeting access active"):"Using existing authorization";
            return this::release;
        }catch(RuntimeException denied){
            accessLost=true;
            end(input?"CAPTURE_AUDIO_OUTPUT denied by Android":"MODIFY_PHONE_STATE denied by Android");
            throw new IllegalStateException();
        }
    }
    // Eligibility is distinct from the effective grant required by acquire() during I/O.
    synchronized boolean capable(boolean input){
        if(platform==null || (input && !replies) || (stage!=Stage.BOUND && stage!=Stage.RUNNING))return false;
        return held==(input?2:1)?platform.granted(input):platform.available(input);
    }
    synchronized boolean held(boolean input){return held==(input?2:1);}
    synchronized void release(){
        if(held==0)return;
        boolean input=held==2;
        try{
            if(temporary){
                platform.close();
                if(platform.granted(input))throw new IllegalStateException();
                cleanup="Temporary access released and checked";
            }
        }catch(RuntimeException failure){
            cleanupFailed=true;cleanup="Release could not be verified";
            result=cleanup;owner=null;stage=Stage.DONE;event(result);
            throw new IllegalStateException();
        }finally{held=0;temporary=false;}
    }
    synchronized void complete(String message){
        if(stage!=Stage.RUNNING)return;
        completed=transmitted && (!replies || receiving) && held==0 && !cleanupFailed;
        end(completed?message:"Test interrupted before completion");
    }
    synchronized void end(String message){
        if(stage==Stage.DONE)return;
        result=message;owner=null;stage=Stage.DONE;
        try{release();}catch(RuntimeException ignored){/* cleanupFailed remains terminal */}
        event(result);
    }
}
