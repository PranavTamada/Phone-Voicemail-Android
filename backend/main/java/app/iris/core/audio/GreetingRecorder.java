package app.iris;

import android.media.*;
import app.iris.core.audio.PcmRates;
import app.iris.data.PcmFile;
import java.io.IOException;
import java.util.Arrays;

/** Records the owner's greeting from the microphone, only outside calls. */
final class GreetingRecorder {
    interface Listener {
        void level(long seconds,long left,float level);
        /** The item is null when nothing usable was recorded. */
        void finished(PcmFile.Item item,String note,float[] levels);
    }
    volatile boolean recording,paused,busy;
    /** The microphone is recording a greeting in this process. */
    static volatile boolean capturing;
    private final MailStore store;
    private final PrivatePlayback gate;
    private final Listener listener;
    GreetingRecorder(MailStore store,PrivatePlayback gate,Listener listener){
        this.store=store;
        this.gate=gate;
        this.listener=listener;
    }
    /** Seconds that fit on this phone, or 0 when recording is not possible. */
    int available(){
        int rate=PcmRates.select(true);
        if(rate==0)return 0;
        long space=store.context.getNoBackupFilesDir().getUsableSpace();
        return (int)Math.min(PcmRates.GREETING_SECONDS,PcmFile.remaining(space,rate));
    }
    void start(){
        paused=false;recording=true;busy=true;capturing=true;
        new Thread(this::captureAudio,"IrisCapture").start();
    }
    void stop(){recording=false;}
    private void captureAudio(){
        AudioRecord rec=null;
        PcmFile.Item item=null;
        float[] bars=new float[48];
        String status="Check microphone access and close other recorders";
        try{
            AudioManager manager=store.context.getSystemService(AudioManager.class);
            if(!manager.getActiveRecordingConfigurations().isEmpty())throw new IOException();
            for(int rate:PcmRates.candidates(true)){
                int min=PcmRates.minimum(rate,true);
                if(min<=0 || min>64000 || PcmRates.minimum(rate,false)<=0)continue;
                try{
                    rec=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,Math.max(4096,min*2));
                    if(rec.getState()==AudioRecord.STATE_INITIALIZED && rec.getSampleRate()==rate &&
                        rec.getAudioFormat()==AudioFormat.ENCODING_PCM_16BIT && rec.getChannelCount()==1)break;
                }catch(IllegalArgumentException unsupported){}
                if(rec!=null)rec.release();rec=null;
            }
            if(rec==null || !recording || !gate.safe())throw new IOException();
            int rate=rec.getSampleRate();
            status="Check free space and try again";
            try(PcmFile.Writer out=store.vault.create(rate)){
                short[] buf=new short[rate/50];
                status="Recording interrupted. Check microphone access";
                rec.startRecording();
                if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
                long next=0;
                boolean limited=false;
                try{
                    while(recording){
                        int count=rec.read(buf,0,buf.length);
                        AudioRecordingConfiguration cfg=rec.getActiveRecordingConfiguration();
                        if(count<=0 || cfg!=null && cfg.isClientSilenced() || !gate.safe())throw new IOException();
                        if(paused)continue;
                        out.append(buf,count);
                        if(out.frames()<next)continue;
                        next=out.frames()+rate/5;
                        int peak=0;
                        for(int j=0;j<count;j++)peak=Math.max(peak,Math.abs((int)buf[j]));
                        final float level=peak/32768f;
                        long sec=out.frames()/rate;
                        long left=Math.min(PcmRates.GREETING_SECONDS-sec,out.secondsLeft());
                        store.main.post(()->{if(recording)listener.level(sec,left,level);});
                        if(left<=0){limited=true;break;}
                    }
                }catch(PcmFile.LowSpace | PcmFile.Congested pressure){limited=true;}
                finally{Arrays.fill(buf,(short)0);rec.stop();}
                if(!gate.safe())throw new IOException();
                status="Record at least a quarter second of speech";
                if(out.frames()<rate/4)throw new IOException();
                status="Could not finish recording. Check free space";
                item=out.finish(out.frames());
                bars=store.vault.levels(item.id,48);
                boolean sound=false;for(float v:bars)if(v>0)sound=true;
                if(!sound){status="Silent recording. Check microphone access";throw new IOException();}
                status=limited?"Capacity reached · review saved portion":"Review greeting";
            }
        }catch(Exception failure){store.discard(item);item=null;}
        finally{if(rec!=null)rec.release();}
        recording=false;
        final PcmFile.Item audio=item;
        final String note=status;
        final float[] peaks=bars;
        store.main.post(()->{
            busy=false;capturing=false;
            listener.finished(audio,note,peaks);
        });
    }
}
