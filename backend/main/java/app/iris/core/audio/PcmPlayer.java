package app.iris;

import android.media.*;
import android.os.*;
import app.iris.core.audio.PcmRates;
import app.iris.data.PcmFile;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local playback only. No telecom output or microphone. One worker owns the track. */
final class PcmPlayer {
    interface Listener {
        void started();
        void position(long ms,long duration);
        void stopped(boolean completed,String error);
    }
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    final MailStore store;
    final PrivatePlayback gate;
    AudioManager manager(){return store.context.getSystemService(AudioManager.class);}
    final Handler main=new Handler(Looper.getMainLooper());
    private volatile Job active;
    static volatile String last="No local playback yet";
    PcmPlayer(MailStore store,PrivatePlayback gate){this.store=store;this.gate=gate;}
    boolean playing(){return active!=null;}
    void stop(){if(active!=null)active.end(false,"");}
    static boolean allowed(AudioDeviceInfo d,boolean speaker){
        // A greeting may use the loudspeaker. An inbox message only while the owner has Speaker on.
        return PrivatePlayback.privateDevice(d) || PrivatePlayback.earpiece(d) || speaker && d!=null &&
            d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
    }
    void start(String id,AudioDeviceInfo selected,boolean greeting,long startMs,float speed,Listener listener){
        gate.stop();
        Job job=new Job(id,selected,greeting,startMs,speed,listener);
        active=job;
        IO.execute(job);
    }
    private final class Job implements Runnable {
        final AudioManager manager=manager();
        final String id;
        final AudioDeviceInfo selected;
        final boolean greeting;
        final long startMs;
        final float speed;
        final Listener listener;
        final AudioAttributes attributes;
        final AudioFocusRequest focus;
        /** The owner's Speaker choice when this message started. */
        final boolean loud=gate.loud;
        AudioTrack track;
        volatile boolean routed;
        String problem="Could not open the encrypted audio. Verify recordings in Storage.";
        Job(String id,AudioDeviceInfo selected,boolean greeting,long startMs,float speed,Listener listener){
            this.id=id;this.selected=selected;this.greeting=greeting;this.startMs=startMs;this.speed=speed;this.listener=listener;
            // Greetings keep the media stream on every output.
            attributes=PrivatePlayback.attributes(greeting?null:selected);
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{
                    if(change<0)end(false,"Audio focus changed. Pause other media and resume.");
                },main).build();
        }
        void end(boolean completed,String error){
            if(active!=this)return;
            active=null;
            synchronized(this){
                if(track!=null)try{track.pause();track.flush();}catch(RuntimeException ignored){}
            }
            if(!error.isEmpty()){
                last=error;
                if(greeting)LocalFailures.save(store.context,app.iris.domain.Setup.Failure.PLAYBACK);
            }
            listener.stopped(completed,error);
        }
        boolean matches(AudioDeviceInfo actual){
            return actual!=null && actual.getId()==selected.getId() && actual.getType()==selected.getType() &&
                allowed(actual,greeting || loud && gate.loud) && actual.isSink();
        }
        boolean safe(){
            return active==this && gate.safe() && (greeting || PrivatePlayback.earpiece(selected) ||
                loud && gate.loud && PrivatePlayback.speaker(selected) ||
                PrivatePlayback.uniquePrivateId(manager)==selected.getId());
        }
        public void run(){
            byte[] buffer=new byte[8192],ahead={};
            boolean complete=false;
            try(PcmFile.Source src=store.vault.source(id)){
                problem="Unlock Iris and finish calls before playing audio.";
                if(active!=this)return;
                if(!gate.safe())throw new IllegalStateException();
                problem="Choose an available output and try again.";
                if(!allowed(selected,greeting || loud && gate.loud) || selected.getId()<=0 || !safe())throw new IllegalStateException();
                problem="Pause other media and open Iris to grant playback focus.";
                if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)throw new IllegalStateException();
                // A greeting is heard exactly as a caller hears it. Only messages are raised.
                app.iris.core.audio.Loudness level=greeting?null:app.iris.core.audio.Loudness.measure(src::read,src.frames,src.rate);
                if(level!=null)ahead=new byte[level.step*2];
                int whole=level==null?buffer.length:buffer.length/ahead.length*ahead.length;
                problem="This output cannot play the recording format. Try another output or normal speed.";
                int min=PcmRates.minimum(src.rate,false);
                if(min<=0 || min>262144)throw new IllegalStateException();
                AudioFormat format=new AudioFormat.Builder().setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setSampleRate(src.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
                synchronized(this){
                    if(active!=this)return;
                    track=new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min*2,src.rate/5)).build();
                }
                if(track.getState()!=AudioTrack.STATE_INITIALIZED || track.getSampleRate()!=src.rate)throw new IllegalStateException();
                if(speed!=1)track.setPlaybackParams(new PlaybackParams().allowDefaults().setSpeed(speed));
                problem="Android did not route media to this output. Select it in Media output, then retry.";
                // A rejected preference is harmless only if the actual output still matches.
                track.setPreferredDevice(selected);
                track.addOnRoutingChangedListener(r->{
                    if(active==this && routed && !matches(r.getRoutedDevice()))end(false,"Output changed. Select an output and resume.");
                },main);
                track.play();
                // Only zeros enter the track before Android confirms the actual media sink.
                int prime=track.getBufferSizeInFrames();
                long until=SystemClock.elapsedRealtime()+3000,queued=0;
                do{
                    if(!safe() || SystemClock.elapsedRealtime()>=until)throw new IllegalStateException();
                    int n=track.write(buffer,0,Math.min(buffer.length,src.rate/25),AudioTrack.WRITE_NON_BLOCKING);
                    if(n<0)throw new IllegalStateException();
                    queued+=n/2;Thread.sleep(10);
                }while(queued<prime || !matches(track.getRoutedDevice()));
                routed=true;
                last="Verified local output type "+selected.getType()+" · "+src.rate+" Hz PCM16";
                long start=Math.min(src.frames,startMs*src.rate/1000);
                if(start==src.frames)start=0;
                long at=start*2,lead=queued,played=0,prev=0,next=0,moved=SystemClock.elapsedRealtime();
                int off=0,size=0;
                main.post(()->{if(active==this)listener.started();});
                while(active==this){
                    problem="Call, lock or output change interrupted playback. Check the route and resume.";
                    if(!safe() || !matches(track.getRoutedDevice()))throw new IllegalStateException();
                    long now=SystemClock.elapsedRealtime(),head=Integer.toUnsignedLong(track.getPlaybackHeadPosition());
                    played+=(head-prev)&0xffffffffL;
                    if(head!=prev)moved=now;
                    prev=head;
                    problem="Playback stalled. Reconnect the output and try again.";
                    if(now-moved>4000 || played>queued)throw new IllegalStateException();
                    if(now>=next){
                        final long pos=(start+Math.max(0,played-lead))*1000/src.rate;
                        main.post(()->{if(active==this)listener.position(pos,src.millis());});
                        next=now+100;
                    }
                    if(at>=src.frames*2 && off==size){
                        if(played>=queued)break;
                        Thread.sleep(8);continue;
                    }
                    if(off==size){
                        problem="Audio authentication failed. Check the recording in Storage.";
                        size=src.read(at,buffer,0,whole);off=0;
                        if(size<=0)throw new IllegalStateException();
                        at+=size;
                        if(level!=null)level.apply(buffer,size,ahead,Math.max(0,src.read(at,ahead,0,ahead.length)));
                    }
                    problem="The selected output stopped. Check the route and resume.";
                    int n;
                    synchronized(this){
                        if(active!=this)return;
                        if(!matches(track.getRoutedDevice()))throw new IllegalStateException();
                        n=track.write(buffer,off,size-off,AudioTrack.WRITE_NON_BLOCKING);
                    }
                    if(n<0 || n%2!=0)throw new IllegalStateException();
                    if(n==0)Thread.sleep(6);
                    off+=n;queued+=n/2;
                }
                complete=true;
            }catch(Exception failed){complete=false;}
            finally{
                Arrays.fill(buffer,(byte)0);Arrays.fill(ahead,(byte)0);routed=false;
                synchronized(this){
                    if(track!=null){track.release();track=null;}
                }
                try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}
                boolean done=complete;
                main.post(()->end(done,done?"":problem));
            }
        }
    }
}
