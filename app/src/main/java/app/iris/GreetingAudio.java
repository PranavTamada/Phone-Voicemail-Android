package app.iris;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.io.*;
import java.nio.*;

/** Decode one short announcement to mono PCM for Asterisk. No microphone input. */
final class GreetingAudio {
    final ByteBuffer output=ByteBuffer.allocate(480044).order(ByteOrder.LITTLE_ENDIAN);
    int rate,channels,phase,count;
    long sum;
    void format(MediaFormat format)throws IOException{
        rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        if(rate<8000||rate>192000||channels<1||channels>8||
            format.containsKey(MediaFormat.KEY_PCM_ENCODING)&&format.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)
            throw new IOException();
    }
    void add(ByteBuffer data)throws IOException{
        data.order(ByteOrder.LITTLE_ENDIAN);
        while(data.remaining()>=2*channels){
            for(int i=0;i<channels;i++)sum+=data.getShort();
            count+=channels;phase+=8000;
            if(phase>=rate){
                if(!output.hasRemaining())throw new IOException();
                output.putShort((short)(sum/count));sum=0;count=0;phase-=rate;
            }
        }
    }
    byte[] convert(Context ctx,Uri uri)throws IOException{
        output.position(44);
        MediaExtractor src=new MediaExtractor();MediaCodec codec=null;
        try{
            src.setDataSource(ctx,uri,null);
            MediaFormat input=null;
            for(int i=0;i<src.getTrackCount();i++){
                MediaFormat f=src.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){input=f;src.selectTrack(i);break;}
            }
            if(input==null)throw new IOException();
            String mime=input.getString(MediaFormat.KEY_MIME);
            long limit=android.os.SystemClock.elapsedRealtime()+20000;
            if("audio/raw".equals(mime)){
                format(input);ByteBuffer data=ByteBuffer.allocate(262144);
                while(src.getSampleTime()>=0){
                    if(android.os.SystemClock.elapsedRealtime()>limit)throw new IOException();
                    data.clear();int n=src.readSampleData(data,0);if(n<0)break;
                    data.position(0);data.limit(n);add(data);if(!src.advance())break;
                }
            }else{
                codec=MediaCodec.createDecoderByType(mime);codec.configure(input,null,null,0);codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean sent=false;
                for(;;){
                    if(android.os.SystemClock.elapsedRealtime()>limit)throw new IOException();
                    int in=sent?-1:codec.dequeueInputBuffer(5000);
                    if(in>=0){
                        ByteBuffer bytes=codec.getInputBuffer(in);bytes.clear();
                        int n=src.readSampleData(bytes,0);
                        if(n<0){codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);sent=true;}
                        else{codec.queueInputBuffer(in,0,n,src.getSampleTime(),0);src.advance();}
                    }
                    int index=codec.dequeueOutputBuffer(info,5000);
                    if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)format(codec.getOutputFormat());
                    if(index<0)continue;
                    if(info.size>0){
                        if(channels==0)format(codec.getOutputFormat(index));
                        ByteBuffer data=codec.getOutputBuffer(index);data.position(info.offset);data.limit(info.offset+info.size);add(data);
                    }
                    codec.releaseOutputBuffer(index,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
            }
        }finally{src.release();if(codec!=null)codec.release();}
        int n=output.position();if(n<4044)throw new IOException();
        output.rewind();output.putInt(0x46464952).putInt(n-8).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2)
            .putShort((short)16).putInt(0x61746164).putInt(n-44);
        return java.util.Arrays.copyOf(output.array(),n);
    }
}
