package app.iris;

import android.app.*;
import android.hardware.biometrics.*;
import android.os.*;
import android.view.View;
import java.lang.ref.WeakReference;
import java.util.*;

final class AppLock {
    final Main m;
    volatile boolean open;
    boolean first;
    Runnable returned;
    CancellationSignal signal;
    final List<WeakReference<Dialog>> dialogs=new ArrayList<>();
    AppLock(Main m){this.m=m;}
    void track(Dialog d){dialogs.removeIf(ref->ref.get()==null);dialogs.add(new WeakReference<>(d));}
    boolean enabled(){return m.prefs.getBoolean("privateLock",false);}
    void cover(){
        if(!enabled())return;
        open=false;m.stage.setVisibility(View.INVISIBLE);
        for(WeakReference<Dialog> ref:new ArrayList<>(dialogs)){
            Dialog dialog=ref.get();if(dialog!=null && dialog.isShowing())dialog.dismiss();
        }
        dialogs.clear();
    }
    void destroy(){if(signal!=null)signal.cancel();returned=null;}
    void resume(){
        if(!enabled() || open){unlock();return;}
        if(signal!=null)return;
        signal=new CancellationSignal();
        try{
            BiometricPrompt prompt=new BiometricPrompt.Builder(m).setTitle("Unlock Iris")
                .setDeviceCredentialAllowed(true).build();
            prompt.authenticate(signal,m.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){
                    signal=null;if(!m.isDestroyed() && !m.isFinishing())unlock();
                }
                public void onAuthenticationError(int code,CharSequence message){
                    signal=null;if(!m.isDestroyed())m.finish();
                }
            });
        }catch(Exception e){signal=null;m.finish();}
    }
    void unlock(){
        open=true;m.stage.setVisibility(View.VISIBLE);
        if(!m.mail.ready && !m.mail.failed)m.mail.open();
        else if(m.mail.ready)m.mail.reload();
        deliver();
    }
    void deliver(){
        if(!open || !m.mail.resumed)return;
        if(!m.mail.ready){if(m.mail.failed){m.guide.resume();VoicemailScreens.opened(m);}return;}
        if(first){
            first=false;String action=m.getIntent().getAction();
            if(MissedCalls.ACTION.equals(action))new Replies(m).show();
            if(android.content.Intent.ACTION_SEND.equals(action))m.incomingAudio();
        }
        m.guide.resume();
        if(returned!=null){Runnable work=returned;returned=null;work.run();}
        VoicemailScreens.opened(m);
    }
}
