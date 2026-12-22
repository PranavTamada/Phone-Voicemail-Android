package app.iris;

import android.net.Uri;
import java.util.*;
import java.util.function.*;

/** The voicemail pages and their sheets. MailStore owns the data. */
final class LocalMail extends MailStore {
    final Main m;
    final GreetingLibrary greetings;
    final RuleEditor rules;
    final InboxTools inbox;
    final MailSettings settings;
    final ListenChoice playback;
    final OfflineVoice voice;
    final AppLock lock;
    LocalMail(Main owner) {
        super(owner);
        m=owner;greetings=new GreetingLibrary(this);rules=new RuleEditor(this);
        inbox=new InboxTools(this);settings=new MailSettings(this);
        playback=new ListenChoice(this);voice=new OfflineVoice(this);lock=new AppLock(m);
    }
    @Override boolean unlocked(){return lock.open;}
    @Override boolean gone(){return m.isDestroyed() || m.isFinishing();}
    @Override void notice(String message){m.toast(message);}
    @Override void opened(){lock.deliver();}
    @Override void openFailed(){
        m.render();
        if(lock.open && resumed)lock.deliver();
    }
    @Override void reloadFailed(){m.render();}
    @Override void published(boolean redraw){
        m.load();
        if(redraw && m.tab!=2)m.render();
        m.guide.changed();
    }
    @Override void unavailable(){
        if(failed)m.sheet().setTitle("Private library unavailable").setMessage("Unlock the device and check available storage. Existing files have been kept.")
            .setNegativeButton("Close",null).setPositiveButton("Retry",(d,i)->open()).show();
        else m.toast("Opening private library…");
    }
    void importAudio(String contact,Uri uri){
        importAudio(contact,uri,()->{m.filter=0;inbox.search="";m.open(0);});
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
