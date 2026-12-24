package app.iris;

import android.Manifest;
import android.os.Build;
import android.widget.*;
import app.iris.domain.AutoAnswer;
import app.iris.domain.Catalog;
import java.util.*;

/** Screens that only the Device build has. */
final class VoicemailScreens {
    static final int PERMISSIONS=88;

    static void settings(Main m){TestPanel.show(m);}
    static void paused(Main m){TestPanel.pause(m);}
    static void opened(Main m){
        // The notification only opens this screen. Voicemail starts with a tap in Iris, never with an outside request.
        if(SessionNotice.FIX.equals(m.getIntent().getAction())){
            m.getIntent().setAction(null);StarterReceiver.done(m);
            if(!Voicemail.ready())StarterScreens.show(m);
        }else StarterScreens.resume(m);
        UsbTrial running=UsbTrial.live;
        if(running!=null){
            // Only a session that still needs the owner interrupts them.
            if(running.session.stage==SessionPermit.Stage.APPROVAL ||
                running.session.stage==SessionPermit.Stage.CHECKING && !running.resumed)TestPanel.show(m);
        }else if(m.prefs.getBoolean("voicemailSessionUsed",false))OffWatch.look(m);
    }
    /** Shown on the Voicemail page. Ready is claimed only after a live check. */
    static String state(android.content.Context c){
        return Voicemail.ready()?"Voicemail ready":KeepOn.wanted(c)?
            "Voicemail is off. Iris is trying to restart it.":"Voicemail is off.";
    }
    /** Every runtime permission voicemail needs that is still missing. The phone role grants only some. */
    static String[] permissions(Main m){
        List<String> missing=new ArrayList<>(Arrays.asList(Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,Manifest.permission.RECORD_AUDIO,Manifest.permission.CALL_PHONE));
        if(Build.VERSION.SDK_INT>=33)missing.add(Manifest.permission.POST_NOTIFICATIONS);
        missing.removeIf(name->m.checkSelfPermission(name)==android.content.pm.PackageManager.PERMISSION_GRANTED);
        return missing.toArray(new String[0]);
    }
    static String automaticState(Main m){
        if(!m.prefs.getBoolean("autoAnswer",false))return "Off";
        return "After "+AutoAnswer.delay(m.prefs.getInt("autoAnswerDelay",0))+" seconds";
    }
    static String setupNote(){
        return "Automatic voicemail is off until you turn it on.";
    }
    static void automatic(Main m){
        List<String> labels=new ArrayList<>();
        labels.add("Off · only Send to voicemail");
        for(int seconds:AutoAnswer.DELAYS)labels.add("Answer after "+seconds+" seconds"+
            (seconds==AutoAnswer.DEFAULT_DELAY?" · usual":""));
        m.sheet().setTitle("Automatic voicemail").setSingleChoiceItems(labels.toArray(new String[0]),
            !m.prefs.getBoolean("autoAnswer",false)?0:1+index(AutoAnswer.delay(m.prefs.getInt("autoAnswerDelay",0))),(d,i)->{
                android.content.SharedPreferences.Editor edit=m.prefs.edit().putBoolean("autoAnswer",i>0);
                if(i>0)edit.putInt("autoAnswerDelay",AutoAnswer.DELAYS[i-1]);
                edit.apply();d.dismiss();m.render();
            }).setNegativeButton("Cancel",null).show();
    }
    private static int index(int seconds){
        for(int i=0;i<AutoAnswer.DELAYS.length;i++)if(AutoAnswer.DELAYS[i]==seconds)return i;
        return 0;
    }
    /** Status, anything that stops voicemail, and the two controls, at the top of the Voicemail page. */
    static void card(Main m){
        LinearLayout card=m.box(false);m.pad(card,16,12);card.setBackground(m.glass(18));
        TextView state=line(m,card,state(m),16,m.V);
        state.setMinimumHeight(m.dp(48));state.setGravity(android.view.Gravity.CENTER_VERTICAL);
        m.click(state,()->settings(m));
        follow(m,state);
        if(!Voicemail.ready() && UsbTrial.live==null)button(m,card,"Turn on voicemail",()->StarterScreens.show(m));
        if(!m.isDialer()){
            line(m,card,"Iris Device is not the phone app, so voicemail cannot answer.",14,m.INK);
            button(m,card,"Choose phone app",m::setup);
        }else if(permissions(m).length>0){
            line(m,card,"Voicemail is missing a permission it needs.",14,m.INK);
            button(m,card,"Allow voicemail access",()->{
                String[] wanted=permissions(m);
                if(wanted.length>0)m.requestPermissions(wanted,PERMISSIONS);else m.render();
            });
        }
        if(m.mail.ready){
            Catalog c=m.mail.data;Catalog.Greeting usual=c.greetings.get(c.fallback);
            if(usual==null){
                line(m,card,"No default greeting. Nobody can be sent to voicemail until you choose one. "+
                    "Say in it that the caller will be recorded.",14,m.INK);
                button(m,card,c.greetings.isEmpty()?"Create a greeting":"Choose default greeting",c.greetings.isEmpty()?
                    m.mail.greetings::show:()->m.mail.greetings.choose(row->m.mail.greetings.setDefault(row.id)));
            }else if(!usual.accepts()){
                line(m,card,"The default greeting does not explain recording. No reply is recorded, and "+
                    "automatic voicemail will not answer with it.",14,m.INK);
                button(m,card,"Review greeting",()->m.mail.greetings.edit(usual.id));
            }else if(!usual.enabled)line(m,card,"The default greeting is turned off.",14,m.INK);
        }
        String automatic="Automatic voicemail · "+automaticState(m);
        if(m.prefs.getBoolean("autoAnswer",false) && m.prefs.getBoolean("privateLock",false))
            automatic+="\nPaused while app lock is on";
        line(m,card,automatic,14,m.SUB);
        LinearLayout row=m.box(true);
        m.add(row,wrapped(m,"Automatic voicemail",()->automatic(m)),0,-2,1);m.gap(row,8);
        m.add(row,wrapped(m,"Voicemail session",()->settings(m)),0,-2,1);
        m.put(card,row,-2);
        m.put(m.page,card,-2);m.gap(m.page,10);
    }
    /** A session can start or die while this page is open, so the line never keeps an old answer. */
    private static void follow(Main m,TextView state){
        Runnable check=new Runnable(){
            @Override public void run(){
                String now=state(m);
                if(!now.contentEquals(state.getText()))state.setText(now);
                state.postDelayed(this,1000);
            }
        };
        state.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(android.view.View v){v.removeCallbacks(check);check.run();}
            @Override public void onViewDetachedFromWindow(android.view.View v){v.removeCallbacks(check);}
        });
    }
    private static TextView line(Main m,LinearLayout card,String value,int size,int color){
        TextView row=m.text(value,size,color,false);row.setSingleLine(false);
        m.put(card,row,-2);m.gap(card,6);return row;
    }
    private static void button(Main m,LinearLayout card,String label,Runnable run){
        m.put(card,wrapped(m,label,run),-2);m.gap(card,6);
    }
    private static TextView wrapped(Main m,String label,Runnable run){
        TextView b=m.button(label,run);b.setSingleLine(false);b.setMinimumHeight(m.dp(48));
        return b;
    }
}
