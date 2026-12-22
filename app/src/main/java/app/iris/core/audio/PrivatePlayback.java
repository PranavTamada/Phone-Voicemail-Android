package app.iris;

import android.app.AlertDialog;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.function.Consumer;

/** Owner previews only. Start muted and verify the actual media endpoint before unmuting. */
final class PrivatePlayback {
    final Main m;
    private final Handler main=new Handler(Looper.getMainLooper());
    private AudioFocusRequest focus;
    private MediaPlayer active;
    private int epoch,route=-1;
    private Runnable reset;
    final PcmPlayer pcm;
    PrivatePlayback(Main owner){m=owner;pcm=new PcmPlayer(m);}
    static boolean privateDevice(AudioDeviceInfo d){
        if(d==null)return false;
        switch(d.getType()){
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_USB_HEADSET:case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:case AudioDeviceInfo.TYPE_HEARING_AID:return true;
            default:return false;
        }
    }
    static boolean earpiece(AudioDeviceInfo d){
        return d!=null && d.isSink() && d.getId()>0 && d.getType()==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
    }
    /** The earpiece plays as a voice stream. If Android ignores the request, that stream still avoids the loudspeaker. */
    static AudioAttributes attributes(AudioDeviceInfo output){
        int usage=earpiece(output)?AudioAttributes.USAGE_VOICE_COMMUNICATION:AudioAttributes.USAGE_MEDIA;
        return new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }
    private String earpieceFor="";
    AlertDialog listenDialog;
    /** Finds an output for one inbox message. The earpiece needs a choice for that message. Never the loudspeaker. */
    void output(String message,Consumer<AudioDeviceInfo> play){
        AudioManager manager=m.getSystemService(AudioManager.class);
        int headset=uniquePrivateId(manager);
        AudioDeviceInfo found=null,ear=null;
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            if(headset>0 && d.getId()==headset)found=d;
            if(earpiece(d))ear=d;
        }
        if(found!=null){play.accept(found);return;}
        if(ear==null){m.toast("Connect one private headset to listen.");return;}
        AudioDeviceInfo chosen=ear;
        if(message.equals(earpieceFor)){play.accept(chosen);return;}
        listenDialog=m.sheet().setTitle("Listen with the earpiece?")
            .setMessage("No single private headset is connected. Hold the phone to your ear like a call. Iris never plays messages on the loudspeaker.")
            .setNegativeButton("Cancel",null).setPositiveButton("Use earpiece",(d,i)->{
                earpieceFor=message;play.accept(chosen);
            }).show();
    }
    /** Leaving Iris ends the choice, so a later visit asks again. */
    void forget(){
        earpieceFor="";
        if(listenDialog!=null)listenDialog.dismiss();
        listenDialog=null;
    }
    static int uniquePrivateId(AudioManager manager){
        int id=-1;
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            if(!privateDevice(d) || !d.isSink())continue;
            if(id!=-1)return -1;
            id=d.getId();
        }
        return id;
    }
    boolean safe(){
        return m.mail.resumed && m.mail.lock.open && Calls.current==null &&
            !m.getSystemService(android.app.KeyguardManager.class).isDeviceLocked() &&
            m.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
    }
    void stop(){
        pcm.stop();epoch++;main.removeCallbacksAndMessages(null);
        MediaPlayer prior=active;active=null;
        if(prior!=null)prior.release();
        m.player=null;
        if(focus!=null){m.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);focus=null;}
        Runnable r=reset;reset=null;if(r!=null)r.run();
    }
    void failed(){stop();m.toast("Playback stopped. Check the headset or earpiece and try again.");}
    void preview(String id){stop();GreetingPreview.show(m,id);}
    void play(Uri source,AudioDeviceInfo selected,float speed,int seek,Consumer<MediaPlayer> started,Runnable clear){
        stop();
        if(!safe()){m.toast("Finish calls and unlock before playback");return;}
        AudioManager manager=m.getSystemService(AudioManager.class);
        if(selected==null || selected.getId()<=0 || !permitted(selected,selected.getId())){failed();return;}
        route=selected.getId();reset=clear;
        MediaPlayer p=active=new MediaPlayer();
        try{
            AudioAttributes attributes=attributes(selected);
            main.postDelayed(()->{if(p==active && m.player==null)failed();},8000);
            p.setAudioAttributes(attributes);p.setVolume(0,0);
            if(!p.setPreferredDevice(selected))throw new IOException();
            p.setOnErrorListener((mp,w,e)->{if(mp==active)failed();return true;});
            p.setOnCompletionListener(mp->{if(mp==active)stop();});
            p.addOnRoutingChangedListener(r->{
                try{if(p==active && p.isPlaying() && !verified(p))failed();}
                catch(RuntimeException lost){if(p==active)failed();}
            },main);
            p.setOnPreparedListener(mp->{
                if(mp!=active)return;
                try{
                    focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{
                            if(change<0 && p==active)stop();
                        },main).build();
                    if(!safe() || manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)throw new IOException();
                    p.start();
                    main.postDelayed(()->{
                        if(p!=active)return;
                        try{
                            if(!verified(p)){failed();return;}
                            p.pause();
                            p.setOnSeekCompleteListener(ready->{
                                if(p!=active)return;
                                p.setOnSeekCompleteListener(null);
                                try{
                                    p.setPlaybackParams(p.getPlaybackParams().setSpeed(speed));
                                    p.start();
                                    if(!verified(p)){failed();return;}
                                    p.setVolume(1,1);m.player=p;started.accept(p);watch(p);
                                }catch(RuntimeException e){failed();}
                            });
                            p.seekTo((long)p.getDuration()*seek/1000,MediaPlayer.SEEK_CLOSEST);
                        }catch(RuntimeException e){failed();}
                    },75);
                }catch(Exception e){failed();}
            });
            m.mail.run(()->m.getContentResolver().openAssetFileDescriptor(source,"r"),file->{
                try(android.content.res.AssetFileDescriptor fd=file){
                    if(active==p){p.setDataSource(fd);p.prepareAsync();}
                }catch(Exception e){if(p==active)failed();}
            },()->{if(p==active)failed();});
        }catch(Exception e){failed();}
    }
    private void watch(MediaPlayer p){
        if(active!=p)return;
        try{
            if(!verified(p)){failed();return;}
            main.postDelayed(()->watch(p),200);
        }catch(RuntimeException unavailable){failed();}
    }
    boolean verified(MediaPlayer p){
        AudioDeviceInfo device=p.getRoutedDevice();
        return safe() && device!=null && device.getId()==route && permitted(device,route);
    }
    /** The chosen earpiece, or the only private headset. */
    private boolean permitted(AudioDeviceInfo device,int id){
        return earpiece(device) || privateDevice(device) && uniquePrivateId(m.getSystemService(AudioManager.class))==id;
    }
}
