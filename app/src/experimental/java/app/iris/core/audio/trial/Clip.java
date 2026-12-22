package app.iris.core.audio.trial;

import java.io.*;
import app.iris.core.audio.Wave;
import app.iris.data.PcmFile;
import java.util.Arrays;

/** Owns the authenticated mono WAV. Resample into the sliding window without a plaintext staging file. */
final class Clip implements Closeable {
    static final int LIMIT_FRAMES=Integer.MAX_VALUE-10*Trial.HZ, WINDOW=32768, BEEP=Trial.HZ/4;
    final int voice,total,drain,beepFrames;
    private final int rate,frames;
    private final byte[] wav;
    private boolean closed;
    private PcmFile.Source source;
    private byte[] cache;
    private int first=-1,last=-1;
    Clip(PcmFile.Source data,boolean replies)throws IOException{
        source=data;wav=null;rate=data.rate;
        if(data.frames>LIMIT_FRAMES)throw new IOException("clipLength");
        frames=(int)data.frames;
        long scaled=(frames*(long)Trial.HZ+rate-1)/rate;
        if(scaled<=0 || scaled>LIMIT_FRAMES)throw new IOException("clipLength");
        voice=(int)scaled;beepFrames=replies?BEEP:0;
        total=Trial.LEAD+voice+(replies?BEEP:Trial.TAIL);
        drain=total-(replies?0:Trial.TAIL/2);cache=new byte[PcmFile.BLOCK];
    }

    Clip(byte[] audio,boolean replies)throws IOException {
        rate=Wave.rate(audio);
        frames=(audio.length-44)/2;
        voice=(int)((frames*(long)Trial.HZ+rate-1)/rate);
        if(voice<=0 || voice>LIMIT_FRAMES)throw new IOException("clipLength");
        wav=audio;
        beepFrames=replies?BEEP:0;
        total=Trial.LEAD+voice+(replies?BEEP:Trial.TAIL);
        drain=total-(replies?0:Trial.TAIL/2);
    }
    @Override public void close(){closed=true;if(wav!=null)Arrays.fill(wav,(byte)0);if(cache!=null)Arrays.fill(cache,(byte)0);}
    int voiceMs(){return (int)(voice*1000L/Trial.HZ);}
    long streamBudget(){return (total*1000L+Trial.HZ-1)/Trial.HZ+15000L;}
    private int sample(int frame)throws IOException{
        if(source!=null){
            if(frame<first || frame>=last){
                first=frame;
                int n=source.read(2L*first,cache,0,cache.length);
                if(n<=0)throw new EOFException();
                last=first+n/2;
            }
            int i=2*(frame-first);
            return (short)((cache[i]&255)|(cache[i+1]<<8));
        }
        int i=44+2*frame;
        return (short)((wav[i]&255)|(wav[i+1]<<8));
    }
    static short beep(int frame){
        // Five millisecond ramps at each end prevent clicks.
        int ramp=Math.min(240,Math.min(frame,BEEP-1-frame));
        return (short)(7200*Math.sin(frame*2*Math.PI*830/Trial.HZ)*ramp/240);
    }
    private short render(int offset)throws IOException{
        if(offset<0 || offset>=voice+beepFrames)return 0;
        if(offset>=voice)return beep(offset-voice);
        long scaled=(long)offset*rate;
        int index=(int)(scaled/Trial.HZ);
        int a=sample(index),b=sample(Math.min(index+1,frames-1));
        return (short)(a+(b-a)*(scaled%Trial.HZ)/Trial.HZ);
    }
    // Compact only when another full-sized write could cross the window boundary.
    final class Cursor {
        final short[] block=new short[WINDOW];
        int offset,limit,loaded,accepted;
        void prepare()throws IOException{
            if(limit-offset>=Trial.MAX_FRAMES || loaded==total)return;
            int keep=limit-offset;
            if(keep>0)System.arraycopy(block,offset,block,0,keep);
            offset=0;limit=keep;
            if(closed)throw new IOException("clipClosed");
            while(limit<WINDOW && loaded<total)block[limit++]=render(loaded++-Trial.LEAD);
        }
        void advance(int n)throws Trial.Stop{
            Trial.require(n>=0 && offset+n<=limit,"badCursor");offset+=n;accepted+=n;
        }
    }
    Cursor cursor()throws IOException{
        if(closed)throw new IOException("clipClosed");
        return new Cursor();
    }
}
