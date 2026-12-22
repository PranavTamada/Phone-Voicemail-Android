package app.iris.core.audio.trial;

import java.util.*;

/** No Android dependency. The engine talks to a single fixed output via the adapter. */
final class Trial {
    static final int HZ=48000, LEAD=120000, TAIL=19200;
    // 170.7 ms of mono PCM16 at 48 kHz. Bound the amount queued on any route.
    static final int BUFFER_FRAMES=8192, MAX_FRAMES=12288;
    static final int NORMAL=0, IN_CALL=2, HANDSET=1, TELEPHONY=18;
    static final class Stop extends Exception {
        private static final long serialVersionUID=1;
        Stop(String why){ super(why); }
    }
    static void require(boolean ok,String reason) throws Stop { if(!ok) throw new Stop(reason); }
    static void check(boolean foreground, boolean unpowered, int mode, boolean muted,
                      int route, boolean cancelled) throws Stop {
        require(!cancelled,"stopped");
        require(foreground,"leftScreen");
        require(unpowered,"powerChanged");
        require(mode==IN_CALL,"callChanged");
        require(muted,"micOpened");
        require(route==HANDSET,"earpieceChanged");
    }
    interface Port {
        long now();
        void sleep(int ms) throws Exception;
        void guard() throws Exception;
        int target() throws Exception;
        int minimum();
        void open(int bytes) throws Exception;
        int frames();
        int resize(int limit);
        boolean prefer();
        int write(short[] b,int off,int len);
        void play();
        boolean playing();
        int routeType();
        int routeId();
        int head();
        int underruns();
        void close(boolean abort);
    }
    final Map<String,Object> log=Collections.synchronizedMap(new LinkedHashMap<String,Object>());
    volatile String phase="setup";
    volatile int head=0,pre=0,queued=0,matched=0,checks=0,maxGap=0;
    private final Port io;
    private int durationFrames;
    private Tuning buffer;
    // Keep the hot loop allocation-free. Report absolute counts as well as the
    // number of separate polls which detected new underruns.
    private final long[] incidentTimes=new long[4];
    private int base=-1,under=-1,incidents=0,emptyPolls=0,minAhead=Integer.MAX_VALUE;
    private int maxFill=0,zeroWrites=0,maxWriteMs=0,maxGuardMs=0;
    private long firstIncident=-1,lastIncident=-1,start=-1;
    static int speechMs(int played,int initial,int length){
        int voice=Math.max(0,Math.min(length,played-initial-LEAD));
        return (int)(voice*1000L/HZ);
    }
    void health(int count,long now) throws Stop {
        require(count>=under,"underrunCounterReset");
        if(count==under)return;
        under=count;
        // A single scheduling delay can increase the counter by multiple units.
        // No rewind or retry. Continue at the first sample not yet accepted.
        if(firstIncident<0)firstIncident=now-start;
        lastIncident=now-start;
        incidentTimes[incidents%4]=now;
        incidents++;
        require(incidents<4 || now-incidentTimes[incidents%4]>1000,"unstableBuffer");
    }
    private void summarize(){
        put("preFrames",pre); put("played",head); put("queued",queued);
        put("matchedChecks",matched); put("streamChecks",checks); put("maxPollMs",maxGap);
        if(buffer!=null)buffer.summary(this);
        if(start<0)return;
        put("streamMs",io.now()-start);
        put("voicePlayedMs",speechMs(head,pre,durationFrames));put("voiceQueuedMs",speechMs(queued,0,durationFrames));
        put("underEnd",under);put("underDelta",under-base);put("underPolls",incidents);
        if(incidents>0){put("firstUnderMs",firstIncident);put("lastUnderMs",lastIncident);}
        if(minAhead!=Integer.MAX_VALUE)put("minAheadFrames",minAhead);
        put("emptyPolls",emptyPolls);put("maxRefillFrames",maxFill);put("zeroWrites",zeroWrites);
        put("maxWriteMs",maxWriteMs);put("maxGuardMs",maxGuardMs);
    }
    Runnable drained=()->{};
    java.util.function.Consumer<String> progress=stage->{};
    private boolean used;
    Trial(Port p){io=p;}
    void put(String k,Object v){log.put(k,v);}
    void step(String name){phase=name; put("phase",name);}
    void route(int target) throws Exception{
        require(io.playing(),"playStopped");
        int type=io.routeType(), id=io.routeId();
        if(type!=TELEPHONY || id!=target || matched==0) {
            put("routeType",type); put("routeId",id);
        }
        require(type==TELEPHONY && id==target,"routeChanged");
    }
    void play(Clip clip) throws Exception {
        require(!used,"alreadyUsed"); used=true;
        require(clip!=null && clip.voice>0 && clip.voice<=Clip.LIMIT_FRAMES,"clipLength");
        final int total=clip.total;
        final long budget=clip.streamBudget();
        final Clip.Cursor data=clip.cursor();
        data.prepare();
        durationFrames=clip.voice;
        put("streamBudgetMs",budget);put("durationMs",clip.voiceMs());put("beepFrames",clip.beepFrames);
        io.guard();
        int id=io.target(); put("targetId",id);
        require(id>0,"noUniqueTX");
        int min=io.minimum(); put("minBytes",min);
        require(min>0 && min<=MAX_FRAMES*2,"badBuffer");
        int size=MAX_FRAMES*2;
        put("requestedFrames",size/2);
        put("hz",HZ); put("voiceFrames",clip.voice); put("trialFrames",total);
        // Only one playback track. Validate the live route with zero padding before releasing speech.
        boolean done=false;
        try {
            step("txBuild"); io.guard(); io.open(size); io.guard();
            step("preference");
            long t=io.now();
            boolean accepted=io.prefer();
            put("preferenceMs",io.now()-t); put("accepted",accepted); require(accepted,"preferenceFailed");
            buffer=new Tuning(io,min);
            int f=buffer.size; put("txFrames",f);
            require(f>0 && f<=MAX_FRAMES,"badBuffer");
            short[] zero=new short[f];
            put("bufferMs",f*1000L/HZ);
            io.guard(); step("txWrite"); t=io.now();
            int w=io.write(zero,0,f); put("txMs",io.now()-t); put("txWrite",w);
            require(w==f,"shortPrefill"); pre=w;
            io.guard();
            require(io.head()==0,"badOrigin"); put("underStart",io.underruns());
            step("verifyRoute"); io.play();
            int first=0;
            for(int i=0;i<25;i++){
                io.sleep(20); io.guard(); route(id); matched++;
                int position=io.head();
                require(position>=head && position<=pre,"invalidHead");
                head=position; if(i==0)first=head;
                int n=io.write(zero,0,f);
                require(n>=0 && n<=f,"routePrefill"); pre+=n;
            }
            put("headDelta",head-first);
            require(head-first>=12000,"noProgress");
            base=io.underruns(); put("underPre",base);
            io.guard();
            require(base>=0,"underrunCounterUnavailable");under=base;
            start=io.now();long prev=start,moved=start;
            step("stream");buffer.quietSince=start;
            boolean voiceStarted=false,beepStarted=false;
            while(true) {
                io.sleep(10);
                data.prepare();
                long checkStart=io.now();
                int current=io.head();
                int sampled=io.underruns();
                // One full, fresh call and route check on every refill and drain.
                // A second set of binder queries used to follow each route check.
                io.guard();route(id); checks++;
                long now=io.now();
                maxGuardMs=Math.max(maxGuardMs,(int)(now-checkStart));
                int gap=(int)(now-prev);maxGap=Math.max(maxGap,gap); prev=now;
                require(now-start<budget,"timeout");
                require(maxGap<=250,"stalled");
                require(current>=head,"counterReset");
                require(current<=pre+queued,"invalidHead");
                if(current>head)moved=now;
                require(now-moved<800,"noProgress");
                head=current;
                if(!voiceStarted && head>=pre+LEAD){voiceStarted=true;progress.accept("greeting");}
                if(clip.beepFrames>0 && !beepStarted && head>=pre+LEAD+clip.voice){
                    beepStarted=true;progress.accept("beep");
                }
                int ahead=Math.max(0,pre+queued-head);
                if(queued<total){
                    minAhead=Math.min(minAhead,ahead);
                    if(ahead==0)emptyPolls++;
                }
                boolean starved=sampled>under;
                health(sampled,now);
                if(queued==total && head>=pre+clip.drain){drained.run();break;}
                if(queued==total)continue;
                // Offer up to one buffer in a single NON_BLOCKING call. Android
                // returns only the frames it accepted. The cursor never skips a
                // short or zero write, and no accepted sample is ever submitted twice.
                int previous=buffer.size;
                buffer.adjust(now,gap,ahead,starved);
                if(previous!=buffer.size){
                    io.guard();route(id);
                    require(io.now()-now<=250,"stalled");
                }
                int length=Math.min(total-queued,buffer.size);
                require(length<=data.limit-data.offset,"shortWindow");
                io.guard();route(id);
                int n=io.write(data.block,data.offset,length);
                maxWriteMs=Math.max(maxWriteMs,(int)(io.now()-now));
                if(n<0 || n>length) {put("writeError",n);throw new Stop("writeFailed");}
                maxFill=Math.max(maxFill,n);
                if(n==0)zeroWrites++;
                data.advance(n);queued=data.accepted;
            }
            io.guard();route(id);done=true;
        } finally {
            try{summarize();}finally{
                Arrays.fill(data.block,(short)0);
                io.close(!done); put("released",true);
            }
        }
        step("greetingPlayed");
    }
}
