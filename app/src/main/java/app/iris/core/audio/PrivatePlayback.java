package app.iris;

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
    void failed(){stop();m.toast("Playback stopped. Connect just one private headset and check audio access.");}
    void preview(String id){stop();GreetingPreview.show(m,id);}
    void play(Uri source,float speed,int seek,Consumer<MediaPlayer> started,Runnable clear){
        stop();
        if(!safe()){m.toast("Finish calls and unlock before playback");return;}
        AudioManager manager=m.getSystemService(AudioManager.class);
        AudioDeviceInfo selected=null;
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(privateDevice(d)){selected=d;break;}
        if(selected==null || selected.getId()<=0 || uniquePrivateId(manager)!=selected.getId()){failed();return;}
        route=selected.getId();reset=clear;
        MediaPlayer p=active=new MediaPlayer();
        try{
            AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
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
        return safe() && privateDevice(device) && device.getId()==route &&
            uniquePrivateId(m.getSystemService(AudioManager.class))==route;
    }
}
