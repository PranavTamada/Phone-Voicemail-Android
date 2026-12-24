package app.iris.data;

import app.iris.core.audio.Wave;
import app.iris.core.security.Damaged;
import app.iris.core.security.Sealed;
import app.iris.domain.Catalog;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import javax.crypto.SecretKey;

/** Seekable mono PCM16. Every block has a fresh IV and an authenticated object and position. */
public final class PcmFile {
    public static final int BLOCK=65536;
    private static final int OFFSET=1024, BARS=256;
    public static final long RESERVE=16L*1024*1024;
    private static final Set<String> active=ConcurrentHashMap.newKeySet();
    static boolean open(String name){return active.contains(name);}
    static String purpose(String id,long index){return "iris/pcm/1/"+id+"/"+index;}
    static long position(long block){return OFFSET+block*(BLOCK+32L);}
    static long blocks(long bytes){return (bytes-1)/BLOCK+1;}
    public static long remaining(long free,int rate){
        long budget=Math.max(0,free-RESERVE-5L*BLOCK);
        return (budget-budget/1000)/2/rate;
    }
    public static final class LowSpace extends IOException {}
    public static final class Congested extends IOException {}
    public static final class Item {
        public final String id;
        public final int rate;
        public final long frames,millis;
        Item(String id,int rate,long frames){
            this.id=id;this.rate=rate;this.frames=frames;millis=frames*1000/rate;
        }
    }
    /** Four reusable slots bound both producer memory and outstanding disk work. */
    public static final class Writer implements AutoCloseable {
        private final SecretKey key;
        private final LongSupplier space;
        public final int rate;
        public final String id;
        private final Path stage;
        private final RandomAccessFile file;
        private final ExecutorService io=Executors.newSingleThreadExecutor();
        private final ArrayBlockingQueue<byte[]> pool=new ArrayBlockingQueue<>(4);
        private byte[] pcm;
        private final int[] peaks=new int[BARS];
        private long span=128,frames,submitted;
        private int used;
        private volatile Exception failure;
        private volatile boolean closed;
        private boolean sealed;
        /** From here on a killed process must not lose what was already received. */
        private boolean kept;
        private volatile boolean tailing;
        Writer(Path dir,SecretKey key,String id,int rate,LongSupplier space)throws IOException{
            if(rate<8000 || rate>48000)throw new IOException("PCM rate");
            this.rate=rate;this.id=id;this.key=key;this.space=space;
            stage=dir.resolve(id+".work");
            if(space.getAsLong()<=RESERVE+5L*BLOCK)throw new LowSpace();
            active.add(id);
            try{
                Files.createFile(stage);
                file=new RandomAccessFile(stage.toFile(),"rw");
            }catch(IOException failed){active.remove(id);throw failed;}
            for(int i=0;i<4;i++)pool.add(new byte[BLOCK]);
        }
        public long frames(){return frames;}
        public long secondsLeft(){return remaining(space.getAsLong(),rate);}
        private void acquire()throws Exception{
            if(closed)throw new IOException("Closed recording");
            if(failure!=null)throw failure;
            if(pcm!=null)return;
            if(space.getAsLong()<=RESERVE+5L*BLOCK)throw new LowSpace();
            pcm=pool.poll(300,TimeUnit.MILLISECONDS);
            if(pcm==null)throw new Congested();
        }
        private void push(){
            final byte[] batch=pcm;
            final int length=used;
            final long block=submitted++;
            used=0;pcm=null;
            io.execute(()->{
                byte[] payload=length==BLOCK?batch:Arrays.copyOf(batch,length);
                try{
                    if(failure==null){
                        file.seek(position(block));
                        Sealed.write(file,key,purpose(id,block),payload);
                    }
                }catch(Exception error){failure=error;}
                finally{Arrays.fill(payload,(byte)0);Arrays.fill(batch,(byte)0);pool.add(batch);}
            });
        }
        /**
         * Writes a note beside the recording. Whoever opens the library after a kill finishes the message from it.
         * Until then an interrupted recording is deleted, because nobody has spoken yet.
         */
        public void keep(byte[] note)throws Exception{
            if(kept || closed)throw new IOException();
            if(failure!=null)throw failure;
            kept=true;
            byte[] copy=note.clone();
            io.execute(()->{
                Path tmp=null;
                try{
                    if(failure!=null)return;
                    tmp=Files.createTempFile(stage.getParent(),"pending-",".part");
                    try(FileOutputStream out=new FileOutputStream(tmp.toFile())){
                        ByteArrayOutputStream whole=new ByteArrayOutputStream();
                        Sealed.write(new DataOutputStream(whole),key,note(id),copy);
                        out.write(whole.toByteArray());out.getFD().sync();
                    }
                    Files.move(tmp,stage.resolveSibling(id+".note"),StandardCopyOption.ATOMIC_MOVE);
                }catch(Exception unsafe){/* The recording goes on. Only a kill would now lose it. */}
                finally{if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException ignored){}}
            });
        }
        public boolean kept(){return kept;}
        /** The unfinished block, twice a second. One write call, so a kill leaves the old or the new one. */
        private void tail(){
            if(tailing || failure!=null)return;
            tailing=true;
            final byte[] part=Arrays.copyOf(pcm,used);
            final long block=submitted;
            io.execute(()->{
                try{
                    if(failure!=null)return;
                    ByteArrayOutputStream whole=new ByteArrayOutputStream(part.length+32);
                    Sealed.write(new DataOutputStream(whole),key,purpose(id,block),part);
                    file.seek(position(block));file.write(whole.toByteArray());
                }catch(Exception error){failure=error;}
                finally{Arrays.fill(part,(byte)0);tailing=false;}
            });
        }
        /** Stops writing but leaves the file and its note for Vault.salvage. */
        public void leave()throws IOException{
            if(sealed || closed)return;
            if(!kept){close();return;}
            closed=true;
            try{
                if(used>0)push();
                drain();
            }catch(Exception partly){io.shutdownNow();}
            finally{file.close();active.remove(id);}
        }
        private void sample(int value)throws Exception{
            if(pcm==null)acquire();
            if(frames==span*BARS){
                for(int i=0;i<BARS/2;i++)peaks[i]=Math.max(peaks[2*i],peaks[2*i+1]);
                Arrays.fill(peaks,BARS/2,BARS,0);span*=2;
            }
            int bar=(int)(frames/span);
            peaks[bar]=Math.max(peaks[bar],Math.abs(value));
            pcm[used++]=(byte)value;pcm[used++]=(byte)(value>>8);frames++;
            if(used==BLOCK)push();
            else if(kept && frames%(rate/2)==0)tail();
        }
        public void append(short[] data,int n)throws Exception{
            if(n<0 || n>data.length || closed)throw new IOException();
            if(failure!=null)throw failure;
            for(int i=0;i<n;i++)sample(data[i]);
        }
        public void bytes(byte[] data,int off,int length)throws Exception{
            if(off<0 || length<0 || off>data.length-length || length%2!=0 || closed)throw new IOException();
            for(int i=off;i<off+length;i+=2)sample((data[i]&255)|(data[i+1]<<8));
        }
        private void drain()throws Exception{
            io.shutdown();
            if(!io.awaitTermination(15,TimeUnit.SECONDS))throw new IOException("Storage stalled");
            if(failure!=null)throw failure;
        }
        public Item finish(long keep)throws Exception{
            if(keep<=0 || keep>frames || closed)throw new IOException("Invalid recording");
            if(used>0)push();
            drain();
            long bytes=keep*2,last=blocks(bytes)-1;
            int length=(int)(bytes-last*BLOCK);
            if(keep!=frames){
                file.seek(position(last));
                byte[] original=Sealed.read(file,key,purpose(id,last),BLOCK);
                if(length>original.length)throw new IOException();
                byte[] tail=Arrays.copyOf(original,length);
                Arrays.fill(original,(byte)0);
                try{file.seek(position(last));Sealed.write(file,key,purpose(id,last),tail);}
                finally{Arrays.fill(tail,(byte)0);}
                file.setLength(position(last)+length+32);
            }
            header(file,key,id,rate,keep,span,peaks);
            if(file.length()!=OFFSET+bytes+blocks(bytes)*32)throw new IOException("Incomplete audio");
            file.close();closed=true;sealed=true;
            return new Item(id,rate,keep);
        }
        public void close()throws IOException{
            if(sealed || closed)return;
            closed=true;io.shutdownNow();
            if(pcm!=null)Arrays.fill(pcm,(byte)0);
            try{io.awaitTermination(5,TimeUnit.SECONDS);}catch(InterruptedException stop){Thread.currentThread().interrupt();}
            try{file.close();}finally{
                active.remove(id);
                Files.deleteIfExists(stage.resolveSibling(id+".note"));Files.deleteIfExists(stage);
            }
        }
    }
    static void release(String id){active.remove(id);}
    static String note(String id){return "iris/note/1/"+id;}
    private static void header(RandomAccessFile file,SecretKey key,String id,int rate,long frames,long span,int[] peaks)throws Exception{
        ByteBuffer meta=ByteBuffer.allocate(20+2*BARS);
        meta.putInt(rate).putLong(frames).putLong(span);
        for(int peak:peaks)meta.putShort((short)peak);
        file.seek(0);Sealed.write(file,key,purpose(id,-1),meta.array());file.getFD().sync();
    }
    /**
     * Finishes a recording whose process was killed. Keeps every block up to the first one that is missing or
     * does not verify. Returns null when nothing verifies. Running it twice gives the same result.
     */
    static Item salvage(Path stage,SecretKey key,String id,int rate)throws Exception{
        if(rate<8000 || rate>48000)throw new Damaged("PCM rate");
        try(RandomAccessFile file=new RandomAccessFile(stage.toFile(),"rw")){
            long bytes=0,span=128;
            int[] peaks=new int[BARS];
            for(long n=0;;n++){
                if(file.length()<=position(n)+32)break;
                byte[] data;
                file.seek(position(n));
                try{data=Sealed.read(file,key,purpose(id,n),BLOCK);}
                catch(Damaged | EOFException | javax.crypto.AEADBadTagException cut){break;}
                if(data.length==0 || data.length%2!=0)break;
                for(int i=0;i<data.length;i+=2){
                    long frame=(bytes+i)/2;
                    if(frame==span*BARS){
                        for(int j=0;j<BARS/2;j++)peaks[j]=Math.max(peaks[2*j],peaks[2*j+1]);
                        Arrays.fill(peaks,BARS/2,BARS,0);span*=2;
                    }
                    int bar=(int)(frame/span);
                    peaks[bar]=Math.max(peaks[bar],Math.abs((short)((data[i]&255)|(data[i+1]<<8))));
                }
                Arrays.fill(data,(byte)0);
                bytes+=data.length;
                if(data.length<BLOCK)break;
            }
            if(bytes==0)return null;
            file.setLength(OFFSET+bytes+blocks(bytes)*32);
            header(file,key,id,rate,bytes/2,span,peaks);
            return new Item(id,rate,bytes/2);
        }
    }
    public static final class Source implements Closeable {
        public final int rate;
        public final long frames;
        private final SecretKey key;
        private final String id;
        private final RandomAccessFile file;
        private byte[] cache,legacy;
        private long index=-1,span;
        private int[] peaks;
        Source(byte[] data)throws IOException{
            file=null;id=null;key=null;legacy=data;
            rate=Wave.rate(data);frames=(data.length-44)/2;
        }
        Source(Path path,SecretKey key,String id)throws Exception{
            this.id=id;this.key=key;file=new RandomAccessFile(path.toFile(),"r");
            try{
                ByteBuffer meta=ByteBuffer.wrap(Sealed.read(file,key,purpose(id,-1),OFFSET-32));
                rate=meta.getInt();frames=meta.getLong();span=meta.getLong();
                if(rate<8000 || rate>48000 || frames<=0 || frames>Long.MAX_VALUE/1000 || span<=0 ||
                    span>Long.MAX_VALUE/BARS || frames>span*BARS || meta.remaining()!=2*BARS)throw new Damaged("Audio header");
                peaks=new int[BARS];for(int i=0;i<BARS;i++)peaks[i]=meta.getShort()&65535;
                if(file.length()!=OFFSET+frames*2+blocks(frames*2)*32)throw new Damaged("Incomplete audio");
            }catch(Exception e){file.close();throw e;}
        }
        public long millis(){return frames*1000/rate;}
        private byte[] block(long n)throws Exception{
            if(cache==null || n!=index){
                if(cache!=null)Arrays.fill(cache,(byte)0);
                cache=null;file.seek(position(n));
                byte[] data=Sealed.read(file,key,purpose(id,n),BLOCK);
                if(data.length!=Math.min(BLOCK,frames*2-n*BLOCK))throw new Damaged("Audio block");
                cache=data;index=n;
            }
            return cache;
        }
        public synchronized int read(long offset,byte[] dst,int start,int count)throws IOException{
            if(offset<0 || count<0 || start<0 || start>dst.length-count)throw new IOException();
            if(offset>=frames*2)return -1;
            int n=(int)Math.min(count,frames*2-offset),copied=0;
            if(legacy!=null){System.arraycopy(legacy,44+(int)offset,dst,start,n);return n;}
            try{
                while(copied<n){
                    byte[] data=block(offset/BLOCK);int at=(int)(offset%BLOCK);
                    int take=Math.min(n-copied,data.length-at);
                    System.arraycopy(data,at,dst,start+copied,take);copied+=take;offset+=take;
                }
                return n;
            }catch(Exception bad){throw new IOException("Audio verification failed",bad);}
        }
        public float[] levels(int bars)throws IOException{
            if(legacy!=null)return Wave.levels(legacy,bars);
            float[] result=new float[bars];
            for(int i=0;i<peaks.length && i*span<frames;i++){
                int first=(int)((double)i*span*bars/frames);
                int end=(int)Math.min(bars,Math.ceil((double)(i+1)*span*bars/frames));
                for(int j=first;j<end;j++)result[j]=Math.max(result[j],peaks[i]/32768f);
            }
            return result;
        }
        public boolean verify()throws Exception{
            boolean audible=false;
            if(legacy!=null){
                for(int i=44;i<legacy.length;i++)if(legacy[i]!=0)return true;
            }else for(long i=0;i<blocks(frames*2);i++){
                byte[] data=block(i);
                if(!audible)for(byte b:data)if(b!=0){audible=true;break;}
            }
            return audible;
        }
        public synchronized void close()throws IOException{
            if(cache!=null)Arrays.fill(cache,(byte)0);
            if(legacy!=null)Arrays.fill(legacy,(byte)0);
            if(file!=null)file.close();
        }
    }
}
