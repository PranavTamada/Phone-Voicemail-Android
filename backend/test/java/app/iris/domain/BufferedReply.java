package app.iris.domain;
import app.iris.core.audio.*;
import java.io.ByteArrayOutputStream;
/** Small byte-level test oracle. Production streams straight into the encrypted sink. */
public final class BufferedReply {
    private final Reply detector;
    private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    public BufferedReply(int wait,boolean full){detector=new Reply(16000,wait,full?0:8);bytes.write(new byte[44],0,44);}
    public int feed(short[] block,int count){
        int n=detector.feed(block,count);
        for(int i=0;i<n;i++){bytes.write(block[i]);bytes.write(block[i]>>8);}
        return n;
    }
    public long samples(){return detector.samples();}
    public Reply.Stop reason(){return detector.reason();}
    public int rms(){return detector.rms();}
    public int peak(){return detector.peak();}
    public long nonzero(){return detector.nonzero();}
    public boolean speech(){return detector.speech();}
    public byte[] finish(Reply.Stop why){
        long frames=detector.finish(why);
        return frames==0?null:Wave.finish(bytes.toByteArray(),44+(int)frames*2,16000);
    }
}
