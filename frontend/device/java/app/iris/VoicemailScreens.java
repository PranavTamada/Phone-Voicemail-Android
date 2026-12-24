package app.iris;

import android.Manifest;
import android.os.Build;
import android.widget.*;
import app.iris.domain.AnswerTimes;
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
            // A permission or the phone app role comes back with one answer. The waiting watcher does the rest.
            if(!DeviceChecks.blocked(m).isEmpty())need(m).fix.run();
            else if(!Voicemail.ready())StarterScreens.show(m);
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
    /** Android stops asking after two refusals. Then only its own settings page can allow it. */
    static void answered(Main m){
        String[] left=permissions(m);
        for(String name:left)if(!m.shouldShowRequestPermissionRationale(name)){
            m.sheet().setTitle("Iris still needs permission").setMessage("Android does not ask again. Open App info, tap Permissions and allow Phone, Microphone and Notifications.")
                .setPositiveButton("Open App info",(d,w)->m.startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+m.getPackageName()))))
                .setNegativeButton("Not now",null).show();
            break;
        }
        m.render();
    }
    static String automaticState(Main m){
        return "After "+AutoAnswer.delay(m.prefs.getInt("autoAnswerDelay",0))+" seconds";
    }
    static String setupNote(){
        return "Automatic voicemail is off until you turn it on.";
    }
    static void automatic(Main m){
        List<String> labels=new ArrayList<>();
        for(int seconds:AutoAnswer.DELAYS)labels.add("After "+seconds+" seconds"+
            (seconds==AutoAnswer.DEFAULT_DELAY?" · usual":""));
        m.sheet().setTitle("When nobody answers").setSingleChoiceItems(labels.toArray(new String[0]),
            index(AutoAnswer.delay(m.prefs.getInt("autoAnswerDelay",0))),(d,i)->{
                m.prefs.edit().putInt("autoAnswerDelay",AutoAnswer.DELAYS[i]).apply();d.dismiss();m.render();
            }).setNegativeButton("Cancel",null).show();
    }
    private static int index(int seconds){
        for(int i=0;i<AutoAnswer.DELAYS.length;i++)if(AutoAnswer.DELAYS[i]==seconds)return i;
        return 0;
    }
    /** The first thing that keeps voicemail from working, in plain words, with the one button that fixes it. */
    static final class Need {
        final String text,button;final Runnable fix;
        Need(String text,String button,Runnable fix){this.text=text;this.button=button;this.fix=fix;}
    }
    static Need need(Main m){
        if(!m.isDialer())return new Need("Iris is not your phone app.","Choose Iris as phone app",m::setup);
        if(permissions(m).length>0)return new Need("Iris needs your permission.","Allow",()->{
            String[] wanted=permissions(m);
            if(wanted.length>0)m.requestPermissions(wanted,PERMISSIONS);else m.render();
        });
        if(!m.mail.ready)return m.mail.failed?new Need("Your messages could not be opened.","Try again",m.mail::available):
            new Need("Opening your messages…",null,()->{});
        Catalog c=m.mail.data;Catalog.Greeting usual=c.greetings.get(c.fallback);
        if(usual==null)return c.greetings.isEmpty()?new Need("There is no greeting yet.","Record a greeting",m.mail.greetings::compose):
            new Need("No greeting is chosen.","Choose a greeting",()->m.mail.greetings.choose(row->m.mail.greetings.setDefault(row.id)));
        if(!usual.enabled)return new Need("Your greeting is turned off.","Turn it on",()->m.mail.update(x->x.greetings.get(usual.id).enabled=true,m::render));
        if(!usual.accepts())return new Need("Your greeting must say that you record messages.","Open greeting",()->m.mail.greetings.edit(usual.id));
        if(!Voicemail.ready())return KeepOn.wanted(m)?new Need("Voicemail stopped. Iris is starting it again.","Turn on now",()->StarterScreens.show(m)):
            new Need("Voicemail is not started.","Turn on voicemail",()->StarterScreens.show(m));
        if(m.prefs.getBoolean("privateLock",false))return new Need("App lock is on. Iris cannot answer by itself while it is.","Open app lock",m.mail.settings::storage);
        return null;
    }
    private static boolean wanted(Main m){
        return AnswerPlan.wanted(m.prefs) && (!m.mail.ready || m.mail.data.voicemailEnabled);
    }
    /** What the page says beside the switch. It says On only when nothing is missing. */
    static String summary(Main m){
        Need need=need(m);
        if(!wanted(m))return need==null?"Off. Calls keep ringing. You can still drag a call to voicemail.":"Off. Calls keep ringing.";
        if(need!=null)return "Not working yet. "+need.text;
        return AnswerPlan.now(m.prefs)?"On. Iris answers when you don't.":"On. Waiting for the times you chose.";
    }
    /** From the first steps: the same as turning the switch on. */
    static void setUp(Main m){m.open(0);turn(m,true);}
    private static void turn(Main m,boolean on){
        AnswerPlan.turn(m.prefs,on);
        Need need=on?need(m):null;
        if(on && m.mail.ready && !m.mail.data.voicemailEnabled)m.mail.update(c->c.voicemailEnabled=true,m::render);
        else m.render();
        if(need!=null)need.fix.run();
    }
    static void card(Main m){
        LinearLayout card=m.box(false);m.pad(card,16,12);card.setBackground(m.glass(18));
        fill(m,card);
        m.put(m.page,card,-2);m.gap(m.page,14);
    }
    private static void fill(Main m,LinearLayout card){
        card.removeAllViews();
        Need need=need(m);boolean on=wanted(m) && need==null;
        LinearLayout top=m.box(true);top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout words=m.box(false);
        m.put(words,m.lines(m.text("Answer for me",20,m.INK,true)),-2);
        TextView state=m.lines(m.text(summary(m),15,on?m.V:m.INK,false));
        state.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        m.put(words,state,-2);
        m.add(top,words,0,-2,1);m.gap(top,12);
        Switch toggle=new Switch(m);toggle.setChecked(on);toggle.setContentDescription("Answer for me");
        toggle.setMinimumWidth(m.dp(64));toggle.setMinimumHeight(m.dp(56));
        toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(on?m.V:m.SUB));
        toggle.setTrackTintList(android.content.res.ColorStateList.valueOf(Aurora.alpha(on?m.V:m.SUB,120)));
        // The switch always shows what is true. A tap says what the owner wants.
        toggle.setOnClickListener(v->{toggle.setChecked(on);turn(m,!on);});
        m.add(top,toggle,-2,56,0);m.put(card,top,-2);m.gap(card,8);
        if(need!=null && need.button!=null && wanted(m)){
            TextView fix=m.lines(m.button(need.button,need.fix));m.styleButton(fix,m.ui.hue,true);fix.setTextSize(16);
            fix.setMinimumHeight(m.dp(52));m.put(card,fix,-2);m.gap(card,8);
        }
        if(m.mail.ready){
            Catalog c=m.mail.data;Catalog.Greeting usual=c.greetings.get(c.fallback);
            row(m,card,"Greeting",usual==null?c.greetings.isEmpty()?"Record one":"Choose one":usual.name,
                c.greetings.isEmpty()?m.mail.greetings::compose:m.mail.greetings::show);
            row(m,card,"When",when(m),()->chooseWhen(m));
            row(m,card,"Who",c.unknown?"Everyone":"Only contacts",()->chooseWho(m));
        }
        follow(m,card,signature(m));
    }
    private static String signature(Main m){return summary(m)+wanted(m)+when(m);}
    private static void row(Main m,LinearLayout card,String label,String value,Runnable run){
        m.put(card,m.line(),1);
        LinearLayout row=m.box(true);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setMinimumHeight(m.dp(56));m.pad(row,2,6);
        m.add(row,m.lines(m.text(label,16,m.INK,true)),0,-2,2);
        TextView now=m.lines(m.text(value,16,m.V,false));now.setGravity(android.view.Gravity.END);m.add(row,now,0,-2,3);
        android.view.View arrow=m.icon("Chevron",m.SUB);arrow.setImportantForAccessibility(2);m.add(row,arrow,26,32,0);
        row.setContentDescription(label+", "+value);m.click(row,run);m.put(card,row,-2);
    }
    private static String clock(Main m,int minute){
        java.util.Calendar at=java.util.Calendar.getInstance();at.set(java.util.Calendar.HOUR_OF_DAY,minute/60);at.set(java.util.Calendar.MINUTE,minute%60);
        return android.text.format.DateFormat.getTimeFormat(m).format(at.getTime());
    }
    static final String[] DAYS={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
    static String when(Main m){
        AnswerTimes t=AnswerPlan.times(m.prefs);
        if(t.weekly){
            List<String> names=new ArrayList<>();
            for(int i=0;i<7;i++)if((t.days&1<<i)!=0)names.add(DAYS[i].substring(0,3));
            return (t.days==AnswerTimes.EVERY_DAY?"Every day":t.days==31?"Mon to Fri":android.text.TextUtils.join(", ",names))+
                (t.start==t.end?"":" "+clock(m,t.start)+" to "+clock(m,t.end));
        }
        return t.until==0 || t.over(System.currentTimeMillis())?"Always":
            "Until "+android.text.format.DateFormat.getTimeFormat(m).format(new java.util.Date(t.until));
    }
    /** Choosing a time also turns voicemail on, because nobody picks one to leave it off. */
    private static void set(Main m,AnswerTimes times){AnswerPlan.save(m.prefs,times);turn(m,true);}
    static void chooseWhen(Main m){
        AnswerTimes t=AnswerPlan.times(m.prefs);
        m.mail.choose("When should Iris answer?",Arrays.asList("Always","For 1 hour","Until a time","Every week"),i->{
            long now=System.currentTimeMillis();
            java.time.LocalTime clock=java.time.LocalTime.now();
            if(i==0)set(m,AnswerTimes.always());
            if(i==1)set(m,AnswerTimes.limited(now,now+3600000L));
            if(i==2)time(m,"Until",(clock.getHour()+2)%24*60,minute->{
                java.time.ZonedDateTime from=java.time.ZonedDateTime.now();
                set(m,AnswerTimes.limited(from.toInstant().toEpochMilli(),AnswerTimes.next(minute,from)));
            });
            if(i==3)week(m,t.weekly?t:AnswerTimes.weekly(31,9*60,17*60));
        });
    }
    private static void time(Main m,String title,int minute,java.util.function.IntConsumer done){
        android.app.TimePickerDialog picker=new android.app.TimePickerDialog(m,m.ui.light?android.R.style.Theme_DeviceDefault_Light_Dialog_Alert:
            android.R.style.Theme_DeviceDefault_Dialog_Alert,(v,h,min)->done.accept(h*60+min),minute/60,minute%60,
            android.text.format.DateFormat.is24HourFormat(m));
        picker.setTitle(title);picker.show();
    }
    private static void week(Main m,AnswerTimes from){
        int[] now={from.days,from.start,from.end};
        LinearLayout form=m.form();
        for(int i=0;i<7;i++){
            int bit=1<<i;CheckBox day=new CheckBox(m);day.setText(DAYS[i]);day.setTextSize(17);day.setTextColor(m.INK);
            day.setMinimumHeight(m.dp(48));day.setChecked((now[0]&bit)!=0);
            day.setOnCheckedChangeListener((v,on)->now[0]=on?now[0]|bit:now[0]&~bit);m.put(form,day,-2);
        }
        for(int i=1;i<3;i++){
            int which=i;String label=i==1?"From ":"To ";
            TextView at=m.button(label+clock(m,now[i]),()->{});at.setTextSize(16);
            m.click(at,()->time(m,label.trim(),now[which],minute->{now[which]=minute;at.setText(label+clock(m,minute));}));
            m.put(form,at,52);
        }
        m.wrap(form,"The same time twice means the whole day. A night such as 22:00 to 07:00 ends on the next day.",14,m.SUB);
        android.app.AlertDialog sheet=m.sheet().setTitle("Every week").setView(m.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).show();
        sheet.getButton(-1).setOnClickListener(v->{
            if(now[0]==0){m.toast("Choose a day");return;}
            sheet.dismiss();set(m,AnswerTimes.weekly(now[0],now[1],now[2]));
        });
    }
    static void chooseWho(Main m){
        m.sheet().setTitle("Who gets voicemail?").setSingleChoiceItems(new String[]{"Everyone, also numbers I have not saved","Only my contacts"},
            m.mail.data.unknown?0:1,(d,i)->{d.dismiss();m.mail.update(c->c.unknown=i==0,m::render);})
            .setNegativeButton("Cancel",null).show();
    }
    /** A session can start or die while this page is open, so the card never keeps an old answer. */
    private static void follow(Main m,LinearLayout card,String shown){
        android.view.View anchor=card.getChildAt(0);
        Runnable check=new Runnable(){
            @Override public void run(){
                if(!signature(m).equals(shown)){fill(m,card);return;}
                anchor.postDelayed(this,1000);
            }
        };
        anchor.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(android.view.View v){v.removeCallbacks(check);v.postDelayed(check,1000);}
            @Override public void onViewDetachedFromWindow(android.view.View v){v.removeCallbacks(check);}
        });
        if(anchor.isAttachedToWindow())anchor.postDelayed(check,1000);
    }
}
