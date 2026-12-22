package app.iris;

import android.net.Uri;
import android.os.*;
import android.speech.tts.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

/** Synthesize to a private scratch file. Never invoke speak() for a greeting. */
final class OfflineVoice {
    private final Main m;
    private TextToSpeech engine;
    private int sequence;
    private File scratch;
    final Handler timer=new Handler(Looper.getMainLooper());
    OfflineVoice(Main m){this.m=m;}
    static boolean select(TextToSpeech engine){
        try{
            Voice best=null;
            for(Voice v:engine.getVoices()){
                if(v.isNetworkConnectionRequired()||v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                if(v.getLocale().equals(Locale.getDefault())){best=v;break;}
                if(best==null && v.getLocale().getLanguage().equals(Locale.getDefault().getLanguage()))best=v;
            }
            return best!=null && engine.setVoice(best)==TextToSpeech.SUCCESS;
        }catch(Exception ex){return false;}
    }
    void stop(){
        sequence++;timer.removeCallbacksAndMessages(null);
        if(engine!=null){engine.shutdown();engine=null;}
        File tmp=scratch;scratch=null;if(tmp!=null)LocalMail.IO.execute(tmp::delete);
    }
    void fail(int request){
        if(request==sequence){stop();m.toast("Install an offline voice for your device language and retry.");}
    }
    void generate(String text,Consumer<app.iris.data.PcmFile.Item> done){
        stop();int request=sequence;
        m.toast("Preparing offline voice…");
        timer.postDelayed(()->fail(request),30000);
        engine=new TextToSpeech(m,status->m.runOnUiThread(()->{
            if(sequence!=request)return;
            if(status!=TextToSpeech.SUCCESS || !select(engine)){fail(request);return;}
            m.mail.run(()->File.createTempFile("iris-tts-",".wav",m.getCacheDir()),file->{
                if(request!=sequence){LocalMail.IO.execute(file::delete);return;}
                scratch=file;
                engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    public void onStart(String id){}
                    public void onError(String id){m.runOnUiThread(()->fail(request));}
                    public void onDone(String id){
                        m.mail.run(()->new GreetingAudio().convert(m,Uri.fromFile(file)),audio->{
                            if(request==sequence){stop();done.accept(audio);}else m.mail.discard(audio);
                        },()->fail(request));
                    }
                });
                if(engine.synthesizeToFile(text,new Bundle(),file,"iris-voice")!=TextToSpeech.SUCCESS)fail(request);
            },()->fail(request));
        }));
    }
}
