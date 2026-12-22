package app.iris;

import android.telecom.Call;
import android.widget.LinearLayout;

/** Only Calls can claim an incoming call. Both builds keep normal call handling here. */
abstract class MailControl {
    final Calls calls;
    int revision;
    MailControl(Calls calls){this.calls=calls;}
    abstract String label(Call call);
    abstract void request(Phone phone,Call call,boolean explicitTap);
    void added(Call call){}
    void changed(){}
    void removed(Call call){}
    void normal(Call call){}
    void interrupted(){}
    void cancel(){}
    void shutdown(){cancel();}
    boolean owns(Call call){return false;}
    void ringing(Phone phone,LinearLayout panel){}
    void controls(Phone phone,LinearLayout panel){}
    void render(){
        revision++;
        // Starting or ending voicemail changes who may turn the screen off.
        calls.proximity.update();
        Phone screen=Calls.screen;
        if(screen!=null && Calls.service==calls && !screen.isFinishing())screen.refresh();
    }
}
