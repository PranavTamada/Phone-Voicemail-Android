package app.iris.core.audio;

import java.io.*;
import java.nio.*;
import java.util.Arrays;

/** Canonical little-endian, mono signed PCM16. Imports are decoded before entering the vault. */
public final class Wave {
    public static final int MAX_BYTES=8*1024*1024;
    /** Standard RIFF while the size fields fit. RF64 supplies 64-bit sizes beyond that. */
    public static byte[] header(long frames,int rate) {
        if(frames<=0 || frames>(Long.MAX_VALUE-80)/2 || rate<8000 || rate>48000)throw new IllegalArgumentException();
        long size=frames*2;
        boolean large=size+36>0xffffffffL;
        ByteBuffer b=ByteBuffer.allocate(large?80:44).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(large?0x34364652:0x46464952).putInt(large?-1:(int)size+36).putInt(0x45564157);
        if(large)b.putInt(0x34367364).putInt(28).putLong(size+72).putLong(size).putLong(frames).putInt(0);
        return b.putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1)
            .putInt(rate).putInt(rate*2).putShort((short)2).putShort((short)16)
            .putInt(0x61746164).putInt(large?-1:(int)size).array();
    }
    public static byte[] finish(byte[] buffer,int size,int rate) {
        if(size<=44 || size>MAX_BYTES || size>buffer.length || size%2!=0 || rate<8000 || rate>48000)
            throw new IllegalArgumentException();
        ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46464952).putInt(size-8).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(rate).putInt(rate*2).putShort((short)2)
            .putShort((short)16).putInt(0x61746164).putInt(size-44);
        return size==buffer.length?buffer:Arrays.copyOf(buffer,size);
    }
    public static int rate(byte[] wav) throws IOException {
        if(wav.length<=44 || wav.length>MAX_BYTES || wav.length%2!=0) throw new IOException();
        int rate=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).getInt(24);
        if(rate<8000 || rate>48000) throw new IOException();
        byte[] header=finish(new byte[46],46,rate);
        for(int i=0;i<44;i++) if((i<4 || i>=8 && i<40) && header[i]!=wav[i]) throw new IOException();
        ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        if(b.getInt(4)!=wav.length-8 || b.getInt(40)!=wav.length-44) throw new IOException();
        return rate;
    }
    public static long millis(byte[] wav) throws IOException {return (wav.length-44)*500L/rate(wav);}
    public static byte[] trim(byte[] wav,long from,long to) throws IOException {
        int rate=rate(wav);
        if(from<0 || to<=from || to>millis(wav)) throw new IOException();
        int first=(int)(from*rate/1000), last=to==millis(wav)?(wav.length-44)/2:(int)(to*rate/1000);
        byte[] result=new byte[44+(last-first)*2];
        System.arraycopy(wav,44+first*2,result,44,result.length-44);
        return finish(result,result.length,rate);
    }
    public static float[] levels(byte[] data,int bars) throws IOException {
        rate(data);
        float[] p=new float[bars];
        for(int i=44;i<data.length;i+=2) {
            int index=(int)((i-44L)*bars/(data.length-44));
            p[index]=Math.max(p[index],Math.abs(data[i+1]<<8 | data[i]&255)/32768f);
        }
        return p;
    }
}
