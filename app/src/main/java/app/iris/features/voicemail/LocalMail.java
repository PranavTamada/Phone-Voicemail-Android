package app.iris;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import app.iris.core.audio.Wave;
import app.iris.data.*;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.Message;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** Serial transactions reload the latest committed snapshot, including across Activity recreation. */
final class LocalMail {
    interface Change {void apply(Catalog c) throws Exception;}
    static final ExecutorService IO=Executors.newSingleThreadExecutor(r->new Thread(r,"IrisStore"));
    final Main m;
    final GreetingLibrary greetings;
    final RuleEditor rules;
    final InboxTools inbox;
    final MailSettings settings;
    final PrivatePlayback playback;
    final OfflineVoice voice;
    final AppLock lock;
    Vault vault;
    Catalog data=new Catalog();
    boolean ready,failed,opening;
    volatile boolean resumed;
    long used,free;
    /** Damaged pending messages that were set aside. */
    int held;
    String warning="";
    LocalMail(Main owner) {
        m=owner;greetings=new GreetingLibrary(this);rules=new RuleEditor(this);
        inbox=new InboxTools(this);settings=new MailSettings(this);
        playback=new PrivatePlayback(m);voice=new OfflineVoice(m);lock=new AppLock(m);
    }
    static Vault storage(Context context)throws Exception{
        File dir=new File(context.getNoBackupFilesDir(),"mail");
        File[] encrypted=dir.listFiles((parent,name)->name.endsWith(".iris") || name.endsWith(".pcm"));
        return new Vault(dir,DeviceKey.get(encrypted!=null && encrypted.length>0));
    }
    void open(){
        if(ready||opening)return;
        opening=true;failed=false;
        run(()->{
            vault=storage(m);vault.recover();
            Catalog c=vault.load();vault.clean(c);
            File[] scratch=m.getCacheDir().listFiles();
            if(scratch!=null)for(File file:scratch)
                if(file.getName().matches("iris-tts-.*[.]wav") && file.lastModified()<System.currentTimeMillis()-60000)file.delete();
            warning=LegacyMail.migrate(m,c,vault);
            if(c.expire(System.currentTimeMillis()))vault.commit(c);
            return snapshot(c);
        },c->{
            opening=false;ready=true;publish(c,true);
            lock.deliver();
        },()->{opening=false;failed=true;m.render();if(lock.open && resumed)lock.deliver();});
    }
    void reload(){
        run(()->{
            Catalog c=vault.load();
            if(c.expire(System.currentTimeMillis()))vault.commit(c);
            return snapshot(c);
        },c->publish(c,true),()->{failed=true;ready=false;m.render();});
    }
    Catalog snapshot(Catalog c){
        held=vault.quarantined();
        used=vault.bytes();free=m.getNoBackupFilesDir().getUsableSpace();return c;
    }
    void publish(Catalog c,boolean redraw){
        data=c;
        m.prefs.edit().putBoolean("declineToMail",Voicemail.device() && c.voicemailEnabled && c.declineToMail).apply();
        m.load();
        if(redraw && m.tab!=2)m.render();
        m.guide.changed();
    }
    boolean available(){
        if(ready && lock.open)return true;
        if(failed)m.sheet().setTitle("Private library unavailable").setMessage("Unlock the device and check available storage. Existing files have been kept.")
            .setNegativeButton("Close",null).setPositiveButton("Retry",(d,i)->open()).show();
        else m.toast("Opening private library…");
        return false;
    }
    <T> void run(Callable<T> job,Consumer<T> done,Runnable error){
        IO.execute(()->{
            try{
                T result=job.call();
                m.runOnUiThread(()->{
                    if(!m.isDestroyed()&&!m.isFinishing())done.accept(result);
                    else if(result instanceof PcmFile.Item)discard((PcmFile.Item)result);
                    else if(result instanceof Closeable)IO.execute(()->{
                        try{((Closeable)result).close();}catch(IOException ignored){}
                    });
                });
            }catch(Exception e){
                m.runOnUiThread(()->{if(!m.isDestroyed()&&!m.isFinishing())error.run();});
            }
        });
    }
    void update(Change edit,Runnable done){update(edit,true,done,()->m.toast("Could not save. Check storage and permissions."));}
    void update(Change edit,boolean redraw,Runnable done,Runnable error){
        if(!available())return;
        run(()->{
            Catalog c=vault.load();
            try{edit.apply(c);vault.commit(c);return snapshot(c);}
            catch(Exception e){vault.clean(vault.load());throw e;}
        },c->{publish(c,redraw);if(done!=null && resumed && lock.open)done.run();},error);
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
    void importAudio(String contact,Uri uri){
        if(!available())return;
        m.toast("Reading audio…");
        run(()->new GreetingAudio().convert(m,uri),audio->{
            if(!resumed||!lock.open){discard(audio);return;}
            update(c->{
                Message msg=new Message();msg.contact="Unknown".equals(contact)?"":contact;msg.label="Imported audio";
                msg.duration=audio.millis;msg.audio=audio.id;c.messages.put(msg.id,msg);
            },true,()->{m.filter=0;inbox.search="";m.open(0);},()->{discard(audio);m.toast("Unable to store this recording");});
        },()->m.toast("Choose a supported local audio clip and check free space."));
    }
    void choose(String title,List<String> labels,IntConsumer selected){
        if(labels.isEmpty()){m.toast("No choices available yet");return;}
        android.widget.ArrayAdapter<String> rows=new android.widget.ArrayAdapter<String>(m,android.R.layout.simple_list_item_1,labels){
            public android.view.View getView(int position,android.view.View recycled,android.view.ViewGroup parent){
                android.widget.TextView row=recycled instanceof android.widget.TextView?(android.widget.TextView)recycled:m.text("",16,m.INK,false);
                String label=getItem(position);row.setText(label);row.setSingleLine(false);
                row.setTextColor(label.startsWith("Delete") || label.startsWith("Move to recycle bin")?m.danger():m.INK);
                row.setMinimumHeight(m.dp(54));m.pad(row,20,12);
                return row;
            }
        };
        m.sheet().setTitle(title).setAdapter(rows,(d,i)->selected.accept(i)).setNegativeButton("Cancel",null).show();
    }
    void confirm(String title,String note,String action,Runnable yes){
        m.sheet().setTitle(title).setMessage(note).setNegativeButton("Cancel",null).setPositiveButton(action,(d,i)->yes.run()).show();
    }
    void number(String name,int current,int min,int max,IntConsumer set){
        m.field(name,""+current,"Enter "+min+" to "+max,10,value->{
            try{int n=Integer.parseInt(value);if(n>=min && n<=max){set.accept(n);return;}}catch(NumberFormatException ignored){}
            m.toast("Outside the allowed range");
        });
    }
    List<String> contacts(){
        List<String> ids=new ArrayList<>(m.ids());
        ids.sort(Comparator.comparing(m::name,String.CASE_INSENSITIVE_ORDER));return ids;
    }
    String person(String id){return id.isEmpty()?"Hidden or unknown":m.name(id)+" · "+id;}
    void onPause(){resumed=false;playback.stop();playback.forget();voice.stop();}
}
