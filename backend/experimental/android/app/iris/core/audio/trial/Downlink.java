package app.iris.core.audio.trial;
import app.iris.core.audio.PcmRates;
import android.media.*;
import android.os.SystemClock;

final class Downlink implements Capture.Port {
    static final int DOWN=MediaRecorder.AudioSource.VOICE_DOWNLINK;
    static void check(int port,boolean source,int requested,int active,boolean silenced)throws Trial.Stop{
        Trial.require(port==AudioDeviceInfo.TYPE_TELEPHONY&&source,"rxWrongDevice");
        Trial.require(requested==DOWN&&active==DOWN,"rxWrongSource");
        Trial.require(!silenced,"rxSilenced");
    }
    private final Runner run;
    private AudioRecord rec;
    boolean released=true;
    // Format and minimum only. The recorder itself is constructed under the post-beep RX grant.
    private final int selected=PcmRates.select(false);
    public int rate(){return selected;}
    private final AudioFormat format=new AudioFormat.Builder().setSampleRate(selected)
        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
    private final int min=AudioRecord.getMinBufferSize(selected,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    Downlink(Runner runner){run=runner;}
    public long now(){return SystemClock.elapsedRealtime();}
    public void sleep(int ms)throws InterruptedException{Thread.sleep(ms);}
    public int route()throws Exception{
        run.guard();
        Trial.require(rec.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING,"rxInactive");
        AudioDeviceInfo p=rec.getRoutedDevice();
        AudioRecordingConfiguration cfg=rec.getActiveRecordingConfiguration();
        if(p==null||cfg==null)return 0;
        int kind=p.getType(),source=cfg.getAudioSource(),client=cfg.getClientAudioSource();
        boolean silent=cfg.isClientSilenced();
        check(kind,p.isSource(),client,source,silent);
        Trial.require(p.getId()>0,"rxDeviceUnknown");
        return p.getId();
    }
    // Allocate and validate without starting capture. The call is already active and muted.
    public void prepare()throws Exception{
        run.guard();

        run.trial.put("rxMinimum",min);Trial.require(min>0&&min<=64000,"rxFormat");
        released=false;
        rec=new AudioRecord.Builder().setAudioSource(DOWN)
                .setAudioFormat(format)
                .setBufferSizeInBytes(Math.max(8192,2*min)).build();
        Trial.require(rec.getState()==AudioRecord.STATE_INITIALIZED&&rec.getAudioSource()==DOWN&&
                rec.getSampleRate()==selected&&rec.getAudioFormat()==AudioFormat.ENCODING_PCM_16BIT && rec.getChannelCount()==1,"rxInit");
    }
    public void open()throws Exception{
        run.guard();
        Trial.require(rec!=null && rec.getRecordingState()==AudioRecord.RECORDSTATE_STOPPED,"rxNotReady");
        rec.startRecording();
    }
    public int read(short[] data,int length){
        return rec.read(data,0,length,AudioRecord.READ_NON_BLOCKING);
    }
    public void close(){
        AudioRecord prior=rec;rec=null;
        if(prior==null)return;
        try{if(prior.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)prior.stop();}
        finally{prior.release();released=true;}
    }
}
