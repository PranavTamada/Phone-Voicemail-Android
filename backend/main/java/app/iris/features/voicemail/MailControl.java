package app.iris;

import android.telecom.Call;

/** Only Calls can claim an incoming call. Both builds keep normal call handling here. */
abstract class MailControl {
    /** What the call screen shows while voicemail owns a call. */
    interface Progress {
        String title();
        /** Elapsed milliseconds, or -1 when there is no timer. */
        long elapsed();
        /** Total milliseconds, or 0 when the length is open. */
        long total();
        boolean canTakeOver();
        boolean canSave();
        void takeOver();
        void saveNow();
    }
    final Calls calls;
    int revision;
    MailControl(Calls calls){this.calls=calls;}
    abstract String label(Call call);
    abstract void request(CallScreen screen,Call call,boolean explicitTap);
    void added(Call call){}
    void changed(){}
    void removed(Call call){}
    void normal(Call call){}
    /** True when voicemail held this call and has now given it to the owner's choice. */
    boolean ownerChose(Call call,boolean answering){return false;}
    void cancel(){}
    void shutdown(){cancel();}
    boolean owns(Call call){return false;}
    /** Extra text under the ringing buttons. Empty when there is nothing to say. */
    String note(){return "";}
    Progress progress(){return null;}
    void render(){
        revision++;
        // Starting or ending voicemail changes who may turn the screen off.
        calls.proximity.update();
        CallScreen screen=Calls.screen;
        if(screen!=null && Calls.service==calls && !screen.isFinishing())screen.refresh();
    }
}
