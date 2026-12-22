package app.iris.core.audio.trial;

import android.media.*;
import android.os.SystemClock;

/** No media track or speaker fallback. Validate the telephony route before speech. */
final class Handset implements Trial.Port {
    final AudioManager audio;
    final Runner session;
    AudioDeviceInfo sink, current;
    AudioTrack track;
    boolean released=true;
    Handset(AudioManager a,Runner s){audio=a;session=s;}
    public long now(){return SystemClock.elapsedRealtime();}
    public void sleep(int ms)throws InterruptedException{Thread.sleep(ms);}
    public void guard()throws Exception{session.guard();}
    public int target(){
        sink=null;
        for(AudioDeviceInfo a:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if(a.getType()==AudioDeviceInfo.TYPE_TELEPHONY && a.isSink()){
                if(sink!=null)return -1;
                sink=a;
            }
        return sink==null?-1:sink.getId();
    }
    public int minimum(){
        return AudioTrack.getMinBufferSize(Trial.HZ,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
    }
    public void open(int bytes)throws Exception{
        released=false;
        track=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(Trial.HZ)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(bytes).setTransferMode(AudioTrack.MODE_STREAM).build();
        Trial.require(track.getState()==AudioTrack.STATE_INITIALIZED && track.getSampleRate()==Trial.HZ && track.getChannelCount()==1 && track.getAudioFormat()==AudioFormat.ENCODING_PCM_16BIT,"trackInit");
    }
    public int frames(){return track.getBufferSizeInFrames();}
    public int resize(int limit){
        // Request an effective fill limit inside the existing AudioTrack.
        // The engine always rereads the actual size Android chose.
        int effective=track.setBufferSizeInFrames(limit);
        if(android.os.Build.VERSION.SDK_INT>=31 && effective>0 && track.getPlayState()==AudioTrack.PLAYSTATE_STOPPED &&
                track.getStartThresholdInFrames()>effective)track.setStartThresholdInFrames(effective);
        return effective;
    }
    public boolean prefer(){return track.setPreferredDevice(sink);}
    public int write(short[] b,int pos,int n){return !session.stopped()?track.write(b,pos,n,AudioTrack.WRITE_NON_BLOCKING):-3;}
    public void play(){track.play();}
    public boolean playing(){return track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING;}
    public int routeType(){current=track.getRoutedDevice();return current==null?-1:current.getType();}
    public int routeId(){return current==null?-1:current.getId();}
    public int head(){return track.getPlaybackHeadPosition();}
    public int underruns(){return track.getUnderrunCount();}
    public void close(boolean abort){
        AudioTrack a=track; track=null;
        if(a==null)return;
        try{
            if(abort && a.getPlayState()==AudioTrack.PLAYSTATE_PLAYING){
                a.pause(); a.flush();
            }
        } finally {a.release();released=true;}
    }
}
