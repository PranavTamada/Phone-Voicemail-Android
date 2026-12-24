package app.iris;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import app.iris.domain.Catalog;
import app.iris.domain.Setup;
import java.util.*;

/** Launcher-only, interruptible setup. Only the page index and completion persist. */
final class PhoneSetup {
    static final String KEY="phoneSetupPage";
    static final int PERMISSIONS=96;
    private static final String[] TITLES={"Welcome to Iris","Set as default phone","Call permissions",
        "Device compatibility","Personalized greeting","","Your setup summary"};
    /** The Device build has four short steps. Its Voicemail page guides through the rest. */
    private static final boolean SHORT=Voicemail.device();
    private static int next(int step){return SHORT && step==2?6:Setup.next(step);}
    private static int back(int step){return SHORT && step==6?2:Setup.back(step);}
    private static int number(int step){return SHORT && step==6?4:Setup.number(step);}
    private final Main m;
    private AlertDialog dialog;
    private LinearLayout body;
    private ScrollView scroll;
    private int step,generation;
    private boolean observing,active;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable routesChanged=()->{if(showing() && (step==3 || step==6))render();};
    private final AudioDeviceCallback routes=new AudioDeviceCallback(){
        public void onAudioDevicesAdded(AudioDeviceInfo[] devices){schedule();}
        public void onAudioDevicesRemoved(AudioDeviceInfo[] devices){schedule();}
        private void schedule(){main.removeCallbacks(routesChanged);main.postDelayed(routesChanged,200);}
    };
    PhoneSetup(Main m){this.m=m;}
    boolean showing(){return dialog!=null && dialog.isShowing();}
    private boolean safe(){
        return m.mail.resumed && m.mail.lock.open && !m.isFinishing() && !m.isDestroyed() &&
            Calls.current==null && !Voicemail.testing();
    }
    void resume(){
        if(!safe())return;
        if(!active){
            Intent intent=m.getIntent();
            if(!Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_LAUNCHER))return;
            int saved=Setup.resume(m.prefs.getInt(KEY,0));
            if(saved<0 || saved>=TITLES.length)return;
            step=SHORT && saved>2?6:saved;active=true;
        }
        if(showing())render();else show();
    }
    void pause(){
        generation++;
        main.removeCallbacks(routesChanged);
        if(observing){
            m.getSystemService(AudioManager.class).unregisterAudioDeviceCallback(routes);
            observing=false;
        }
    }
    void open(){
        if(!safe()){m.toast("Finish calls and device tests before phone setup.");return;}
        step=0;active=true;show();
    }
    private void show(){
        if(!safe() || showing())return;
        body=m.form();scroll=m.scroll(body);
        dialog=m.sheet().setView(scroll).setPositiveButton("Next",null).setNegativeButton("Skip setup",null)
            .setNeutralButton("Back",null).create();
        dialog.setOnCancelListener(d->finish());
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{if(step==6)finish();else{step=next(step);render();}});
        dialog.getButton(-2).setOnClickListener(v->finish());
        dialog.getButton(-3).setOnClickListener(v->{if(step>0){step=back(step);render();}});
        render();
    }
    private void finish(){
        active=false;pause();m.prefs.edit().putInt(KEY,TITLES.length).apply();
        if(showing())dialog.dismiss();
    }
    private void action(String title,Runnable run){
        TextView b=m.button(title,()->{if(safe())run.run();});
        b.setSingleLine(false);b.setMinimumHeight(m.dp(52));m.gap(body,9);m.put(body,b,-2);
    }
    private void note(String value){m.gap(body,9);m.wrap(body,value,15,m.SUB);}
    void changed(){if(showing() && safe() && step==4)render();}
    private void render(){
        if(!safe() || !showing())return;
        int request=++generation;
        m.prefs.edit().putInt(KEY,step).apply();
        if(!observing){
            try{m.getSystemService(AudioManager.class).registerAudioDeviceCallback(routes,main);observing=true;}
            catch(RuntimeException unavailable){/* A new snapshot is also taken on resume. */}
        }
        body.removeAllViews();scroll.scrollTo(0,0);
        dialog.getButton(-1).setText(step==6?"Done":"Next");
        dialog.getButton(-3).setVisibility(step>0?View.VISIBLE:View.GONE);
        dialog.getButton(-2).setVisibility(step==6?View.GONE:View.VISIBLE);
        m.gap(body,14);m.put(body,m.mono("IRIS    /    "+number(step)+" OF "+number(6),12,m.V),24);
        ProgressBar progress=new ProgressBar(m,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(number(6));progress.setProgress(number(step));
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(m.V));
        m.put(body,progress,12);m.gap(body,12);
        TextView title=m.text(SHORT && step==6?"Calls are ready":TITLES[step],23,m.INK,true);title.setSingleLine(false);
        title.setAccessibilityHeading(true);m.put(body,title,-2);
        switch(step){
            case 0:
                if(SHORT){
                    note("First Iris becomes your phone app. That takes a minute and works without anything else.");
                    note("Voicemail comes after that. You can also leave it for later.");
                    break;
                }
                note("Keep personal greetings, schedules and your encrypted inbox on this phone. You can record and listen offline without making Iris your phone app.");
                note("Android restricts sending greetings and recording callers on SIM calls. Iris will check this phone without placing a call.");
                note("No computer, pairing or debugging is needed for calling or your library. Leave Developer Options off.");
                note("Skip any step. Return through Settings → Advanced → Phone setup.");
                break;
            case 1:
                if(m.isDialer())note("Iris already handles your calls.");
                else{
                    note("Choose Iris for incoming and outgoing calls. Android will ask you to confirm. Your existing phone app stays selected if you decline.");
                    action("Choose Iris as phone app",()->{try{m.role();}catch(RuntimeException denied){m.toast("Phone role unavailable");}});
                }
                break;
            case 2:
                String[] permissions=permissions();
                if(!m.isDialer())note("No calling permissions are needed to organize or preview greetings. You can set up calls later.");
                else if(permissions.length==0)note("The ordinary permissions for calling are in place. Check call alerts in your summary.");
                else{
                    note(Voicemail.device()?"Allow calls, call alerts, phone state, phone numbers and the microphone. Voicemail needs all of them.":
                        "Allow outgoing calls and call alerts for features you use. You can decline and continue.");
                    action("Review call permissions",()->{
                        String[] current=permissions();
                        if(current.length>0)m.requestPermissions(current,PERMISSIONS);else render();
                    });
                }
                note(Voicemail.device()?"Contacts and calendar access are optional.":
                    "Microphone access is requested when you choose to record a greeting. Contacts and calendar access are optional.");
                break;
            case 3:check(request);break;
            case 6:
                if(!SHORT){check(request);break;}
                note(m.isDialer()?"Drag the circle up to answer a call and down to decline.":"Iris is not your phone app yet. Go back to choose it.");
                note("Voicemail takes about seven more minutes. It needs a greeting, Wi-Fi or a hotspot, and Android's Developer options. "+
                    "Some banking apps refuse to open while those are on. Iris explains every step.");
                action("Set up voicemail",()->{finish();VoicemailScreens.setUp(m);});
                break;
            case 4:greetings();break;
        }
        m.gap(body,10);m.fx.appear(title,0,8);
    }
    private String[] permissions(){
        List<String> missing=new ArrayList<>();
        if(m.isDialer()){
            if(m.checkSelfPermission(Manifest.permission.CALL_PHONE)!=0)missing.add(Manifest.permission.CALL_PHONE);
            if(Build.VERSION.SDK_INT>=33 && m.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=0)
                missing.add(Manifest.permission.POST_NOTIFICATIONS);
            for(String name:VoicemailScreens.permissions(m))if(!missing.contains(name))missing.add(name);
        }
        return missing.toArray(new String[0]);
    }
    private void check(int request){
        TextView result=m.text("Checking this phone…",15,m.INK,false);result.setSingleLine(false);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        m.gap(body,12);m.put(body,result,-2);
        m.mail.run(()->Capabilities.inspect(m,m.mail),snapshot->{
            if(!safe() || request!=generation || !showing())return;
            String lead=step==6?(m.mail.ready?"Your offline library is ready.":"The private library needs attention.")+"\n\n":"";
            result.setText(lead+snapshot.summary());
        },()->{if(request==generation)result.setText("Checks unavailable. SIM voicemail cannot start. You can retry in Settings.");});
        if(step==3){
            note("No supported phone-only pairing can authorize SIM audio. Debugging can conflict with banking and UPI apps.");
            action("Review authorization requirements",()->PhoneChecks.requirements(m));
        }
        action("Phone diagnostics",m.checks::show);
        if(step==6)note(VoicemailScreens.setupNote()+" Your carrier’s handling of unanswered calls stays unchanged.");
    }
    private boolean library(){
        if(m.mail.ready)return true;
        note("The private library is unavailable. You can continue using the phone.");
        action("Retry opening the library",m.mail::open);return false;
    }
    private void greetings(){
        if(!library())return;
        Catalog c=m.mail.data;Catalog.Greeting g=c.greetings.get(c.fallback);
        note(g==null?"No default greeting. Choose one that strangers may hear.":"Default · "+g.name);
        note("Include a clear recording notice before accepting replies. Confirm the notice and consent in the greeting editor.");
        action("Record or import a greeting",()->m.field("Greeting name","","Only you see this label.",64,n->m.mail.greetings.source(n,null)));
        action("Voicemail preferences",m.mail.settings::show);
        if(!c.greetings.isEmpty()){
            action("Preview a greeting",()->m.mail.greetings.choose(row->m.mail.playback.preview(row.audio)));
            action("Set as default",()->m.mail.greetings.choose(row->m.mail.greetings.setDefault(row.id)));
            action("Greetings and disclosure",m.mail.greetings::show);
        }
    }
}
