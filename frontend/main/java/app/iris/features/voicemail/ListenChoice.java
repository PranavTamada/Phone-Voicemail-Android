package app.iris;

import android.app.AlertDialog;
import android.media.*;
import java.util.function.Consumer;

/** Asks where to play an inbox message. PrivatePlayback verifies the answer. */
final class ListenChoice extends PrivatePlayback {
    private final Main m;
    ListenChoice(LocalMail mail){super(mail);m=mail.m;}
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
    void preview(String id){stop();GreetingPreview.show(m,id);}
}
