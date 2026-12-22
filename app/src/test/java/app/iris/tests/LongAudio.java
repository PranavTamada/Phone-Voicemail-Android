package app.iris.tests;

import app.iris.core.audio.*;
import app.iris.data.*;
import app.iris.domain.Catalog;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.spec.SecretKeySpec;

/** Synthetic signal only. Run in a separate, small heap. */
public final class LongAudio {
    static class Count extends OutputStream {
        long size;
        public void write(int value){size++;}
        public void write(byte[] b,int off,int len){size+=len;}
    }
    static long live(){
        System.gc();
        Runtime r=Runtime.getRuntime();
        return r.totalMemory()-r.freeMemory();
    }
    static long baseline;
    static PcmFile.Item record(Vault v,int seconds,int rate)throws Exception{
        short[] pcm=new short[rate/50];
        Arrays.fill(pcm,(short)1000);
        Reply reply=new Reply(rate,12,8);
        try(PcmFile.Writer w=v.create(rate)){
            for(int i=0;i<50*seconds;i++){
                w.append(pcm,pcm.length);
                assert reply.feed(pcm,pcm.length)==pcm.length;
            }
            long bytes=live();
            System.out.println(seconds+" s at "+rate+" Hz, live heap "+bytes+" B, PCM "+w.frames()*2+" B");
            if(seconds==10)baseline=bytes;
            if(seconds>=90)assert bytes<baseline+4*1024*1024;
            assert reply.reason()==Reply.Stop.RUNNING;
            long keep=reply.finish(Reply.Stop.REMOTE);
            assert keep==rate*(long)seconds;
            return w.finish(keep);
        }
    }
    static void pause(int seconds)throws Exception{
        Reply r=new Reply(8000,12,seconds);
        short[] block=new short[8000];
        if(seconds==0)for(int i=0;i<15;i++)r.feed(block,block.length);
        Arrays.fill(block,(short)1000);r.feed(block,block.length);Arrays.fill(block,(short)0);
        for(int i=1;i<(seconds==0?90:seconds);i++)r.feed(block,block.length);
        assert r.reason()==Reply.Stop.RUNNING;
        r.feed(block,block.length);
        assert r.reason()==(seconds==0?Reply.Stop.RUNNING:Reply.Stop.SILENCE);
        assert r.finish(Reply.Stop.REMOTE)==(seconds==0?106*8000:12000);
    }
    public static void main(String[] args)throws Exception{
        for(int s:new int[]{8,20,13,0})pause(s);
        File dir=Files.createTempDirectory("iris-long-").toFile();
        SecretKeySpec key=new SecretKeySpec(new byte[32],"AES");
        AtomicLong free=new AtomicLong(1L<<30);
        try{
            Vault v=new Vault(dir,key,free::get);
            Catalog c=v.load();
            for(int s:new int[]{10,90,120,300,900,1800,3600}){
                PcmFile.Item item=record(v,s,16000);
                Catalog.Message m=new Catalog.Message();m.audio=item.id;m.duration=item.millis;
                if(s==1800){
                    v.checkpoint(m);
                    Vault reopened=new Vault(dir,key);
                    reopened.recover();reopened.recover();
                    c=reopened.load();assert c.messages.size()==1 && c.messages.containsKey(m.id);
                }else{
                    if(s==3600){
                        Count count=new Count();v.export(item.id,count);
                        assert count.size==115200044L && item.millis==3600000;
                        try(PcmFile.Source source=v.source(item.id)){
                            assert source.verify() && source.levels(72)[71]>0;
                            byte[] tail=new byte[2];assert source.read(115199998L,tail,0,2)==2 && tail[0]==(byte)1000;
                        }
                    }
                    v.discard(item.id);
                }
            }
            String id=c.messages.values().iterator().next().audio;
            Count sink=new Count();v.export(id,sink);assert sink.size==57600044;
            try(PcmFile.Source in=v.source(id)){
                byte[] buf=new byte[4];assert in.read(in.frames*2-4,buf,0,4)==4;
                assert buf[0]==(byte)1000 && in.levels(72)[71]>0;
            }
            File backup=new File(dir,"portable");
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(backup))){v.backup(out,"portable-secret".toCharArray());}
            File copy=new File(dir,"copy");
            Vault other=new Vault(copy,key);
            try(InputStream in=new BufferedInputStream(new FileInputStream(backup))){
                Catalog restored=other.restore(in,"portable-secret".toCharArray());
                assert restored.messages.size()==1 && other.verify(restored.messages.values().iterator().next().audio);
            }
            for(File f:copy.listFiles())Files.delete(f.toPath());
            Files.delete(copy.toPath());
            PcmFile.Item g=record(v,100,48000);
            assert g.millis==100000 && v.verify(g.id);
            PcmFile.Item cut=v.trim(g.id,88000,89000);
            assert cut.millis==1000 && v.verify(cut.id);
            v.discard(cut.id);v.discard(g.id);
            for(int rate:new int[]{8000,16000,24000,32000,44100,48000}){
                PcmFile.Item shortClip=record(v,1,rate);
                assert v.verify(shortClip.id);v.discard(shortClip.id);
            }
            try(PcmFile.Writer w=v.create(16000)){
                short[] b=new short[32768];Arrays.fill(b,(short)2000);w.append(b,b.length);
                free.set(PcmFile.RESERVE);
                try{w.append(b,b.length);throw new AssertionError();}catch(PcmFile.LowSpace expected){}
                PcmFile.Item partial=w.finish(32000);
                assert partial.millis==2000 && v.verify(partial.id);v.discard(partial.id);
            }
            try{v.create(16000);throw new AssertionError();}catch(PcmFile.LowSpace expected){}
            assert !v.roomForReply() && v.verify(id);
            File interrupted=new File(dir,Catalog.id()+".work");
            Files.write(interrupted.toPath(),new byte[2]);v.recover();assert !interrupted.exists();
            byte[] header=Wave.header(1L<<32,8000);
            assert header.length==80 && ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getLong(28)==1L<<33;
            try(RandomAccessFile f=new RandomAccessFile(new File(dir,id+".pcm"),"rw")){
                f.seek(1100);int val=f.read();f.seek(1100);f.write(val^1);
            }
            try{v.verify(id);throw new AssertionError();}catch(Exception expected){}
            System.out.println("PASS  streamed audio, seek, trim, recovery, pressure, RF64, backup and integrity");
        }finally{
            for(File f:dir.listFiles())if(!f.isDirectory())Files.deleteIfExists(f.toPath());
            dir.delete();
        }
    }
}
