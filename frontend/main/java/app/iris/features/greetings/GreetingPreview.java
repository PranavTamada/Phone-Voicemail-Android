package app.iris;

import android.app.AlertDialog;
import android.media.*;
import android.widget.*;
import app.iris.data.PcmFile;
import java.util.*;

/** Owner-selected local media only. Choosing an output here never changes the Telecom route. */
final class GreetingPreview implements PcmPlayer.Listener {
    final Main m;
    final String id;
    final long duration;
    final PcmPlayer player;
    final VoiceTrack seek;
    final TextView time,output,toggle,status;
    AudioDeviceInfo chosen;
    long position;
    boolean playing;
    static void show(Main m,String id){show(m,id,()->{});}
    static void show(Main m,String id,Runnable cleanup){
        m.mail.run(()->{
            try(PcmFile.Source src=m.mail.vault.source(id)){return src.millis();}
        },ms->{
            if(m.mail.playback.safe())new GreetingPreview(m,id,ms,cleanup);
            else{cleanup.run();m.toast("Unlock Iris and finish calls before preview");}
        },()->{cleanup.run();m.toast("Recording unavailable. Check Storage and privacy.");});
    }
    GreetingPreview(Main m,String id,long duration,Runnable cleanup){
        this.m=m;this.id=id;this.duration=duration;player=m.mail.playback.pcm;
        LinearLayout body=m.box(false);m.pad(body,18,12);
        seek=new VoiceTrack(m,id);seek.setMax(10000);seek.setContentDescription("Seek greeting");m.put(body,seek,72);
        time=m.center("",15,m.INK,false);m.put(body,time,48);
        output=m.button("Choose output",this::choose);output.setSingleLine(false);output.setMinimumHeight(m.dp(52));m.put(body,output,-2);
        m.gap(body,10);
        toggle=m.button("Play",this::toggle);m.put(body,toggle,52);
        status=m.text("",14,m.SUB,false);status.setSingleLine(false);m.put(body,status,-2);
        for(AudioDeviceInfo d:outputs())if(PrivatePlayback.privateDevice(d)){chosen=d;break;}
        if(chosen==null)for(AudioDeviceInfo d:outputs())if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){chosen=d;break;}
        refresh();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int n,boolean user){
                if(user){position=n*duration/s.getMax();refresh();if(!s.isPressed() && playing)play();}
            }
            public void onStopTrackingTouch(SeekBar s){if(playing)play();}
        });
        AlertDialog dialog=m.sheet().setTitle("Greeting preview").setView(m.scroll(body)).setNegativeButton("Done",null).show();
        dialog.setOnDismissListener(d->{if(playing)player.stop();cleanup.run();});
    }
    List<AudioDeviceInfo> outputs(){
        List<AudioDeviceInfo> list=new ArrayList<>();
        for(AudioDeviceInfo d:player.manager().getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if(d.isSink() && d.getId()>0 && PcmPlayer.allowed(d,true))list.add(d);
        return list;
    }
    String label(AudioDeviceInfo d){
        if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)return "Phone speaker";
        if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)return "Earpiece";
        return d.getProductName().toString();
    }
    void choose(){
        player.stop();
        List<AudioDeviceInfo> list=outputs();
        List<String> names=new ArrayList<>();
        for(AudioDeviceInfo d:list)names.add(label(d));
        m.mail.choose("Play greeting through",names,i->{chosen=list.get(i);status.setText("");refresh();});
    }
    void refresh(){
        time.setText(m.time(position/1000)+"  ·  "+m.time((duration-position+999)/1000)+" left");
        output.setText(chosen==null?"Choose output":"Output · "+label(chosen));
        toggle.setText(playing?"Pause":position>0?"Resume":"Play");
        seek.playing=playing;seek.invalidate();
    }
    void toggle(){if(playing)player.stop();else if(chosen==null)choose();else play();}
    void play(){
        player.stop();status.setText("Checking output…");
        playing=true;refresh();player.start(id,chosen,true,position,1,this);
    }
    public void started(){status.setText("Playing on "+label(chosen));}
    public void position(long ms,long total){
        if(seek.isPressed())return;
        position=ms;seek.setProgress((int)(ms*seek.getMax()/Math.max(1,total)));refresh();
    }
    public void stopped(boolean complete,String error){
        playing=false;
        if(complete){position=0;seek.setProgress(0);}
        status.setText(error.isEmpty()?(complete?"Finished":"Paused"):error);refresh();
    }
}
