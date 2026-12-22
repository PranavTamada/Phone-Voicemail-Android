package app.iris;

import android.net.Uri;
import android.os.Bundle;
import app.iris.data.PcmFile;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.*;
import java.util.*;
import java.util.function.Consumer;

final class GreetingLibrary {
    final LocalMail mail;
    final Main m;
    private String pendingName,pendingId;
    GreetingLibrary(LocalMail mail){this.mail=mail;m=mail.m;}
    void save(Bundle b){b.putString("clipName",pendingName);b.putString("clipId",pendingId);}
    void restore(Bundle b){pendingName=b.getString("clipName");pendingId=b.getString("clipId");}
    Greeting status(String name){
        String key=Rules.hash(name);
        for(Greeting g:mail.data.greetings.values())if(key.equals(g.legacy))return g;
        return null;
    }
    boolean hasStatus(String name){return status(name)!=null;}
    void unlink(String name){
        Greeting g=status(name);
        if(g!=null)mail.update(c->c.greetings.get(g.id).legacy="",()->m.toast("Recording kept in Personal greetings"));
    }
    void playStatus(String name){
        Greeting g=status(name);if(g!=null)mail.playback.preview(g.audio);
    }
    void recordStatus(String name){
        if(!mail.available())return;
        Greeting g=status(name);
        m.recorder.start(m,name,bytes->store(name,g==null?null:g.id,Rules.hash(name),bytes));
    }
    void show(){
        if(!mail.available())return;
        List<String> labels=new ArrayList<>(Arrays.asList("＋  New greeting","Schedules and assignments","What will they hear?"));
        List<Greeting> rows=new ArrayList<>(mail.data.greetings.values());
        for(Greeting g:rows)labels.add(summary(g));
        mail.choose("Personal greetings",labels,i->{
            if(i==0)m.field("Greeting name","","Choose a label only you will see.",64,n->source(n,null));
            else if(i==1)mail.rules.show();
            else if(i==2)mail.rules.preview("");
            else edit(rows.get(i-3).id);
        });
    }
    String summary(Greeting g){
        return g.name+"  ·  "+String.format(Locale.getDefault(),"%.1f s",g.duration/1000d)+
            (!g.enabled?"  ·  Off":g.id.equals(mail.data.fallback)?"  ·  Default":g.id.equals(mail.data.unknownGreeting)?"  ·  Unsaved callers":"");
    }
    void choose(Consumer<Greeting> done){
        List<Greeting> list=new ArrayList<>(mail.data.greetings.values());
        if(list.isEmpty()){m.toast("Create a greeting first");show();return;}
        List<String> labels=new ArrayList<>();for(Greeting g:list)labels.add(summary(g));
        mail.choose("Choose greeting",labels,i->done.accept(list.get(i)));
    }
    void source(String name,String id){
        mail.choose("Audio for "+name,Arrays.asList("Record greeting","Import local audio","Generate with offline voice"),i->{
            Consumer<PcmFile.Item> done=bytes->store(name,id,"",bytes);
            if(i==0)m.recorder.start(m,name,done);
            if(i==1){pendingName=name;pendingId=id;m.pick("audio/*",90);}
            if(i==2)m.field("Greeting text","","Uses an installed offline voice. Include a clear recording notice to accept replies.",1200,
                text->mail.voice.generate(text,done));
        });
    }
    void importFile(Uri uri){
        if(pendingName==null)return;
        String id=pendingId,name=pendingName;pendingName=pendingId=null;
        m.toast("Decoding greeting…");
        mail.run(()->new GreetingAudio().convert(m,mail.vault,uri),wav->store(name,id,"",wav),
            ()->m.toast("Check free space and choose a local audio file supported by Android."));
    }
    void store(String name,String id,String legacy,PcmFile.Item wav){
        if(!mail.available() || !mail.resumed){mail.discard(wav);return;}
        if(wav.millis>app.iris.core.audio.PcmRates.GREETING_SECONDS*1000){
            mail.discard(wav);m.toast("Too long for the call playback counter. Trim the original first.");return;
        }
        String target=id==null?Catalog.id():id;
        mail.update(c->{
            Greeting g=id==null?new Greeting():c.greetings.get(id);
            if(g==null)throw new java.io.IOException();
            g.id=target;g.name=name;
            if(!legacy.isEmpty())g.legacy=legacy;
            if(!mail.vault.verify(wav.id))throw new java.io.IOException();
            g.replace(wav.id,wav.millis);
            if(target.equals(c.fallback))c.fallback="";
            if(target.equals(c.unknownGreeting))c.unknownGreeting="";
            c.greetings.put(target,g);
        },true,()->edit(target),()->{mail.discard(wav);m.toast("Check for silence or low storage. The original is unchanged.");});
    }
    void change(Greeting g,Consumer<Greeting> change){
        mail.update(c->{Greeting copy=c.greetings.get(g.id);change.accept(copy);copy.modified=System.currentTimeMillis();},()->edit(g.id));
    }
    void setDefault(String key){
        mail.confirm("Neutral for every caller?","This greeting may play for any eligible caller, including unsaved numbers. Avoid names and private details.","Set default",
            ()->mail.update(c->{c.fallback=key;c.greetings.get(key).enabled=true;},this::show));
    }
    void edit(String key){
        Greeting g=mail.data.greetings.get(key);if(g==null)return;
        int linked=0;for(Rule r:mail.data.rules)if(key.equals(r.greeting))linked++;
        final int count=linked;
        String mode=g.accepts()?"Replies on · switch to greeting only":g.replies?"Review disclosure · replies paused":"Greeting only · allow replies";
        mail.choose(summary(g),Arrays.asList("Play greeting",mode,"Set as default","Assign or schedule","Activate temporarily",
            g.enabled?"Disable":"Enable","Rename","Trim","Replace audio","Duplicate","Delete · "+count+" linked rules",
            key.equals(mail.data.unknownGreeting)?"Use default for unsaved callers":"Set for unsaved callers","Export greeting as WAV"),i->{
            switch(i){
                case 0:mail.playback.preview(g.audio);break;
                case 1:
                    if(g.accepts())change(g,row->row.replies=false);
                    else m.sheet().setTitle("Can callers leave messages?")
                        .setMessage("Confirm the clip clearly explains that messages will be recorded and that you have the required consent. A single beep follows. Update the audio or use greeting only if unsure.")
                        .setPositiveButton("Confirmed",(d,k)->change(g,row->{row.replies=true;row.disclosed=true;}))
                        .setNegativeButton("Greeting only",(d,k)->change(g,row->row.replies=false)).show();
                    break;
                case 2:setDefault(key);break;
                case 3:mail.rules.edit(g,null,"");break;
                case 4:mail.number("Minutes active",30,1,43200,minutes->mail.confirm("Override for known contacts?",
                    "Applies to every identified, eligible caller across SIMs for "+minutes+" minutes. Unsaved callers keep the neutral default.","Activate",()->mail.update(c->{
                        Rule r=new Rule();r.greeting=key;r.since=System.currentTimeMillis();r.until=r.since+minutes*60000L;
                        c.rules.add(0,r);c.greetings.get(key).enabled=true;
                    },mail.rules::show)));break;
                case 5:change(g,row->row.enabled=!row.enabled);break;
                case 6:m.field("Greeting name",g.name,"Assignments stay linked.",64,n->change(g,row->row.name=n));break;
                case 7:trim(g);break;
                case 8:mail.confirm("Replace this clip?","Assignments stay linked. Review disclosure and neutral default again.","Choose audio",()->source(g.name,g.id));break;
                case 9:m.field("Copy name",g.name+" copy","The copy shares the original audio until edited.",64,n->mail.update(c->{
                    Greeting copy=new Greeting();copy.name=n;copy.audio=g.audio;copy.duration=g.duration;copy.replies=g.replies;copy.disclosed=g.disclosed;
                    c.greetings.put(copy.id,copy);
                },this::show));break;
                case 11:
                    if(key.equals(mail.data.unknownGreeting))mail.update(c->c.unknownGreeting="",this::show);
                    else mail.confirm("Use for unsaved callers?","Only use a greeting safe for strangers. Hidden numbers are excluded.",
                        "Set greeting",()->mail.update(c->{c.unknown=true;c.unknownGreeting=key;c.greetings.get(key).enabled=true;},this::show));
                    break;
                case 12:mail.confirm("Export this greeting?","The WAV copy will be unencrypted. Choose a private local folder.","Export",()->{
                    mail.settings.pending=g.audio;mail.settings.create(95,"audio/wav","Iris-greeting.wav");
                });break;
                case 10:mail.confirm("Delete "+g.name+"?","Removes "+count+" assignments and any default or status link. Saved messages stay intact.","Delete",
                    ()->mail.update(c->c.removeGreeting(g.id),this::show));break;
            }
        });
    }
    void trim(Greeting g){
        if(g.duration<2)return;
        mail.number("Start in milliseconds",0,0,(int)g.duration-1,from->
            mail.number("End in milliseconds",(int)g.duration,from+1,(int)g.duration,to->
                mail.confirm("Keep this portion?",from+" to "+to+" ms. Confirm disclosure and default again after trimming.","Trim",()->
                    mail.run(()->mail.vault.trim(g.audio,from,to),wav->store(g.name,g.id,"",wav),()->m.toast("Cannot trim this recording")))));
    }
}
