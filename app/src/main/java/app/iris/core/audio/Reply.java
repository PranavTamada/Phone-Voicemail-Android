package app.iris.core.audio;

import java.util.Arrays;

/**
 * Decides when a reply contains speech and when the caller has stopped. No PCM ownership or Android
 * dependencies. Levels are RMS values of 20 ms frames. See docs/audio-engine.md for the reasoning.
 */
public final class Reply {
    public static final int RATE=16000, FRAME=RATE/50;
    public enum Stop { RUNNING, EMPTY, SILENCE, STORAGE, SAVE, REMOTE, TAKEOVER, CANCEL }

    /** Before any speech the line noise is unknown, so a fixed level decides. */
    private static final int START_LEVEL=170;
    /** Speech starts after 240 ms of sound within 1.2 seconds. A click is shorter. */
    private static final int START_FRAMES=12, START_WINDOW=60;
    /** After speech, anything below this is quiet even on a silent line. */
    private static final int QUIET_LEVEL=90;
    /** Three seconds usually include a gap between words, which reveals the line noise. */
    private static final int WINDOW=150;
    /** The noise floor is a low percentile. The minimum would follow single lost packets. */
    private static final int FLOOR_INDEX=WINDOW/5;
    /** Sound must be about 4 dB above the noise floor. */
    private static final double ABOVE_FLOOR=1.6;
    /** The floor stays about 8 dB below the voice, so a steady voice never becomes its own noise. */
    private static final double BELOW_VOICE=0.4;

    private final int[] levels=new int[WINDOW];
    private final int[] sorted=new int[WINDOW];
    private final int rate,frame;
    private final long waitSamples,quietLimit;
    private long samples,frames,quiet,energy,nonzero;
    private double totalEnergy,smooth,voice;
    private int peak;
    private boolean speech,finalized;
    private Stop stop=Stop.RUNNING;

    public Reply(int rate,int wait,int silence){
        if(rate<8000 || rate>48000 || rate%50!=0 || wait<=0 || silence<0)throw new IllegalArgumentException();
        this.rate=rate;frame=rate/50;waitSamples=(long)wait*rate;quietLimit=(long)silence*rate;
    }
    public Stop reason(){return stop;}
    public boolean speech(){return speech;}
    public long samples(){return samples;}
    public long quietMillis(){return speech?quiet*1000/rate:0;}
    public int peak(){return peak;}
    public long nonzero(){return nonzero;}
    public int rms(){return samples==0?0:(int)Math.sqrt(totalEnergy/samples);}
    public int feed(short[] block,int length){
        if(length<0 || length>block.length)throw new IllegalArgumentException();
        int i=0;
        while(i<length && !finalized && stop==Stop.RUNNING){
            int x=block[i++];
            peak=Math.max(peak,Math.abs(x));if(x!=0)nonzero++;
            energy+=(long)x*x;totalEnergy+=(long)x*x;
            if(++samples%frame==0){
                int level=(int)Math.sqrt((double)energy/frame);
                energy=0;
                measure(level);
                if(quietLimit>0 && !speech && samples>=waitSamples)stop=Stop.EMPTY;
                else if(quietLimit>0 && speech && quiet>=quietLimit)stop=Stop.SILENCE;
            }
        }
        return i;
    }

    private void measure(int level){
        levels[(int)(frames++%WINDOW)]=level;
        // Follow the loudest lasting level. Smoothing keeps one click from counting as a voice.
        smooth+=(level-smooth)/8;
        voice=Math.max(voice,smooth);
        if(!speech){
            speech=recentSound()>=START_FRAMES;
            quiet=level>=START_LEVEL?0:quiet+frame;
            return;
        }
        double threshold=threshold();
        if(level>=threshold)quiet=0;
        // The floor rises only after it has been heard for a while. Count those frames as quiet too,
        // so the silence setting is still measured from the last word.
        else quiet=Math.max(quiet+frame,(long)trailingBelow(threshold)*frame);
    }

    private double threshold(){
        double floor=Math.min(floor(),voice*BELOW_VOICE);
        return Math.max(QUIET_LEVEL,floor*ABOVE_FLOOR);
    }

    /** Zero means unknown until one full window has been heard. */
    private int floor(){
        if(frames<WINDOW)return 0;
        System.arraycopy(levels,0,sorted,0,WINDOW);
        Arrays.sort(sorted);
        return sorted[FLOOR_INDEX];
    }

    /** age 0 is the newest frame. */
    private int recent(int age){
        return levels[(int)((frames-1-age)%WINDOW)];
    }

    private int recentSound(){
        int count=0;
        for(int age=0;age<START_WINDOW && age<frames;age++)if(recent(age)>=START_LEVEL)count++;
        return count;
    }

    private int trailingBelow(double threshold){
        int count=0;
        while(count<WINDOW && count<frames && recent(count)<threshold)count++;
        return count;
    }

    public long finish(Stop cause){
        if(finalized || cause==Stop.RUNNING)return 0;
        finalized=true;
        if(stop==Stop.RUNNING)stop=cause;
        if(!speech || cause==Stop.CANCEL || cause==Stop.EMPTY)return 0;
        return quietLimit==0?samples:samples-Math.max(0,quiet-rate/2);
    }
}
