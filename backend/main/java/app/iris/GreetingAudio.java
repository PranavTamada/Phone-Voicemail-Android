package app.iris;

import android.content.Context;
import app.iris.data.*;
import android.media.*;
import android.net.Uri;
import java.io.*;
import java.nio.*;

/** Stream decoder output to the private staging file. Only a stalled decoder times out. */
final class GreetingAudio {
    final short[] buffer=new short[4096];
    int used;
    PcmFile.Writer output;
    Vault vault;
    int target,rate,channels,phase,count;
    long sum;
    void format(MediaFormat format)throws Exception{
        rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int next=Math.min(48000,rate);
        if(output!=null && target!=next)throw new IOException();
        target=next;
        channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        if(rate<8000||rate>192000||channels<1||channels>8||
            format.containsKey(MediaFormat.KEY_PCM_ENCODING)&&format.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)
            throw new IOException();
    }
    void add(ByteBuffer data)throws Exception{
        if(output==null)output=vault.create(target);
        data.order(ByteOrder.LITTLE_ENDIAN);
        while(data.remaining()>=2*channels){
            for(int i=0;i<channels;i++)sum+=data.getShort();
            count+=channels;phase+=target;
            if(phase>=rate){
                buffer[used++]=(short)(sum/count);
                if(used==buffer.length){output.append(buffer,used);used=0;}
                sum=0;count=0;phase-=rate;
            }
        }
    }
    PcmFile.Item convert(Context ctx,Vault store,Uri uri)throws Exception{
        vault=store;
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
                        limit=android.os.SystemClock.elapsedRealtime()+20000;
                        if(channels==0)format(codec.getOutputFormat(index));
                        ByteBuffer data=codec.getOutputBuffer(index);data.position(info.offset);data.limit(info.offset+info.size);add(data);
                    }
                    codec.releaseOutputBuffer(index,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
            }
            if(output==null)throw new IOException();
            if(used>0)output.append(buffer,used);
            if(output.frames()<target/10)throw new IOException();
            return output.finish(output.frames());
        }finally{
            java.util.Arrays.fill(buffer,(short)0);
            try{if(output!=null)output.close();}
            finally{src.release();if(codec!=null)codec.release();}
        }
    }
}
