package app.iris.core.audio.trial;

import app.iris.core.audio.Wave;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Execute the 5.2 writer against a virtual clock. No Android device or audio output. */
public final class Rehearsal {
    public final int durationMs,beepMs,verified,initial,capacity;
    public final float[] levels;
    private Rehearsal(Clip clip,Trial trial,float[] levels){
        this.levels=levels;
        durationMs=clip.voiceMs();
        beepMs=clip.beepFrames*1000/Trial.HZ;
        verified=trial.matched;
        initial=(int)trial.log.get("initialFrames");
        capacity=(int)trial.log.get("capacityFrames");
    }

    /** Consumes and clears the supplied private snapshot, including on failure. */
    public static Rehearsal run(byte[] wav,boolean replies,BooleanSupplier active)throws Exception {
        Gate gate=new Gate(new Object(),true);
        gate.update(true,true,"simulated","virtual","fixture",true);
        gate.stabilize(gate.revision);
        Trial.require(gate.begin(gate.owner,gate.revision),"blocked");
        try(Clip clip=new Clip(wav,replies)){
            Trial trial=new Trial(new SilentPort(active));
            trial.play(clip);
            return new Rehearsal(clip,trial,Wave.levels(wav,72));
        }finally{gate.finish();Arrays.fill(wav,(byte)0);}
    }

    static class SilentPort implements Trial.Port {
        final BooleanSupplier active;
        private long now;
        private int head,written,size;
        private boolean playing;
        SilentPort(BooleanSupplier check){active=check;}
        public long now(){return now;}
        public void sleep(int ms){
            now+=ms;
            if(playing)head=Math.min(written,head+ms*Trial.HZ/1000);
        }
        public void guard()throws Trial.Stop{Trial.require(active.getAsBoolean(),"cancelled");}
        public int target(){return 1;}
        public int minimum(){return 4096;}
        public void open(int bytes){size=bytes/2;}
        public int frames(){return size;}
        public int resize(int limit){return size=limit;}
        public boolean prefer(){return true;}
        public int write(short[] data,int offset,int length){
            int accepted=Math.min(length,size-(written-head));
            written+=accepted;
            return accepted;
        }
        public void play(){playing=true;}
        public boolean playing(){return playing;}
        public int routeType(){return Trial.TELEPHONY;}
        public int routeId(){return target();}
        public int head(){return head;}
        public int underruns(){return 0;}
        public void close(boolean abort){playing=false;}
    }
}
