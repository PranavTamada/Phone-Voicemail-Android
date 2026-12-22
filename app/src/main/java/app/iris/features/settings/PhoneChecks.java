package app.iris;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.view.View;
import android.widget.*;
import app.iris.domain.Setup.Failure;
import java.time.Instant;

/** Owner-initiated checks only. Never opens a call, microphone or authorization session. */
final class PhoneChecks {
    private enum Action { CHECK, GREETING, PREVIEW, ROUTES, AVAILABILITY, COPY, HISTORY }
    private final Main m;
    private final Handler main=new Handler(Looper.getMainLooper());
    private AlertDialog dialog;
    private TextView status,check;
    private int generation;
    private boolean watching,busy;
    private final Runnable refresh=()->{if(visible() && !busy)run(Action.CHECK);};
    private final AudioDeviceCallback routes=new AudioDeviceCallback(){
        public void onAudioDevicesAdded(AudioDeviceInfo[] d){schedule();}
        public void onAudioDevicesRemoved(AudioDeviceInfo[] d){schedule();}
        private void schedule(){main.removeCallbacks(refresh);main.postDelayed(refresh,250);}
    };
    PhoneChecks(Main owner){m=owner;}
    static void failed(Context context,Failure failure){
        Context app=context.getApplicationContext();
        long when=System.currentTimeMillis();
        LocalMail.IO.execute(()->app.getSharedPreferences("iris-local-check",0).edit()
            .putString("stage",failure.name()).putLong("utc",when).apply());
    }
    static String localFailure(Context context){
        SharedPreferences p=context.getSharedPreferences("iris-local-check",0);
        Failure last=Failure.restore(p.getString("stage",""));
        return last==Failure.NONE?last.description:Instant.ofEpochMilli(p.getLong("utc",0))+" · "+last.description;
    }
    private boolean safe(){
        return m.mail.resumed && m.mail.lock.open && !m.isDestroyed() && !m.isFinishing() &&
            !m.getSystemService(KeyguardManager.class).isDeviceLocked() && Calls.current==null && !Voicemail.testing();
    }
    private boolean visible(){return dialog!=null && dialog.isShowing() && safe();}
    void pause(){
        generation++;busy=false;main.removeCallbacks(refresh);
        if(watching){
            m.getSystemService(AudioManager.class).unregisterAudioDeviceCallback(routes);
            watching=false;
        }
    }
    void resume(){
        if(!visible())return;
        if(!watching)try{
            m.getSystemService(AudioManager.class).registerAudioDeviceCallback(routes,main);
            watching=true;
        }catch(RuntimeException unavailable){/* Manual checks remain available. */}
        run(Action.CHECK);
    }
    private TextView button(LinearLayout body,String text,Runnable run){
        TextView b=m.button(text,()->{if(visible())run.run();});
        b.setSingleLine(false);b.setMinimumHeight(m.dp(52));m.gap(body,9);m.put(body,b,-2);return b;
    }
    void show(){
        if(!safe()){m.toast("Unlock Iris and finish calls or tests before checking.");return;}
        if(visible()){resume();return;}
        LinearLayout body=m.form();
        m.wrap(body,"These checks never place a call. Only a physical call can verify delivery and privacy.",15,m.SUB);
        status=m.text("",15,m.INK,false);status.setSingleLine(false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        m.gap(body,10);m.put(body,status,-2);
        check=button(body,"Check compatibility",()->run(Action.CHECK));
        button(body,"Check greeting",()->run(Action.GREETING));
        button(body,"Test greeting playback",()->run(Action.PREVIEW));
        button(body,"Inspect audio routes",()->run(Action.ROUTES));
        button(body,"Review authorization requirements",()->requirements(m));
        button(body,"Voicemail availability",()->run(Action.AVAILABILITY));
        button(body,"Review last failure",()->run(Action.HISTORY));
        button(body,"Advanced audio diagnostics",()->Capabilities.show(m));
        button(body,"Copy Diagnostics",()->run(Action.COPY));
        m.gap(body,10);m.wrap(body,"The copy includes the phone model, software version and check results. It excludes personal content.",14,m.SUB);
        dialog=m.sheet().setTitle("Phone diagnostics").setView(m.scroll(body)).setPositiveButton("Done",null).create();
        dialog.setOnDismissListener(d->{if(d==dialog){pause();dialog=null;status=check=null;}});
        dialog.show();resume();
    }
    private void run(Action action){
        if(!visible())return;
        int request=++generation;
        busy=true;check.setText("Checking…");
        if(action==Action.CHECK)status.setText("Reading this phone…");
        m.mail.run(()->Capabilities.inspect(m),c->{
            if(request!=generation || !visible())return;
            busy=false;check.setText("Check compatibility");
            status.setText(c.summary());
            switch(action){
                case PREVIEW:
                    if(c.defaultAudio!=null && m.mail.playback.safe()){m.mail.playback.preview(c.defaultAudio);return;}
                    if(c.defaultAudio!=null){m.toast("Finish calls and unlock before preview.");return;}
                    // Without a default, offer the library instead of playing a different clip.
                case GREETING:
                    if(!c.greetingOK)failed(m,Failure.GREETING);
                    m.sheet().setTitle("Default greeting").setMessage(c.defaultStatus+
                        (c.greetingOK?"\nAudio authenticated. Listen to verify the words and recording notice.":"")+
                        "\n\n"+c.recording)
                        .setPositiveButton("Done",null).setNeutralButton("Greetings",(d,i)->{
                            if(visible() && m.mail.available())m.mail.greetings.show();
                        }).show();
                    break;
                case ROUTES:detail("Audio routes",c.routes());break;
                case HISTORY:detail("Failure and cleanup",c.failures()+"\n\nPast results cannot authorize a call.");break;
                case AVAILABILITY:availability(c);break;
                case COPY:Capabilities.copy(m,c.report());break;
                default:break;
            }
        },()->{
            if(request!=generation || !visible())return;
            busy=false;check.setText("Check compatibility");failed(m,Failure.CHECK);
            status.setText("Check unavailable. Unlock Iris and retry. SIM voicemail cannot start.");
        });
    }

    private void detail(String title,String message){
        m.sheet().setTitle(title).setMessage(message).setPositiveButton("Done",null).show();
    }
    private void availability(Capabilities c){
        AlertDialog.Builder b=m.sheet().setTitle("Voicemail availability").setMessage(c.summary()+
            "\n\n"+c.recording+"\n\n"+c.authorization+"\n\nYour carrier handles unanswered calls according to its settings.")
            .setPositiveButton("Done",null);
        if(!c.dialer && c.roleOffered)b.setNeutralButton("Choose phone app",(d,i)->{
            if(visible())try{m.role();}catch(RuntimeException denied){m.toast("Phone app selection unavailable");}
        });
        else if(!c.greetingOK)b.setNeutralButton("Greetings",(d,i)->{
            if(visible() && m.mail.available())m.mail.greetings.show();
        });
        else if(!c.storage)b.setNeutralButton("Storage",(d,i)->{if(visible())m.mail.settings.storage();});
        b.show();
    }
    static void requirements(Main m){
        String advice="Ordinary calls and the offline library need no debugging or pairing. The phone role controls calls. "+
            "Microphone permission lets you record your own greeting outside calls.\n\n"+
            "Android protects sending a greeting into a SIM call and capturing only the caller. "+
            "Wireless pairing does not grant these capabilities to Iris.\n\n"+
            "Leave Developer Options and debugging off on a banking phone. Some financial apps may refuse access when they are enabled. "+
            "Iris never changes these settings or checks your banking apps.\n\n"+
            "Your library and preferences normally survive reboot. To revoke ordinary access, use Android’s default apps and app permissions. "+
            "Recheck here after a restart or permission change.";
        if(Voicemail.device())advice+="\n\nThe separate computer-prepared test requires developer access. "+
            "Use Cancel test session to stop setup. It expires and cannot resume after a reboot. Confirm cleanup before any new test.";
        m.sheet().setTitle("Authorization requirements").setMessage(advice).setPositiveButton("Done",null).show();
    }
}
