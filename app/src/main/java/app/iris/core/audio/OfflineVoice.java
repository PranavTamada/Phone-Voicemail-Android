package app.iris;

import android.net.Uri;
import android.os.*;
import android.speech.tts.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

/** Synthesize to a private scratch file. Never invoke speak() for a greeting. */
final class OfflineVoice {
    private final MailStore store;
    private TextToSpeech engine;
    private int sequence;
    private File scratch;
    final Handler timer=new Handler(Looper.getMainLooper());
    OfflineVoice(MailStore store){this.store=store;}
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
        File tmp=scratch;scratch=null;if(tmp!=null)MailStore.IO.execute(tmp::delete);
    }
    void fail(int request){
        if(request==sequence){stop();store.notice("Install an offline voice for your device language and retry.");}
    }
    void generate(String text,Consumer<app.iris.data.PcmFile.Item> done){
        stop();int request=sequence;
        store.notice("Preparing offline voice…");
        timer.postDelayed(()->fail(request),30000);
        engine=new TextToSpeech(store.context,status->timer.post(()->{
            if(sequence!=request)return;
            if(status!=TextToSpeech.SUCCESS || !select(engine)){fail(request);return;}
            store.run(()->File.createTempFile("iris-tts-",".wav",store.context.getCacheDir()),file->{
                if(request!=sequence){MailStore.IO.execute(file::delete);return;}
                scratch=file;
                engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    public void onStart(String id){}
                    public void onError(String id){timer.post(()->fail(request));}
                    public void onDone(String id){
                        store.run(()->new GreetingAudio().convert(store.context,store.vault,Uri.fromFile(file)),audio->{
                            if(request==sequence){stop();done.accept(audio);}else store.discard(audio);
                        },()->fail(request));
                    }
                });
                if(engine.synthesizeToFile(text,new Bundle(),file,"iris-voice")!=TextToSpeech.SUCCESS)fail(request);
            },()->fail(request));
        }));
    }
}
