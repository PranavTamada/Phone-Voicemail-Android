package app.iris.data;

import app.iris.core.audio.Wave;
import app.iris.core.security.Damaged;
import app.iris.core.security.Sealed;
import app.iris.domain.Catalog;
import java.io.*;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.SecretKey;

/** Access only on the single repository queue. Immutable blobs are committed before the index. */
public final class Vault {
    private final Path dir;
    private final SecretKey key;
    private static final String INDEX="catalog";
    /** The catalog before the last change. Used only when the current one is missing or damaged. */
    private static final String PREVIOUS="previous";
    public Vault(File folder,SecretKey key) throws IOException {
        this(folder,key,folder::getUsableSpace);
    }
    public Vault(File folder,SecretKey key,java.util.function.LongSupplier free)throws IOException{
        this.free=free;this.key=key;dir=folder.toPath();Files.createDirectories(dir);
    }
    private Path path(String name) {
        if(!INDEX.equals(name) && !PREVIOUS.equals(name) && !"ready".equals(name) && !UUID.fromString(name).toString().equals(name)) throw new IllegalArgumentException();
        return dir.resolve(name+".iris");
    }
    private byte[] read(String name) throws Exception {return read(path(name),"iris/1/"+name);}
    private byte[] read(Path file,String purpose) throws Exception {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            byte[] result=Sealed.read(in,key,purpose);
            if(in.read()!=-1) throw new Damaged("Extra data");
            return result;
        }
    }
    private void write(String name,byte[] data) throws Exception {
        if(free.getAsLong()<data.length+1024*1024) throw new IOException("Storage low");
        Path tmp=Files.createTempFile(dir,"pending-",".part");
        try {
            try(FileOutputStream file=new FileOutputStream(tmp.toFile());
                DataOutputStream out=new DataOutputStream(new BufferedOutputStream(file))) {
                Sealed.write(out,key,"iris/1/"+name,data);out.flush();file.getFD().sync();
            }
            Files.move(tmp,path(name),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    public Catalog load() throws Exception {
        if(Files.notExists(path(INDEX)) && Files.exists(path(PREVIOUS)))return fallBack(new IOException("Missing catalog"));
        if(Files.notExists(path(INDEX))) {
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.{iris,pcm}")) {
                if(files.iterator().hasNext()) throw new IOException("Missing catalog");
            }
            commit(new Catalog());
        }
        byte[] data;
        try{data=read(INDEX);}
        catch(Exception failure){
            if(!damaged(failure) || Files.notExists(path(PREVIOUS)))throw failure;
            return fallBack(failure);
        }
        // Readable but not understood means a newer Iris wrote it. Never replace that with something older.
        return CatalogCodec.decode(data);
    }
    /**
     * The current catalog cannot be used. Take the one before it, and list every recording it does not know,
     * so nothing is deleted. The damaged file is kept.
     */
    private Catalog fallBack(Exception why)throws Exception{
        Catalog old;
        try{old=CatalogCodec.decode(read(path(PREVIOUS),"iris/1/"+INDEX));}
        catch(Exception alsoLost){why.addSuppressed(alsoLost);throw why;}
        old.messages.values().removeIf(m->Files.notExists(part(m.audio,".pcm")) && Files.notExists(path(m.audio)));
        Set<String> known=old.audio();
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.{pcm,iris}")){
            for(Path file:files){
                String name=file.getFileName().toString();
                if(!name.matches("[0-9a-f-]{36}[.](pcm|iris)") || known.contains(name.substring(0,36)))continue;
                Catalog.Message found=new Catalog.Message();
                found.audio=name.substring(0,36);found.label="Recovered recording";
                found.date=Files.getLastModifiedTime(file).toMillis();
                try(PcmFile.Source audio=source(found.audio)){found.duration=audio.millis();}
                catch(Exception unreadable){
                    if(!damaged(unreadable))throw unreadable;
                    continue;
                }
                old.messages.put(found.id,found);
            }
        }
        if(Files.exists(path(INDEX))){
            Files.createDirectories(held());
            Files.move(path(INDEX),held().resolve("catalog-"+Catalog.id()+".iris"),StandardCopyOption.ATOMIC_MOVE);
        }
        commit(old);
        return old;
    }
    public String store(byte[] wav) throws Exception {
        Wave.rate(wav);
        String id=Catalog.id();
        write(id,wav);
        return id;
    }
    private final java.util.function.LongSupplier free;
    private Path part(String id,String suffix){
        if(!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException();
        return dir.resolve(id+suffix);
    }
    public PcmFile.Writer create(int rate)throws IOException{return new PcmFile.Writer(dir,key,Catalog.id(),rate,free);}
    public void discard(String id)throws IOException{
        PcmFile.release(id);Files.deleteIfExists(part(id,".note"));Files.deleteIfExists(part(id,".work"));
    }
    /** What a recording needs to become a message without the process that made it. */
    public static byte[] note(Catalog.Message draft,int rate)throws IOException{
        Catalog one=new Catalog();one.messages.put(draft.id,draft);
        byte[] text=CatalogCodec.encode(one);
        return java.nio.ByteBuffer.allocate(4+text.length).putInt(rate).put(text).array();
    }
    /**
     * Saves the verified part of a recording that was cut off. Null when there is nothing to save.
     * If this is interrupted too, the next open does it again.
     */
    public Catalog.Message salvage(String id)throws Exception{
        Path stage=part(id,".work"),note=part(id,".note");
        if(PcmFile.open(id) || Files.notExists(note))return null;
        Catalog current=load();
        for(Catalog.Message known:current.messages.values())if(known.audio.equals(id)){
            Files.deleteIfExists(note);return null;
        }
        if(Files.notExists(stage)){Files.deleteIfExists(note);return null;}
        Catalog.Message message;
        PcmFile.Item audio=null;
        try{
            java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(read(note,PcmFile.note(id)));
            if(data.remaining()<5)throw new Damaged("Recording note");
            int rate=data.getInt();byte[] text=new byte[data.remaining()];data.get(text);
            Catalog one;
            try{one=CatalogCodec.decode(text);}catch(IOException invalid){throw new Damaged("Recording note");}
            if(one.messages.size()!=1)throw new Damaged("Recording note");
            message=one.messages.values().iterator().next();
            if(!message.audio.equals(id))throw new Damaged("Recording note");
            audio=PcmFile.salvage(stage,key,id,rate);
        }catch(Exception failure){
            if(!damaged(failure))throw failure;
            // The note is unreadable, so nothing says who called. Keep the sound beside the library.
            Files.createDirectories(held());
            Files.move(stage,held().resolve(id+".work"),StandardCopyOption.ATOMIC_MOVE);
            Files.move(note,held().resolve("ready-"+id+".note"),StandardCopyOption.ATOMIC_MOVE);
            return null;
        }
        if(audio==null){discard(id);return null;}
        message.duration=audio.millis;
        publish(current,message);
        return message;
    }
    public boolean roomForReply(){return free.getAsLong()>PcmFile.RESERVE+5L*PcmFile.BLOCK;}
    public PcmFile.Source source(String id)throws Exception{
        Path target=part(id,".pcm");
        if(Files.exists(target))return new PcmFile.Source(target,key,id);
        Path work=part(id,".work");
        if(Files.exists(work))return new PcmFile.Source(work,key,id);
        return new PcmFile.Source(audio(id));
    }
    /** Compatibility reader for original single-record files only. */
    public byte[] audio(String id)throws Exception{
        byte[] data=read(id);Wave.rate(data);return data;
    }
    public boolean verify(String id)throws Exception{
        try(PcmFile.Source s=source(id)){return s.verify();}
    }
    public float[] levels(String id,int bars)throws Exception{
        try(PcmFile.Source s=source(id)){return s.levels(bars);}
    }
    public void export(String id,OutputStream out)throws Exception{
        if(out==null)throw new IOException("No destination");
        try(PcmFile.Source s=source(id)){
            out.write(Wave.header(s.frames,s.rate));
            byte[] buf=new byte[PcmFile.BLOCK];
            try{
                long off=0;int n;
                while((n=s.read(off,buf,0,buf.length))>0){out.write(buf,0,n);off+=n;}
                out.flush();
            }finally{Arrays.fill(buf,(byte)0);}
        }
    }
    public PcmFile.Item trim(String id,long start,long end)throws Exception{
        try(PcmFile.Source s=source(id);PcmFile.Writer w=create(s.rate)){
            if(start<0 || start>=end || end>s.millis())throw new IOException();
            long at=start*s.rate/1000*2,limit=end==s.millis()?s.frames*2:end*s.rate/1000*2;
            byte[] buf=new byte[PcmFile.BLOCK];
            try{
                while(at<limit){
                    int n=s.read(at,buf,0,(int)Math.min(buf.length,limit-at));
                    if(n<=0)throw new IOException();
                    w.bytes(buf,0,n);at+=n;
                }
                return w.finish(w.frames());
            }finally{Arrays.fill(buf,(byte)0);}
        }
    }
    private void promote(String id)throws Exception{
        Path stage=part(id,".work");
        if(Files.exists(stage)){
            if(Files.exists(part(id,".pcm")) || Files.exists(path(id)))throw new IOException("Duplicate audio");
            Files.move(stage,part(id,".pcm"),StandardCopyOption.ATOMIC_MOVE);
            PcmFile.release(id);
        }
    }
    /** Called only after final live authorization, release and the last save guard. */
    public void checkpoint(Catalog.Message message)throws Exception{
        if(Files.exists(path("ready")))throw new IOException("Pending save requires recovery");
        Catalog one=new Catalog();one.messages.put(message.id,message);
        write("ready",CatalogCodec.encode(one));
    }
    public void publish(Catalog c,Catalog.Message message)throws Exception{
        // An earlier save may have been interrupted. Finish it first so neither message is lost.
        Catalog.Message earlier=settle(message.audio);
        if(earlier!=null)c.messages.putIfAbsent(earlier.id,earlier);
        checkpoint(message);
        c.messages.put(message.id,message);commit(c);
        Files.deleteIfExists(path("ready"));
        Files.deleteIfExists(part(message.audio,".note"));
    }
    /** Returns the messages that were cut off by a kill and are saved now. */
    public List<Catalog.Message> recover()throws Exception{
        List<Catalog.Message> saved=new ArrayList<>();
        Catalog.Message pending=settle("");
        if(pending!=null){saved.add(pending);Files.deleteIfExists(part(pending.audio,".note"));}
        for(String id:named("*.note",".note")){
            if(PcmFile.open(id))continue;
            Catalog.Message message=salvage(id);
            if(message!=null)saved.add(message);
        }
        // Whatever is left was cut off before anybody spoke.
        for(String id:named("*.work",".work"))if(!PcmFile.open(id))Files.deleteIfExists(part(id,".work"));
        return saved;
    }
    private List<String> named(String glob,String suffix)throws IOException{
        List<String> ids=new ArrayList<>();
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,glob)){
            for(Path f:files){
                String name=f.getFileName().toString();
                if(name.matches("[0-9a-f-]{36}[.][a-z]+") && name.endsWith(suffix))ids.add(name.substring(0,36));
            }
        }
        return ids;
    }
    /**
     * Finishes one interrupted save. Returns its message, or null when there is none or it was set aside.
     * saving is the audio of a reply that is being published right now.
     */
    private Catalog.Message settle(String saving)throws Exception{
        if(Files.notExists(path("ready")))return null;
        // This proves that the key works and the library is healthy. If it throws, nothing is moved.
        Catalog current=load();
        Catalog.Message message=null;
        try{
            message=pending();
            if(!current.messages.containsKey(message.id))checkAudio(message);
        }catch(Exception failure){
            if(!damaged(failure))throw failure;
            quarantine(current,message,saving);
            return null;
        }
        if(!current.messages.containsKey(message.id)){
            // A catalog that fell back may list this sound without knowing the caller.
            String audio=message.audio;
            current.messages.values().removeIf(m->m.audio.equals(audio));
            current.messages.put(message.id,message);
            commit(current);
        }
        Files.deleteIfExists(path("ready"));
        return message;
    }
    private Catalog.Message pending()throws Exception{
        byte[] data=read("ready");
        Catalog one;
        try{one=CatalogCodec.decode(data);}
        catch(IOException invalid){throw new Damaged("Recovery record");}
        if(one.messages.size()!=1)throw new Damaged("Recovery record");
        return one.messages.values().iterator().next();
    }
    private void checkAudio(Catalog.Message message)throws Exception{
        String id=message.audio;
        if(Files.notExists(part(id,".pcm")) && Files.notExists(part(id,".work")) && Files.notExists(path(id)))
            throw new Damaged("Missing audio");
        try(PcmFile.Source audio=source(id)){
            if(audio.millis()!=message.duration || !audio.verify())throw new Damaged("Recovery audio");
        }
    }
    /** An allow list. Anything unknown, including key and disk errors, is treated as temporary. */
    private static boolean damaged(Exception failure){
        return failure instanceof Damaged || failure instanceof EOFException
            || failure instanceof javax.crypto.AEADBadTagException;
    }
    private Path held(){return dir.resolve("quarantine");}
    private void quarantine(Catalog current,Catalog.Message message,String saving)throws IOException{
        Set<String> ids=new HashSet<>();
        if(message!=null)ids.add(message.audio);
        else ids.addAll(orphans(saving));
        // Never move audio that a saved item still uses.
        ids.removeAll(current.audio());
        Files.createDirectories(held());
        for(String id:ids){
            for(Path file:new Path[]{part(id,".work"),part(id,".pcm"),path(id)})
                if(Files.exists(file))Files.move(file,held().resolve(file.getFileName()),StandardCopyOption.ATOMIC_MOVE);
            PcmFile.release(id);
        }
        // Last on purpose. If this is interrupted, the next open still finds the record and
        // does not delete the audio as an abandoned recording.
        Files.move(path("ready"),held().resolve("ready-"+Catalog.id()+".iris"),StandardCopyOption.ATOMIC_MOVE);
    }
    /** An unreadable record cannot name its audio, so keep every finished or abandoned recording. */
    private Set<String> orphans(String saving)throws IOException{
        Set<String> ids=new HashSet<>();
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.{work,pcm}")){
            for(Path file:files){
                String name=file.getFileName().toString();
                if(!name.matches("[0-9a-f-]{36}[.](work|pcm)"))continue;
                String id=name.substring(0,36);
                if(!id.equals(saving) && !PcmFile.open(id))ids.add(id);
            }
        }
        return ids;
    }
    /** Damaged pending messages kept beside the library. They are not part of backups. */
    public int quarantined(){
        File[] files=held().toFile().listFiles((folder,name)->name.startsWith("ready-") || name.startsWith("catalog-"));
        return files==null?0:files.length;
    }
    public void commit(Catalog c) throws Exception {
        byte[] data=CatalogCodec.encode(c);
        CatalogCodec.decode(data);
        for(String id:c.audio())promote(id);
        if(Files.exists(path(INDEX))){
            Path copy=Files.createTempFile(dir,"pending-",".part");
            try{
                Files.copy(path(INDEX),copy,StandardCopyOption.REPLACE_EXISTING);
                Files.move(copy,path(PREVIOUS),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(copy);}
        }
        write(INDEX,data);
        clean(c);
    }
    /** Only after authenticating the committed index. Never evict referenced audio. */
    public void clean(Catalog c) {
        if(Files.exists(path("ready")))return;
        Set<String> names=c.audio();
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)) {
            for(Path file:files) {
                String name=file.getFileName().toString();
                if(name.matches("pending-.*[.]part") ||
                    (name.matches("[0-9a-f-]{36}[.](iris|pcm)") && !names.contains(name.substring(0,36))))
                    Files.deleteIfExists(file);
            }
        } catch(IOException ignored) { /* retry on next successful open */ }
    }
    public long bytes() {
        long n=0;File[] files=dir.toFile().listFiles();
        if(files!=null) for(File f:files) if(f.isFile()) n+=f.length();
        File[] kept=held().toFile().listFiles();
        if(kept!=null) for(File f:kept) n+=f.length();
        return n;
    }
    /** Returns how many damaged recordings were left out. One of them must not stop the rest. */
    public int backup(OutputStream target,char[] password)throws Exception{
        Catalog c=load();
        int skipped=0;
        for(String id:c.audio()){
            try(PcmFile.Source s=source(id)){s.verify();continue;}
            catch(Exception failure){if(!damaged(failure) && !(failure instanceof NoSuchFileException))throw failure;}
            skipped++;
            c.messages.values().removeIf(m->m.audio.equals(id));
            for(Catalog.Greeting g:new ArrayList<>(c.greetings.values()))if(g.audio.equals(id))c.removeGreeting(g.id);
        }
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(target));
        byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);
        SecretKey portable=Sealed.portable(password,salt);
        out.writeInt(0x49525332);out.write(salt);
        Sealed.write(out,portable,"backup2/catalog",CatalogCodec.encode(c));
        for(String id:c.audio())try(PcmFile.Source s=source(id)){
            byte[] meta=java.nio.ByteBuffer.allocate(12).putInt(s.rate).putLong(s.frames).array();
            String purpose="backup2/"+id;
            Sealed.write(out,portable,purpose,meta);
            for(long n=0,off=0;off<s.frames*2;n++){
                byte[] data=new byte[(int)Math.min(PcmFile.BLOCK,s.frames*2-off)];
                try{
                    if(s.read(off,data,0,data.length)!=data.length)throw new EOFException();
                    Sealed.write(out,portable,purpose+"/"+n,data);
                }finally{Arrays.fill(data,(byte)0);}
                off+=data.length;
            }
        }
        out.flush();
        return skipped;
    }
    public Catalog restore(InputStream source,char[] password)throws Exception{
        Catalog old=load();
        if(!old.audio().isEmpty() || !old.groups.isEmpty() || Files.exists(path("ready")))throw new IOException("Library in use");
        DataInputStream in=new DataInputStream(new BufferedInputStream(source));
        int type=in.readInt();boolean legacy=type==0x49525331;
        if(!legacy && type!=0x49525332)throw new IOException();
        byte[] salt=new byte[16];in.readFully(salt);
        SecretKey portable=Sealed.portable(password,salt);
        Catalog c=CatalogCodec.decode(Sealed.read(in,portable,legacy?"backup/catalog":"backup2/catalog"));
        Set<String> staged=new HashSet<>();
        try{
            for(String id:c.audio()){
                if(legacy){
                    byte[] data=Sealed.read(in,portable,"backup/"+id);
                    try{Wave.rate(data);write(id,data);}finally{Arrays.fill(data,(byte)0);}
                }else{
                    String purpose="backup2/"+id;
                    java.nio.ByteBuffer meta=java.nio.ByteBuffer.wrap(Sealed.read(in,portable,purpose,12));
                    int rate=meta.getInt();long frames=meta.getLong();
                    if(frames<=0 || frames>Long.MAX_VALUE/1000 || frames*2>free.getAsLong()-PcmFile.RESERVE)throw new IOException();
                    try(PcmFile.Writer w=new PcmFile.Writer(dir,key,id,rate,free)){
                        for(long n=0;w.frames()<frames;n++){
                            int length=(int)Math.min(PcmFile.BLOCK,(frames-w.frames())*2);
                            byte[] data=Sealed.read(in,portable,purpose+"/"+n,length);
                            try{if(data.length!=length)throw new IOException();w.bytes(data,0,length);}
                            finally{Arrays.fill(data,(byte)0);}
                        }
                        w.finish(frames);staged.add(id);
                    }
                }
            }
            if(in.read()!=-1)throw new IOException();
            c.calendar=false;commit(c);return c;
        }catch(Exception e){for(String id:staged)discard(id);clean(old);throw e;}
    }
}
