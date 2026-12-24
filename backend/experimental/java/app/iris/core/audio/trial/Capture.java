package app.iris.core.audio.trial;

import app.iris.core.audio.Reply;
import app.iris.data.PcmFile;
import java.util.Arrays;

/** Developer adapter for 5.2 downlink reads. Never accepts an unverified block. */
final class Capture {
    interface Port {
        long now();
        void sleep(int millis)throws Exception;
        default int rate(){return Reply.RATE;}
        default void prepare()throws Exception{}
        void open()throws Exception;
        // Zero while initializing. Otherwise a positive, verified telephony source ID.
        int route()throws Exception;
        int read(short[] buffer,int limit)throws Exception;
        void close();
    }
    private final Runner run;
    private final Port input;
    private final Reply data;
    private final int wait;
    private final short[] frame;
    private final int silence;
    Capture(Runner owner,Port port,int waitSeconds,int silence){
        run=owner;input=port;wait=waitSeconds;this.silence=silence;
        data=new Reply(port.rate(),wait,silence);
        frame=new short[port.rate()/20];
    }

    long receive(PcmFile.Writer writer)throws Exception{
        boolean released=false;
        try{
            run.guard();
            long start=input.now();
            input.open();
            int original;
            while(true){
                run.guard();
                original=input.route();
                Trial.require(input.now()-start<850,"rxUnverified");
                if(original>0)break;
                input.sleep(20);
            }
            run.recording();
            long last=start;
            Reply.Stop cause=Reply.Stop.RUNNING;
            try{
                while(cause==Reply.Stop.RUNNING){
                    if(run.cleanEnd()){cause=Reply.Stop.REMOTE;break;}
                    run.guard();
                    Trial.require(input.route()==original,"rxRouteLost");
                    long now=input.now();
                    Trial.require(now>=last && now-last<900,"rxStalled");
                    if(run.saveRequested){cause=Reply.Stop.SAVE;break;}
                    if(run.secondCall()){run.incomplete=true;cause=Reply.Stop.SAVE;break;}
                    if(silence>0 && !data.speech() && now-start>=wait*1000L){cause=Reply.Stop.EMPTY;break;}
                    int limit=frame.length;
                    int count=input.read(frame,limit);
                    Trial.require(count>=0 && count<=limit,"rxReadError");
                    // If a verified remote disconnect raced the read, discard the entire in-flight block.
                    if(run.cleanEnd()){cause=Reply.Stop.REMOTE;break;}
                    run.guard();
                    Trial.require(input.route()==original,"rxRouteLost");
                    // The block that raced a second call is dropped with it.
                    if(run.secondCall()){run.incomplete=true;cause=Reply.Stop.SAVE;break;}
                    long after=input.now();
                    Trial.require(after>=now && after-last<900,"rxStalled");
                    if(count==0){input.sleep(12);continue;}
                    if(data.samples()==0)run.timing("First authorized frame");
                    boolean speech=data.speech();
                    try{writer.append(frame,count);}
                    catch(PcmFile.LowSpace | PcmFile.Congested pressure){
                        run.limited=true;
                        run.timing(pressure instanceof PcmFile.LowSpace?"Storage reserve reached":"Encryption queue full");
                        cause=Reply.Stop.STORAGE;break;
                    }
                    data.feed(frame,count);last=after;cause=data.reason();
                    run.progress(after,data.samples(),input.rate());
                    if(!speech && data.speech()){
                        run.timing("First speech detected");
                        // From the first words on, a kill must not lose what was already received.
                        writer.keep(run.note(writer.rate));
                    }
                    run.frames=data.samples();run.heard=data.speech();run.quietMs=data.quietMillis();
                }
            }catch(Trial.Stop lost){
                // Stop listening first. The wait only decides whether the verified part is kept.
                released=true;input.close();
                if(!data.speech() || !run.remoteEnding(lost))throw lost;
                cause=Reply.Stop.REMOTE;
            }
            run.trial.put("rxEnd",cause.name());
            run.trial.put("rxFrames",data.samples());
            run.trial.put("rxPeak",data.peak());
            run.trial.put("rxRms",data.rms());
            run.trial.put("rxNonzero",data.nonzero());
            if(!released){released=true;input.close();}
            run.timing("Recording completed");
            return data.finish(cause);
        }finally{
            Arrays.fill(frame,(short)0);
            data.finish(Reply.Stop.CANCEL);
            if(!released)input.close();
        }
    }
}
