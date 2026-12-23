package app.iris.core.audio;

import java.io.IOException;
import java.util.Arrays;

/**
 * Raises a quiet recording while it plays. The stored file is never touched. Where the raised sound would
 * pass the limit, the gain glides down before the peak and back up after it, so nothing is clipped.
 */
public final class Loudness {
    public interface Source {
        int read(long offset,byte[] into,int start,int count)throws IOException;
    }
    /** Speech at this level (RMS, of 32767) is comfortable on an earpiece. Louder recordings stay as they are. */
    static final int TARGET=3000;
    /** 18 dB. More would mostly raise line noise. */
    static final float MOST=8;
    static final int LIMIT=29000;
    /** Below this there is no speech worth raising. */
    private static final int SILENT=40;
    /** Evenly spaced reads keep the measurement short for a recording of any length. */
    private static final int PLACES=48,PART=32768;
    public final float gain;
    /** Samples in one step of 10 ms. Within a step the gain moves in a straight line. */
    public final int step;
    private final float climb;
    private float now=-1;
    public Loudness(int rate,float gain){
        this.gain=Math.max(1,Math.min(MOST,gain));
        step=Math.max(1,rate/100);
        // Back up by 6 dB in 300 ms.
        climb=(float)Math.pow(2,1/30.0);
    }
    /** Level of the speech: nine of ten 20 ms frames are quieter than this. */
    public static Loudness measure(Source source,long frames,int rate)throws IOException{
        int frame=Math.max(1,rate/50),count=0;
        int[] levels=new int[PLACES*(PART/2/frame+1)];
        byte[] part=new byte[PART];
        long bytes=frames*2,gap=Math.max(PART,bytes/PLACES/2*2);
        try{
            for(int place=0;place<PLACES && place*gap<bytes;place++){
                int n=source.read(place*gap,part,0,(int)Math.min(PART,bytes-place*gap));
                for(int at=0;at+frame*2<=n;at+=frame*2){
                    double sum=0;
                    for(int i=0;i<frame;i++){double v=sample(part,at+2*i);sum+=v*v;}
                    if(count<levels.length)levels[count++]=(int)Math.sqrt(sum/frame);
                }
            }
        }finally{Arrays.fill(part,(byte)0);}
        if(count==0)return new Loudness(rate,1);
        Arrays.sort(levels,0,count);
        int level=levels[(int)(count*.9)];
        return new Loudness(rate,level<SILENT?1:TARGET/(float)level);
    }
    private static int sample(byte[] pcm,int at){return (pcm[at]&255)|(pcm[at+1]<<8);}
    private float room(byte[] pcm,int from,int to){
        int peak=1;
        for(int i=from;i+1<to;i+=2)peak=Math.max(peak,Math.abs(sample(pcm,i)));
        return Math.min(gain,LIMIT/(float)peak);
    }
    /**
     * Changes the buffer in place. The next step of audio, if any, shows what is coming.
     * Every buffer but the last must hold whole steps, or the gain would have to jump.
     */
    public void apply(byte[] pcm,int length,byte[] next,int nextLength){
        if(gain<=1)return;
        int size=step*2;
        float here=room(pcm,0,Math.min(size,length));
        if(now<0)now=here;
        for(int at=0;at<length;at+=size){
            int end=Math.min(length,at+size);
            float after=end<length?room(pcm,end,Math.min(length,end+size)):nextLength>0?room(next,0,nextLength):here;
            // Both ends of the line stay within what this step and the next one allow.
            float from=Math.min(now,here),to=Math.min(Math.min(here,after),from*climb);
            int n=(end-at)/2;
            for(int i=0;i<n;i++){
                float g=from+(to-from)*i/n;
                int v=Math.round(sample(pcm,at+2*i)*g);
                pcm[at+2*i]=(byte)v;pcm[at+2*i+1]=(byte)(v>>8);
            }
            now=to;here=after;
        }
    }
}
