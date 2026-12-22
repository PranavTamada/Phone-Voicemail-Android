package app.iris.core.audio;

/** Duration-independent signal policy. No PCM ownership or Android dependencies. */
public final class Reply {
    public static final int RATE=16000, FRAME=RATE/50;
    public enum Stop { RUNNING, EMPTY, SILENCE, STORAGE, SAVE, REMOTE, TAKEOVER, CANCEL }
    private final boolean[] recent=new boolean[60];
    private final int rate,frame;
    private final long waitSamples,quietLimit;
    private long samples,quiet,energy,nonzero;
    private double totalEnergy;
    private int active,peak;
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
                int index=(int)((samples/frame-1)%recent.length);
                if(recent[index])active--;
                int threshold=speech?145:200;
                boolean sound=energy>=(long)frame*threshold*threshold;
                energy=0;recent[index]=sound;
                if(sound){active++;quiet=0;}else quiet+=frame;
                speech|=active>=12;
                if(quietLimit>0 && !speech && samples>=waitSamples)stop=Stop.EMPTY;
                else if(quietLimit>0 && speech && quiet>=quietLimit)stop=Stop.SILENCE;
            }
        }
        return i;
    }
    public long finish(Stop cause){
        if(finalized || cause==Stop.RUNNING)return 0;
        finalized=true;
        if(stop==Stop.RUNNING)stop=cause;
        if(!speech || cause==Stop.CANCEL || cause==Stop.EMPTY)return 0;
        return quietLimit==0?samples:samples-Math.max(0,quiet-rate/2);
    }
}
