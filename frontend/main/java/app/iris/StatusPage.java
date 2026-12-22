package app.iris;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import java.util.*;
import java.io.*;
import java.time.*;
import java.util.function.*;
import org.json.*;

class StatusPage extends Base {
    Main m;
    Rules r;
    Recorder recorder=new Recorder();
    Handler clock=new Handler(Looper.getMainLooper());
    String audience="text";
    public void onCreate(Bundle b){
        super.onCreate(b);m=(Main)this;r=new Rules(this);
    }
    public void onResume(){
        super.onResume();
        if(m.tab==3||m.tab==5)m.render();
        clock.postDelayed(new Runnable(){public void run(){
            if(m.tab==3||m.mail.playback.player==null){
                String old=r.active+" "+r.end;r.resolve();
                if(!old.equals(r.active+" "+r.end))m.render();
            }
            clock.postDelayed(this,10000);
        }},10000);
    }
    public void onPause(){clock.removeCallbacksAndMessages(null);recorder.interrupt();super.onPause();}
    void changed(){r.save();m.render();}
    void choose(String title,List<String> items,Consumer<String> action){
        sheet().setTitle(title).setItems(items.toArray(new String[0]),(d,i)->action.accept(items.get(i))).show();
    }
    void select(String title,List<String> items,String current,Consumer<String> action){
        LinearLayout options=form();
        AlertDialog d=sheet().setTitle(title).setView(scroll(options)).setNegativeButton("Cancel",null).create();
        for(String item:items){
            boolean chosen=item.equals(current);
            LinearLayout row=box(true);row.setMinimumHeight(dp(51));pad(row,8,0);
            View mark=new View(this);
            android.graphics.drawable.GradientDrawable tile=bg(4,chosen?V:0);
            tile.setStroke(dp(1),chosen?V:SUB);mark.setBackground(tile);add(row,mark,16,16,0);gap(row,16);
            TextView label=text(item,16,chosen?V:INK,chosen);label.setSingleLine(false);add(row,label,0,-2,1);
            row.setSelected(chosen);row.setContentDescription(item);
            click(row,()->{d.dismiss();action.accept(item);});put(options,row,-2);
            if(chosen)fx.ready(mark,()->fx.pop(mark));
        }
        d.show();
    }
    void field(String title,String value,String note,int length,Consumer<String> done){
        boolean creating=title.equals("New status");
        LinearLayout form=form();EditText e=new EditText(this);e.setText(value);e.setMaxLines(7);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(length)});
        if(creating)e.setSingleLine();
        input(form,e,creating?"Status name":title,creating?"For example, In class":"Enter "+title.toLowerCase(Locale.ROOT));
        wrap(form,note,14,SUB);
        AlertDialog d=sheet().setTitle(creating?"Create status":"Edit details").setView(scroll(form)).setNegativeButton("Cancel",null)
            .setPositiveButton(creating?"Next":"Save",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String text=e.getText().toString().trim();
            if(text.isEmpty()){fx.nudge(e);e.setError("Enter a value");return;}
            if(creating&&(r.statuses.has(text)||text.equals("+  New status"))){fx.nudge(e);e.setError("Choose a different name");return;}
            d.dismiss();done.accept(text);
        });
    }
    void setStatus(){select("Choose status",Rules.keys(r.statuses),r.active,this::durationFor);}
    void durationFor(String s){
            String[] times={"30 minutes","1 hour","Until a time…","Until I switch back"};
            sheet().setTitle("Keep "+s+" active for").setItems(times,(d,i)->{
                if(i==2){pickTime("07:00",t->{
                    ZonedDateTime now=ZonedDateTime.now(r.zone()),then=now.with(LocalTime.parse(t));
                    if(!then.isAfter(now))then=then.plusDays(1);
                    activate(s,then.toInstant().toEpochMilli());
                });}else activate(s,i==3?0:System.currentTimeMillis()+(i+1)*1800000L);
            }).show();
    }
    void activate(String s,long until){
        prefs.edit().putLong("started",System.currentTimeMillis()).apply();Rules.put(r.cfg,"manual",s);Rules.put(r.cfg,"until",until);changed();
    }
    void pickTime(String value,Consumer<String> done){
        LocalTime t=LocalTime.parse(value);
        TimePickerDialog picker=new TimePickerDialog(this,ui.light?R.style.LightDialog:R.style.IrisDialog,
            (v,h,min)->done.accept(Rules.hm(h,min)),t.getHour(),t.getMinute(),android.text.format.DateFormat.is24HourFormat(this));
        picker.show();finishSheet(picker);
    }
    void slot(String old){
        pickTime(old==null?"09:00":old,t->select(t+"  ·  Every day",Rules.keys(r.statuses),r.schedule.optString(old==null?t:old),s->{
            Runnable go=()->{if(old!=null)r.schedule.remove(old);Rules.put(r.schedule,t,s);changed();};
            if(!t.equals(old)&&r.schedule.has(t))sheet().setMessage("Replace the existing switch at "+t+"?").setNegativeButton("Cancel",null).setPositiveButton("Replace",(a,b)->go.run()).show();
            else go.run();
        }));
    }
    void section(String label){gap(m.page,15);put(m.page,text(label,20,INK,true),42);}
    void item(String label,String note,Runnable action){
        LinearLayout row=box(true);LinearLayout col=box(false);
        TextView heading=label.matches("[0-9]+:.*")?mono(label,15,INK):text(label,16,INK,true);
        heading.setSingleLine(false);heading.setMinimumHeight(dp(27));put(col,heading,-2);
        if(note!=null){TextView t=text(note,13,SUB,false);t.setSingleLine(false);t.setMaxLines(3);put(col,t,-2);}
        add(row,col,0,-2,1);add(row,center("›",22,SUB,false),26,40,0);
        click(row,action);pad(row,0,7);row.setMinimumHeight(dp(note==null?50:64));put(m.page,row,-2);put(m.page,m.line(),1);
    }
    void wrap(LinearLayout box,String s,int size,int color){
        TextView txt=text(s,size,color,false);txt.setSingleLine(false);txt.setMaxLines(12);txt.setLineSpacing(dp(3),1);put(box,txt,-2);
    }
    String previousStatus;
    void statusPage(){
        r.resolve();String active=r.active;
        LinearLayout p=m.page;
        LinearLayout card=box(false);pad(card,20,18);
        LinearLayout tag=box(true);View dot=new View(this);dot.setBackground(bg(2,prefs.contains("tint."+r.active)?Aurora.color(prefs,r.active):ui.accent()));add(tag,dot,9,9,0);breathe(dot);gap(tag,9);
        add(tag,caption(r.manual()?"Manual status":r.cfg.optBoolean("enabled")?"Scheduled":"Current status"),0,26,1);
        View color=new View(this);color.setBackground(bg(6,ui.statusTone(prefs,active),ui.gleam));
        FrameLayout tint=new FrameLayout(this);tint.addView(color,new FrameLayout.LayoutParams(dp(27),dp(27),17));click(tint,()->((Pages)this).tints(active));tint.setContentDescription("Choose status colour");add(tag,tint,48,48,0);
        put(card,tag,48);TextView statusName=text(active,32,INK,true);statusName.setSingleLine(false);statusName.setMaxLines(2);statusName.setMinimumHeight(dp(50));put(card,statusName,-2);
        String before=previousStatus;previousStatus=active;
        boolean switched=!active.equals(before);
        if(switched&&fx.rich()){
            fx.appear(statusName,55,21);
            fx.ready(statusName,()->{
                if(before==null)return;
                TextView old=text(before,32,INK,true);
                old.measure(View.MeasureSpec.makeMeasureSpec(statusName.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(statusName.getHeight(),View.MeasureSpec.EXACTLY));
                old.layout(statusName.getLeft(),statusName.getTop(),statusName.getRight(),statusName.getBottom());
                card.getOverlay().add(old);
                fx.run(card,215,IrisMotion.OUT,t->{old.setAlpha(1-t);old.setTranslationY(-dp(19)*t);},()->card.getOverlay().remove(old));
            });
        }
        String from="";
        boolean twentyFour=android.text.format.DateFormat.is24HourFormat(this);
        java.time.format.DateTimeFormatter clockStyle=java.time.format.DateTimeFormatter.ofPattern(twentyFour?"HH:mm":"h:mm a",Locale.US);
        if(r.manual()&&prefs.getLong("started",0)>0)from=java.time.Instant.ofEpochMilli(prefs.getLong("started",0)).atZone(r.zone()).format(clockStyle);
        else if(!r.manual()&&r.cfg.optBoolean("enabled")&&r.schedule.length()>0){
            TreeSet<String> times=new TreeSet<>(Rules.keys(r.schedule));LocalTime now=LocalTime.now(r.zone());
            String prev=times.floor(Rules.hm(now.getHour(),now.getMinute()));
            from=LocalTime.parse(prev==null?times.last():prev).format(clockStyle);
        }
        String displayEnd=r.end.equals("later")?r.end:LocalTime.parse(r.end,java.time.format.DateTimeFormatter.ofPattern("h:mm a",Locale.US)).format(clockStyle);
        String range=r.end.equals("later")?(r.manual()?"Until switched back":"No scheduled switch"):(from.isEmpty()?"Until ":from+" – ")+displayEnd+" · "+r.zone().getId();
        TextView timing=mono(range,13,INK);timing.setSingleLine(false);put(card,timing,-2);if(switched)fx.appear(timing,123,13);
        if(!r.manual()&&r.cfg.optBoolean("enabled")&&r.schedule.length()>0){
            TreeSet<String> slots=new TreeSet<>(Rules.keys(r.schedule));LocalTime now=LocalTime.now(r.zone());
            String next=slots.higher(Rules.hm(now.getHour(),now.getMinute()));
            gap(card,6);wrap(card,"Next   ·   "+r.schedule.optString(next==null?slots.first():next),14,V);
        }
        gap(card,13);LinearLayout actions=box(true);actions.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        TextView change=button("Change",this::setStatus);styleButton(change,ui.hue,true);add(actions,change,-2,48,0);gap(actions,8);
        add(actions,button("Schedule",()->{View v=m.page.findViewWithTag("schedule");if(v!=null)((ScrollView)m.page.getParent()).smoothScrollTo(0,v.getTop());}),-2,48,0);
        put(card,actions,-2);if(r.manual())put(card,button("End manual status",()->activate("",0)),48);hero(p,card,-2);
        item("Personal greetings","Record, import or create an offline voice",m.mail.greetings::show);
        item("What will they hear?","Preview a caller, schedule and SIM",()->m.mail.rules.preview(""));
        section("Status preview");
        LinearLayout sample=box(false);sample.setBackground(glass(24));pad(sample,20,12);
        if(audience.startsWith("+")&&!r.people.has(audience))audience="text";
        String label=audience.equals("text")?"Known callers":audience;
        TextView group=text(label+"   ▾",15,DARK,true);click(group,()->{
            ArrayList<String> all=new ArrayList<>(Arrays.asList("Known callers","Family","Friends","Recruiters","Other","Unknown"));
            all.addAll(Rules.keys(r.people));select("Preview audience",all,label,g->{audience=g.equals("Known callers")?"text":g;m.render();});
        });put(sample,group,48);
        boolean own=useVoice(active,audience);
        put(sample,caption(own?"Recorded audio":"Generated speech"),28);
        wrap(sample,own?"Recording overrides default speech. Specific caller or group text takes priority.":"“"+r.greeting(audience)+"”",17,INK);
        gap(sample,8);wrap(sample,"Local preview only. Caller assignments stay unchanged.",13,SUB);
        gap(sample,13);LinearLayout tools=box(true);
        add(tools,button("Listen",()->listen(active)),0,43,1);gap(tools,8);
        if(!audience.equals("Unknown"))add(tools,button("Edit",()->editText(active,audience)),0,43,1);
        put(sample,tools,48);put(p,sample,-2);
        item("Record greeting",active,()->m.mail.greetings.recordStatus(active));
        item("Statuses & greetings",r.statuses.length()+" statuses  ·  Text, groups and voice",this::library);
        item("Caller rules",r.people.length()+" assigned  ·  Unknown callers stay private",this::callers);
        section("Daily schedule");p.getChildAt(p.getChildCount()-1).setTag("schedule");
        Switch sw=new Switch(this);sw.setText("Automatic switching");sw.setTextSize(15);sw.setTextColor(INK);
        sw.setChecked(r.cfg.optBoolean("enabled"));sw.setOnCheckedChangeListener((v,on)->{Rules.put(r.cfg,"enabled",on);changed();fx.result(on?"Schedule enabled":"Schedule paused",null);});put(p,sw,50);
        wrap(p,(sw.isChecked()?"On":"Off")+"  ·  "+r.zone().getId(),14,SUB);
        if(r.manual())wrap(p,"Your manual status takes priority until it ends.",14,SUB);
        else if(sw.isChecked()&&r.schedule.length()>0){
            LocalTime now=LocalTime.now(r.zone());TreeSet<String> sorted=new TreeSet<>(Rules.keys(r.schedule));
            String next=sorted.higher(Rules.hm(now.getHour(),now.getMinute()));
            wrap(p,"Next at "+displayEnd+"  ·  "+r.schedule.optString(next==null?sorted.first():next),14,V);
        }
        for(String t:new TreeSet<>(Rules.keys(r.schedule))){
            String display=LocalTime.parse(t).format(clockStyle);
            LinearLayout slotRow=box(true);add(slotRow,mono(android.text.format.DateFormat.is24HourFormat(this)?t:display,14,V),0,52,2);
            add(slotRow,text(r.schedule.optString(t),16,INK,false),0,52,3);
            add(slotRow,center("›",20,SUB,false),22,48,0);put(p,slotRow,52);put(p,m.line(),1);
            click(slotRow,()->choose(t,Arrays.asList("Edit","Remove"),s->{if(s.equals("Edit"))slot(t);else{r.schedule.remove(t);changed();}}));
        }
        gap(p,8);put(p,button("+  Add switch",()->slot(null)),48);
        section("Phone & voicemail");
        item("Name in greetings",r.cfg.optString("owner"),()->field("Your name",r.cfg.optString("owner"),"Used in {name}",80,s->{if(!s.isEmpty()){Rules.put(r.cfg,"owner",s);changed();}}));
        item("Incoming calls",m.isDialer()?"Iris is your phone app":"Set Iris as default phone app",this::phoneSetup);
        item("Voicemail controls","Greetings, recording and storage",m.mail.settings::show);
        gap(p,16);
    }
    void phoneSetup(){
        if(!m.isDialer()){m.setup();return;}
        ArrayList<String> list=new ArrayList<>(Arrays.asList("Call notifications","Default phone app"));
        if(Build.VERSION.SDK_INT>=34)list.add("Full-screen call alerts");
        choose("Iris handles calls",list,s->{
            if(s.startsWith("Call"))startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));
            else if(s.startsWith("Default"))startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            else if(s.startsWith("Full"))startActivity(new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT",android.net.Uri.parse("package:"+getPackageName())));
        });
    }
    void library(){
        ArrayList<String> list=Rules.keys(r.statuses);list.add(0,"+  New status");
        choose("Statuses & greetings",list,s->{
            if(s.equals("+  New status")){
                field("New status","","Give this status a unique name",64,n->{
                    if(n.isEmpty()||r.statuses.has(n)||n.equals("+  New status")){toast("Choose a different name");return;}
                    greetingEditor(n,"text",true);
                });return;
            }
            manage(s);
        });
    }
    void manage(String s){
        LinearLayout list=form();
        AlertDialog dialog=sheet().setTitle(s).setView(scroll(list)).setNegativeButton("Done",null).create();
        Consumer<String> dispatch=op->{
                dialog.dismiss();
                switch(op){
                    case "Activate":durationFor(s);break;
                    case "Colour":((Pages)this).tints(s);break;
                    case "Record greeting":m.mail.greetings.recordStatus(s);break;
                    case "Play recording":playVoice(s);break;
                    case "Remove recording":sheet().setMessage("Unlink the recording from "+s+"? It stays in Personal greetings.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,i)->{m.mail.greetings.unlink(s);}).show();break;
                    case "Delete status":
                        sheet().setMessage("Remove this status and scheduled switches? Audio stays in Personal greetings.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(a,b)->{
                            for(String t:Rules.keys(r.schedule))if(r.schedule.optString(t).equals(s))r.schedule.remove(t);
                            if(s.equals(r.cfg.optString("manual")))Rules.put(r.cfg,"manual","");
                            r.statuses.remove(s);changed();m.mail.greetings.unlink(s);
                        }).show();break;
                    default:editText(s,op.equals("Default text")?"text":op);
                }
        };
        group(list,"Duration");
        entry(list,"Activate","Choose duration",dispatch);
        group(list,"Generated speech");
        for(String key:new String[]{"Default text","Family","Friends","Recruiters","Other"})
            entry(list,key,key.equals("Default text")?"Edit":r.statuses.optJSONObject(s).has(key)?"Custom":"Default",dispatch);
        group(list,"Recorded greeting");
        entry(list,"Record greeting",m.mail.greetings.hasStatus(s)?"Replace":"",dispatch);
        if(m.mail.greetings.hasStatus(s)){entry(list,"Play recording","",dispatch);entry(list,"Remove recording","",dispatch);}
        group(list,"Appearance");entry(list,"Colour","",dispatch);
        if(!s.equals("Available")){gap(list,10);put(list,m.line(),1);entry(list,"Delete status","",dispatch);}
        dialog.show();
    }
    void group(LinearLayout l,String title){gap(l,6);put(l,caption(title),30);}
    void entry(LinearLayout list,String key,String note,Consumer<String> action){
        LinearLayout row=box(true);
        add(row,text(key,16,key.startsWith("Remove")||key.startsWith("Delete")?danger():INK,false),0,48,1);
        add(row,text(note.isEmpty()?"›":note,13,SUB,false),-2,48,0);
        click(row,()->action.accept(key));put(list,row,48);
    }
    void editText(String status,String key){greetingEditor(status,key,false);}
    void greetingEditor(String status,String key,boolean creating){
        boolean general=key.equals("text");
        JSONObject rule=creating?new JSONObject():r.statuses.optJSONObject(status);
        LinearLayout form=form();EditText e=new EditText(this);
        e.setMinLines(2);e.setMaxLines(5);e.setGravity(Gravity.START|Gravity.TOP);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        e.setText(rule.optString(key));e.setSelection(e.length());
        input(form,e,general?"Default greeting":"Greeting for "+key,"Hi, {name} is {status} until {until}.");
        LinearLayout chips=box(true);String[] vars={"{name}","{status}","{until}"};
        for(int i=0;i<3;i++){
            String variable=vars[i];
            TextView chip=button(new String[]{"Name","Status","End time"}[i],()->{
                int a=Math.max(0,e.getSelectionStart()),b=Math.max(0,e.getSelectionEnd());
                e.getText().replace(Math.min(a,b),Math.max(a,b),variable);e.requestFocus();
                if(fx.rich()){
                    View chipView=chips.getChildAt(Arrays.asList(vars).indexOf(variable));
                    TextView token=center(variable,13,V,true);token.setBackground(surface(14));
                    int[] start=new int[2],dest=new int[2];chipView.getLocationInWindow(start);form.getLocationInWindow(dest);
                    int x=start[0]-dest[0],y=start[1]-dest[1];
                    int w=chipView.getWidth(),h=dp(31);token.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(h,1073741824));
                    token.layout(x,y,x+w,y+h);form.getOverlay().add(token);
                    fx.run(form,310,IrisMotion.OUT,t->{token.setTranslationY(-dp(64)*t);token.setTranslationX((form.getWidth()*.5f-x-w*.5f)*t);
                        token.setAlpha(1-t);token.setScaleX(1-.28f*t);token.setScaleY(1-.28f*t);},()->form.getOverlay().remove(token));
                }
            });
            pad(chip,2,0);chip.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            add(chips,chip,0,48,1);
        }
        put(form,chips,48);gap(form,6);
        TextView preview=text("",15,INK,false);preview.setSingleLine(false);preview.setLineSpacing(dp(2),1);
        TextView source=text("",14,V,true);source.setSingleLine(false);
        TextView note=text("",13,SUB,false);note.setSingleLine(false);
        put(form,source,-2);gap(form,7);put(form,preview,-2);gap(form,7);put(form,note,-2);
        final boolean[] usesRecording={false};
        Runnable refresh=()->{
            String input=e.getText().toString().trim();
            boolean recorded=!creating&&m.mail.greetings.hasStatus(status)&&(general||(input.isEmpty()&&!rule.has(r.people.optString(key))));
            usesRecording[0]=recorded;source.setText(recorded?"Recorded audio takes priority":"Generated speech · Local preview");
            String fallback=rule.optString(r.people.optString(key),rule.optString("text"));
            String text=input.isEmpty()&&!general?fallback:input;
            preview.setText(text.replace("{name}",r.cfg.optString("owner")).replace("{status}",status)
                .replace("{until}",status.equals(r.active)?r.end:"later"));
            note.setText((recorded?"Shown as fallback text. ":"")+(general?"A recording overrides default text.":"Specific text overrides recordings. Clear to restore the fallback.")+" Preview uses the phone’s speech engine.");
        };
        e.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable value){refresh.run();}
        });refresh.run();
        AlertDialog dlg=sheet().setTitle(status).setView(scroll(form)).setNegativeButton("Cancel",null)
            .setNeutralButton("Listen",null).setPositiveButton("Save",null).show();
        dlg.getButton(-3).setOnClickListener(v->{
            if(usesRecording[0])playVoice(status);
            else if(preview.length()>0)speakPreview(preview.getText().toString());
            else {fx.nudge(e);e.setError("Enter a greeting first");}
        });
        dlg.getButton(-1).setOnClickListener(v->{
            String t=e.getText().toString().trim();
            if(t.isEmpty()&&general){fx.nudge(e);e.setError("Enter a default greeting");return;}
            if(t.isEmpty())rule.remove(key);else Rules.put(rule,key,t);
            if(creating)Rules.put(r.statuses,status,rule);
            dlg.dismiss();changed();if(creating)((Pages)this).tints(status);
        });
        dlg.setOnDismissListener(d->{m.stop();});
    }
    void callers(){
        ArrayList<String> list=new ArrayList<>(ids());list.sort(Comparator.comparing(this::name));
        ArrayList<String> labels=new ArrayList<>();labels.add("+  Add number");
        for(String id:list)labels.add(name(id)+"  ·  "+r.people.optString(Rules.number(id),"Private"));
        sheet().setTitle("Caller rules").setItems(labels.toArray(new String[0]),(d,i)->{
            if(i==0)field("Phone number","","Indian mobile or full international number",24,n->{
                String number=Rules.number(n);if(number.isEmpty()){toast("Invalid number");return;}
                Set<String> all=ids();all.add(number);prefs.edit().putStringSet("people",all).apply();caller(number);
            });else caller(list.get(i-1));
        }).show();
    }
    void caller(String id){
        String n=Rules.number(id);if(n.isEmpty()){toast("Use a full number with country code");return;}
        ArrayList<String> options=new ArrayList<>(Arrays.asList(Rules.GROUPS));
        if(r.people.has(n)){options.add("Personal greeting");options.add("Remove all rules");}
        select(n+" · "+r.people.optString(n,"Private"),options,r.people.optString(n),op->{
            if(op.equals("Personal greeting"))choose("Override for which status?",Rules.keys(r.statuses),s->editText(s,n));
            else{
                if(op.equals("Remove all rules")){
                    r.people.remove(n);for(String s:Rules.keys(r.statuses))r.statuses.optJSONObject(s).remove(n);audience="text";
                }else{Rules.put(r.people,n,op);audience=n;}
                changed();
            }
        });
    }
    boolean useVoice(String s,String key){
        JSONObject o=r.statuses.optJSONObject(s);
        return m.mail.greetings.hasStatus(s)&&!key.equals("Unknown")&&(key.equals("text")||(!o.has(key)&&!o.has(r.people.optString(key))));
    }
    void playVoice(String s){
        m.mail.greetings.playStatus(s);
    }
    void listen(String status){
        if(useVoice(status,audience)){playVoice(status);return;}
        speakPreview(r.greeting(audience));
    }
    void speakPreview(String message){m.mail.voice.generate(message,item->GreetingPreview.show(m,item.id,()->m.mail.discard(item)));}

}
