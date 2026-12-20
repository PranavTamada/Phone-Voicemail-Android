package app.iris;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.provider.CallLog.Calls;
import android.net.Uri;
import android.widget.*;
import android.view.*;
import android.telephony.PhoneNumberUtils;
import java.util.*;
import java.io.*;
import java.nio.file.*;

final class PhoneTools {
    final Main m;
    PhoneTools(Main owner){m=owner;}
    static final String PUBLIC="__iris_public_announcement__";
    void greeting(){
        boolean enabled=m.r.cfg.optBoolean("greetingOnly");
        LinearLayout panel=m.form();
        m.wrap(panel,"Plays one recording to everyone, including unknown callers, then hangs up. Requires forwarding to an updated Iris server. A local preview never answers SIM calls.",15,m.INK);
        if(enabled)m.wrap(panel,m.prefs.getString("url","").isEmpty()?"Local only · no server paired":
            m.prefs.getBoolean("dirty",true)?"Not confirmed · previous settings may still apply":"Server confirmed greeting only",14,m.V);
        m.gap(panel,12);
        boolean saved=m.voice(PUBLIC).isFile();
        if(saved)m.put(panel,m.button("Preview recording",()->m.playVoice(PUBLIC)),48);
        AlertDialog d=m.sheet().setTitle("Greeting only").setView(m.scroll(panel)).setNegativeButton("Close",null).create();
        m.put(panel,m.button("Record greeting",()->{d.dismiss();m.recorder.start(m,PUBLIC);}),48);
        m.put(panel,m.button("Use saved greeting",()->{
            List<String> names=Rules.keys(m.r.statuses);names.removeIf(n->!m.voice(n).exists());
            if(names.isEmpty()){m.toast("No saved status recordings yet");return;}
            d.dismiss();m.choose("Copy a greeting",names,n->{
                try{Files.copy(m.voice(n).toPath(),m.voice(PUBLIC).toPath(),StandardCopyOption.REPLACE_EXISTING);m.voiceChanged(PUBLIC);greeting();}
                catch(IOException e){m.toast("Could not copy recording");}
            });
        }),48);
        m.put(panel,m.button("Import audio file",()->{
            d.dismiss();m.sheet().setTitle("Import announcement").setMessage("Choose a short WAV, MP3 or other supported audio clip up to 30 seconds. This replaces the current announcement.")
                .setNegativeButton("Cancel",null).setPositiveButton("Choose",(a,b)->m.pick("audio/*",90)).show();
        }),48);
        if(saved||enabled)m.put(panel,m.button(enabled?"Turn off greeting only":"Enable for all callers",()->{
            d.dismiss();Rules.put(m.r.cfg,"greetingOnly",!enabled);m.changed();
            m.toast(m.prefs.getString("url","").isEmpty()?"Saved locally. Pair a server to apply.":"Check server sync status to confirm.");
        }),48);
        d.show();
    }
    void importWave(Uri uri){
        new Thread(()->{
            try{
                byte[] data=new GreetingAudio().convert(m,uri);
                File f=File.createTempFile("greet",".wav",m.getFilesDir());
                Files.write(f.toPath(),data);
                Files.move(f.toPath(),m.voice(PUBLIC).toPath(),StandardCopyOption.REPLACE_EXISTING);
                m.runOnUiThread(()->{m.voiceChanged(PUBLIC);if(!m.isDestroyed())greeting();});
            }catch(Exception ex){m.runOnUiThread(()->m.toast("Choose a supported audio file, 0.25 to 30 seconds."));}
        },"IrisGreeting").start();
    }
    void settings(){
        String[] keys={"chooseSim","announce","quiet","bypass","silenceSpam","autoDnd","autoCar"};
        String[] labels={"Choose SIM before calling","Announce caller names aloud","Silence calls when status is busy","Let trusted repeat calls ring","Silence numbers marked as spam","Follow Android Do Not Disturb","Use Driving in Android car mode"};
        boolean[] states=new boolean[keys.length];
        for(int i=0;i<keys.length;i++)states[i]=m.prefs.getBoolean(keys[i],i==3);
        m.sheet().setTitle("Call preferences").setMultiChoiceItems(labels,states,(dialog,i,checked)->states[i]=checked).setNegativeButton("Cancel",null)
            .setNeutralButton("Details",(d,i)->m.sheet().setMessage("Quiet mode silences the ringer while your Iris status is not Available. Family or trusted contacts can ring again within three minutes. This does not override system Do Not Disturb. Spam labels stay on this phone. Manual statuses override car mode and Do Not Disturb, which override the schedule locally.")
            .setPositiveButton("Done",null).show()).setPositiveButton("Save",(d,i)->{
                SharedPreferences.Editor e=m.prefs.edit();
                for(int k=0;k<keys.length;k++)e.putBoolean(keys[k],states[k]);e.apply();
                if(states[0])m.directory.sim(null);
                m.r.resolve();m.render();
            }).show();
    }
    void history(){
        if(!m.isDialer()){m.setup();return;}
        if(!m.directory.permission(android.Manifest.permission.READ_CALL_LOG,82))return;
        new Thread(()->{
            ArrayList<String> names=new ArrayList<>(),numbers=new ArrayList<>(),kinds=new ArrayList<>();
            try(Cursor c=m.getContentResolver().query(Calls.CONTENT_URI,new String[]{Calls.NUMBER,Calls.CACHED_NAME,Calls.DATE,Calls.DURATION,Calls.TYPE,Calls.NUMBER_PRESENTATION},null,null,Calls.DATE+" DESC")){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()){
                    String raw=c.getInt(5)==1?c.getString(0):null;
                    String num=raw==null?"":raw;
                    String title=num.isEmpty()?"Private":c.getString(1);
                    if(title==null||title.isEmpty())title=num;
                    String kind;
                    switch(c.getInt(4)){
                        case Calls.MISSED_TYPE:kind="Missed";break;
                        case Calls.OUTGOING_TYPE:kind="Outgoing";break;
                        case Calls.INCOMING_TYPE:kind="Incoming";break;
                        case Calls.REJECTED_TYPE:kind="Declined";break;
                        case Calls.BLOCKED_TYPE:kind="Blocked";break;
                        default:kind="Other";
                    }
                    numbers.add(num);kinds.add(kind);
                    names.add(title+"\n"+kind+" · "+android.text.format.DateFormat.format("d MMM, h:mm a",c.getLong(2))+" · "+m.time(c.getInt(3)));
                }
            }catch(Exception e){m.runOnUiThread(()->m.toast("Unable to read Android call history"));return;}
            m.runOnUiThread(()->{
                if(m.isFinishing()||m.isDestroyed())return;
                String[] modes={"All","Missed","Incoming","Outgoing","Declined","Blocked"};
                m.directory.show("Phone history · "+names.size(),modes,index->{
                    ArrayList<String> show=new ArrayList<>(),ids=new ArrayList<>();
                    for(int k=0;k<names.size();k++)if(index==0||modes[index].equals(kinds.get(k))){show.add(names.get(k));ids.add(numbers.get(k));}
                    if(show.isEmpty()){m.toast("No matching calls");return;}
                    m.directory.show(modes[index]+" calls",show.toArray(new String[0]),k->{
                        String raw=ids.get(k);
                        if(Directory.key(raw).isEmpty()){m.toast("No callable number");return;}
                        m.tab=1;m.detail=m.lookup(raw);m.render();
                    });
                });
            });
        },"IrisHistory").start();
    }
    void suggest(LinearLayout area,EditText field){
        area.removeAllViews();String digits=field.getText().toString();
        if(!digits.matches("[0-9]{1,15}"))return;
        ArrayList<String> matches=new ArrayList<>();
        for(String id:m.ids()){
            String alpha=PhoneNumberUtils.convertKeypadLettersToDigits(m.name(id).toUpperCase(Locale.ROOT)).replaceAll("[^0-9]","");
            if(id.contains(digits)||alpha.contains(digits))matches.add(id);
        }
        matches.sort(Comparator.comparing(m::name,String.CASE_INSENSITIVE_ORDER));
        for(String id:matches.subList(0,Math.min(2,matches.size()))){
            LinearLayout row=m.box(true);m.add(row,m.text(m.name(id),15,m.INK,true),0,48,1);
            m.add(row,m.text(id,13,m.V,false),-2,48,0);
            m.click(row,()->{field.setText(id);field.setSelection(id.length());area.removeAllViews();});
            m.put(area,row,48);
        }
    }
}
