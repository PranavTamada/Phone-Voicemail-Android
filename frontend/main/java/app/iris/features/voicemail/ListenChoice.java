package app.iris;

import android.media.*;
import java.util.function.Consumer;

/**
 * Chooses where an inbox message plays. PrivatePlayback verifies the answer. The earpiece is the default and
 * needs no headset. Only the owner's Speaker button allows the loudspeaker, and Iris remembers it.
 */
final class ListenChoice extends PrivatePlayback {
    private static final String SPEAKER="listenSpeaker";
    private final Main m;
    /** Speaker was turned on during this visit, so it also wins over a connected headset. */
    private boolean pressed;
    ListenChoice(LocalMail mail){super(mail);m=mail.m;}
    boolean speaker(){return speaker(pick());}
    /** Called by the Speaker button and nothing else. */
    void speaker(boolean on){
        pressed=on;
        m.prefs.edit().putBoolean(SPEAKER,on).apply();
        if(!on)loud=false;
    }
    /** A headset connected later stays private, even when Speaker was on during an earlier visit. */
    private AudioDeviceInfo pick(){
        AudioManager manager=manager();
        int headset=uniquePrivateId(manager);
        AudioDeviceInfo found=null,ear=null,speaker=null;
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            if(headset>0 && d.getId()==headset)found=d;
            if(earpiece(d))ear=d;
            if(speaker(d))speaker=d;
        }
        if(speaker!=null && m.prefs.getBoolean(SPEAKER,false) && (pressed || found==null))return speaker;
        return found!=null?found:ear;
    }
    String where(){
        AudioDeviceInfo d=pick();
        return d==null?"Connect a headset or turn Speaker on":speaker(d)?"Plays aloud on the speaker":
            earpiece(d)?"Plays in the earpiece. Hold the phone to your ear":"Plays in your headset";
    }
    void output(Consumer<AudioDeviceInfo> play){
        AudioDeviceInfo chosen=pick();
        loud=speaker(chosen);
        if(chosen==null){m.toast("Connect a headset or turn Speaker on to listen.");return;}
        play.accept(chosen);
    }
    void leave(){pressed=false;loud=false;}
    void preview(String id){stop();GreetingPreview.show(m,id);}
}
