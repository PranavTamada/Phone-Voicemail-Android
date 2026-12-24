package app.iris;

import android.content.*;
import android.net.Uri;
import android.os.*;
import app.iris.core.audio.Wave;
import app.iris.data.*;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.Message;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * The private voicemail library. Serial transactions reload the latest committed snapshot,
 * including across Activity recreation. A screen extends this class and reacts to its events.
 */
abstract class MailStore {
    interface Change {void apply(Catalog c) throws Exception;}
    static final ThreadPoolExecutor IO=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new LinkedBlockingQueue<>(),
        r->new Thread(r,"IrisStore"));
    /** A greeting, a backup or a save is being written. Ending the process now would lose or cut it short. */
    static boolean writing(){return IO.getActiveCount()>0 || !IO.getQueue().isEmpty() || GreetingRecorder.capturing;}
    final Context context;
    final Handler main=new Handler(Looper.getMainLooper());
    Vault vault;
    Catalog data=new Catalog();
    boolean ready,failed,opening;
    volatile boolean resumed;
    long used,free;
    /** Damaged pending messages that were set aside. */
    int held;
    String warning="";
    MailStore(Context context){this.context=context;}

    /** The owner has passed the optional app lock. */
    abstract boolean unlocked();
    /** The screen is closing. Late results are dropped. */
    abstract boolean gone();
    abstract void notice(String message);
    abstract void opened();
    abstract void openFailed();
    abstract void reloadFailed();
    abstract void published(boolean redraw);
    /** Tells the owner why the library cannot be used yet. */
    abstract void unavailable();

    static Vault storage(Context context)throws Exception{
        File dir=new File(context.getNoBackupFilesDir(),"mail");
        File[] encrypted=dir.listFiles((parent,name)->name.endsWith(".iris") || name.endsWith(".pcm"));
        return new Vault(dir,DeviceKey.get(encrypted!=null && encrypted.length>0));
    }
    void open(){
        if(ready||opening)return;
        opening=true;failed=false;
        run(()->{
            vault=storage(context);vault.recover();
            Catalog c=vault.load();vault.clean(c);
            File[] scratch=context.getCacheDir().listFiles();
            if(scratch!=null)for(File file:scratch)
                if(file.getName().matches("iris-tts-.*[.]wav") && file.lastModified()<System.currentTimeMillis()-60000)file.delete();
            warning=LegacyMail.migrate(context,c,vault);
            if(c.expire(System.currentTimeMillis()))vault.commit(c);
            return snapshot(c);
        },c->{
            opening=false;ready=true;publish(c,true);
            opened();
        },()->{opening=false;failed=true;openFailed();});
    }
    void reload(){
        run(()->{
            Catalog c=vault.load();
            if(c.expire(System.currentTimeMillis()))vault.commit(c);
            return snapshot(c);
        },c->publish(c,true),()->{failed=true;ready=false;reloadFailed();});
    }
    Catalog snapshot(Catalog c){
        held=vault.quarantined();
        used=vault.bytes();free=context.getNoBackupFilesDir().getUsableSpace();return c;
    }
    void publish(Catalog c,boolean redraw){
        data=c;
        context.getSharedPreferences("iris",0).edit()
            .remove("declineToMail").apply();
        published(redraw);
    }
    boolean available(){
        if(ready && unlocked())return true;
        unavailable();
        return false;
    }
    <T> void run(Callable<T> job,Consumer<T> done,Runnable error){
        IO.execute(()->{
            try{
                T result=job.call();
                main.post(()->{
                    if(!gone())done.accept(result);
                    else if(result instanceof PcmFile.Item)discard((PcmFile.Item)result);
                    else if(result instanceof Closeable)IO.execute(()->{
                        try{((Closeable)result).close();}catch(IOException ignored){}
                    });
                });
            }catch(Exception | LinkageError | OutOfMemoryError e){
                main.post(()->{if(!gone())error.run();});
            }
        });
    }
    void update(Change edit,Runnable done){update(edit,true,done,()->notice("Could not save. Check storage and permissions."));}
    void update(Change edit,boolean redraw,Runnable done,Runnable error){
        if(!available())return;
        run(()->{
            Catalog c=vault.load();
            try{edit.apply(c);vault.commit(c);return snapshot(c);}
            catch(Exception e){vault.clean(vault.load());throw e;}
        },c->{publish(c,redraw);if(done!=null && resumed && unlocked())done.run();},error);
    }
    void message(String contact,String label,byte[] bytes,String id,Runnable done,Runnable error) {
        update(c->{
            if(c.messages.containsKey(id))throw new IOException();
            Message msg=new Message();msg.id=id;msg.contact=contact;msg.label=label;
            msg.duration=Wave.millis(bytes);msg.audio=vault.store(bytes);c.messages.put(id,msg);
        },true,done,error);
    }
    void discard(PcmFile.Item item){
        if(item!=null)IO.execute(()->{try{vault.discard(item.id);}catch(IOException ignored){}});
    }
    void importAudio(String contact,Uri uri,Runnable done){
        if(!available())return;
        notice("Reading audio…");
        run(()->new GreetingAudio().convert(context,vault,uri),audio->{
            if(!resumed||!unlocked()){discard(audio);return;}
            update(c->{
                Message msg=new Message();msg.contact="Unknown".equals(contact)?"":contact;msg.label="Imported audio";
                msg.duration=audio.millis;msg.audio=audio.id;c.messages.put(msg.id,msg);
            },true,done,()->{discard(audio);notice("Unable to store this recording");});
        },()->notice("Choose a supported local audio clip and check free space."));
    }
}
