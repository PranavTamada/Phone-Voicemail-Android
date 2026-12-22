package app.iris;

/** One foreground approval, one deadline, one incoming identity. Never serialized. */
final class TrialPermit {
    enum Stage { APPROVAL, UNPLUG, CHECKING, ARMED, BOUND, RUNNING, DONE }
    interface Platform {
        boolean granted(boolean input);
        boolean available(boolean input);
        void open(boolean input);
        void close();
    }
    final int endpoint;
    final boolean replies,diagnostic;
    volatile boolean diagnosticPassed;
    private java.util.function.Consumer<String> observer=ignored->{};
    synchronized void observe(java.util.function.Consumer<String> output){observer=output;}
    private void event(String message){observer.accept(message);}
    volatile Stage stage=Stage.APPROVAL;
    volatile String result="",cleanup="No temporary access used";
    volatile long until;
    volatile boolean verifiedTX,verifiedRX,cleanupFailed,completed;
    private long off=-1,rechecked=-1;
    private Object owner;
    private Platform platform;
    private int held;
    private boolean temporary,transmitted,receiving;

    TrialPermit(long now,int endpoint,boolean replies){
        this(now,endpoint,replies,false);
    }
    TrialPermit(long now,int endpoint,boolean replies,boolean diagnostic){
        this.diagnostic=diagnostic;this.endpoint=endpoint;this.replies=replies;until=now+120000;
    }
    synchronized boolean approve(long now){
        if(stage!=Stage.APPROVAL || expired(now))return false;
        until=now+90000;stage=Stage.UNPLUG;event("Owner authorized setup");return true;
    }
    synchronized boolean unplug(long now,boolean unpowered){
        if(stage!=Stage.UNPLUG || expired(now))return false;
        if(!unpowered){off=-1;return false;}
        if(off<0)off=now;
        if(now-off<3000)return false;
        stage=Stage.CHECKING;event("Power disconnected for three seconds");return true;
    }
    private boolean expired(long now){
        if(stage!=Stage.DONE && now>=until){
            switch(stage){
                case APPROVAL:end("Owner approval timed out");break;
                case UNPLUG:case CHECKING:end("Unplug or setup check timed out");break;
                case ARMED:end("Waiting for incoming call expired");break;
                case BOUND:end("Bound ringing call expired");break;
                default:end("Call audio deadline expired");
            }
        }
        return stage==Stage.DONE;
    }
    synchronized void poll(long now,boolean unpowered){
        if(expired(now))return;
        if(stage.ordinal()>=Stage.CHECKING.ordinal() && !unpowered)end("Power reconnected");
    }
    synchronized void verify(Platform driver,long now)throws Exception{
        if(stage!=Stage.CHECKING || expired(now))throw new IllegalStateException();
        platform=driver;
        probe();
        if(diagnostic){
            diagnosticPassed=true;end("No-call checks passed. No call was armed.");return;
        }
        if(stage==Stage.CHECKING){until=now+180000;stage=Stage.ARMED;event("Waiting for one incoming call");}
    }
    private void probe()throws Exception{
        verifiedTX=verifiedRX=false;
        try(AutoCloseable ignored=acquire(false)){}
        verifiedTX=true;event("Greeting probe passed and closed");
        if(replies){
            try(AutoCloseable ignored=acquire(true)){}
            verifiedRX=true;event("Reply probe passed and closed");
        }
    }
    // A previous unplug check cannot by itself authorize pickup. Revalidate on the worker.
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
        if(held!=0 && !platform.granted(held==2)){end("Android revoked test access");return false;}
        if(held==0 && stage==Stage.BOUND){
            if(!platform.available(false)){end("Live greeting authorization provider unavailable");return false;}
            if(replies && !platform.available(true)){end("Live reply authorization provider unavailable");return false;}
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
