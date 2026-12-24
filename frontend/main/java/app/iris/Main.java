package app.iris;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;

import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;

import android.telecom.TelecomManager;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class Main extends Pages {
    final PhoneTools tools=new PhoneTools(this);
    final Directory directory=new Directory(this);
    final ContactImport importer=new ContactImport(this);
    final PhoneSetup guide=new PhoneSetup(this);
    final PhoneChecks checks=new PhoneChecks(this);
    final LocalMail mail=new LocalMail(this);
    final DeviceInbox carrier=new DeviceInbox(this);
    protected void onStart(){
        super.onStart();away.removeCallbacks(free);carrier.start();importer.start();
        if(freed<0)return;
        int place=freed;freed=-1;
        // Drawing replaces the first child. Without this it would be the tab bar.
        root.addView(new View(this),0);render();
        View back=root.getChildAt(0);
        back.post(()->back.scrollTo(0,place));
    }
    protected void onStop(){mail.lock.cover();importer.stop();carrier.stop();portraits.refresh();away.removeCallbacks(free);away.postDelayed(free,60000);super.onStop();}
    public void onResume(){
        super.onResume();
        Screens.front=true;
        mail.resumed=true;mail.lock.resume();checks.resume();
        if(!carrier.registered)carrier.opened();
    }
    ArrayList<InboxItem> messages=new ArrayList<>();
    InboxItem selected;
    int tab,filter;
    String editing,dial="";
    LinearLayout page;
    TextView unreadLabel;
    View selectedDot;
    void markPlayed(InboxItem m){
        if(m.local!=null)mail.inbox.flag(m,true,true);else prefs.edit().putBoolean("read"+m.key,true).apply();
        if(selectedDot!=null){
            View dot=selectedDot;fx.run(dot,220,IrisMotion.OUT,t->{dot.setAlpha(1-t);dot.setScaleX(1-t);dot.setScaleY(1-t);},()->dot.setVisibility(View.INVISIBLE));
        }
        int count=0;
        for(InboxItem item:messages)if(!item.key.equals(m.key)&&!read(item)&&mail.inbox.matches(item))count++;
        unreadLabel.setText(count==0?"Unread":"Unread  "+count);
    }
    Handler handler=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle state){
        super.onCreate(state);
        Faults.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        mail.lock.cover();
        if(state!=null){
            mail.settings.pending=state.getString("pending");
            mail.greetings.restore(state);
            mail.inbox.search=state.getString("search","");
        }
        mail.run(()->{
            Set<String> names=new HashSet<>();
            String[] files=getFilesDir().list();
            if(files!=null)for(String f:files)if(f.startsWith("p"))names.add(f);
            return names;
        },names->{photos.addAll(names);if(!names.isEmpty()&&tab!=2)render();},()->{});
        if(state!=null){editing=state.getString("editing");filter=state.getInt("filter");tab=state.getInt("tab");prior=state.getInt("prior");detail=state.getString("detail");dial=state.getString("dial","");}
        else if("app.iris.STATUS".equals(getIntent().getAction()))tab=3;
        else if("app.iris.RECENTS".equals(getIntent().getAction()))tab=4;
        else if(Intent.ACTION_DIAL.equals(getIntent().getAction())){
            tab=2;if(getIntent().getData()!=null)dial=getIntent().getData().getSchemeSpecificPart();
        }
        load();render();
        importer.restore(state);
        // Opening Iris during a call that a kill took away leads straight to its controls.
        if(state==null && CallRescue.check(this))startActivity(Screens.phone(this));
        if(state==null&&fx.rich()&&tab==0){
            fx.appear(page,0,15);fx.sweep(dock,ui.hue);
            fx.ready(stage,()->fx.bloom(ui.hue,stage.getWidth()*.5f,stage.getHeight()*.31f,false));
        }
        mail.lock.first=state==null;
    }
    public void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("editing",editing);b.putInt("tab",tab);b.putInt("prior",prior);
        b.putString("detail",detail);b.putString("dial",dial);b.putString("search",mail.inbox.search);
        b.putString("pending",mail.settings.pending);b.putInt("filter",filter);mail.greetings.save(b);importer.save(b);
    }
    void load(){
        String key=selected==null?"":selected.key;
        messages.removeIf(msg->!msg.key.startsWith("v"));
        for(app.iris.domain.Catalog.Message row:mail.data.inbox(null,false)){
            InboxItem item=new InboxItem("l"+row.id,row.contact.isEmpty()?"Unknown":row.contact,row.label,row.date,null,(row.duration+999)/1000);
            item.local=row;messages.add(item);if(key.equals(item.key))selected=item;
        }
        mail.inbox.sort();
    }
    boolean read(InboxItem m){return m.local!=null?mail.data.messages.getOrDefault(m.local.id,m.local).read:prefs.getBoolean("read"+m.key,false);}
    boolean saved(InboxItem m){return m.local!=null?m.local.favorite:prefs.getBoolean("saved"+m.key,false);}
    void stop(){handler.removeCallbacksAndMessages(null);mail.playback.stop();}
    public void onPause(){Screens.front=false;checks.pause();guide.pause();VoicemailScreens.paused(this);mail.onPause();super.onPause();}
    private final Handler away=new Handler(Looper.getMainLooper());
    private int freed=-1;
    /** Android closes large apps first. The page is built again from saved state when the owner comes back. */
    private final Runnable free=()->{
        if(isFinishing()||isDestroyed()||mail.playback.player!=null||root.getChildCount()==0)return;
        freed=root.getChildAt(0).getScrollY();
        page.animate().cancel();root.removeViewAt(0);clearScreens();selectedDot=null;unreadLabel=null;contactList=null;group=null;origin=heroImage=null;keypad=null;keypadField=null;page=box(false);Runtime.getRuntime().gc();
    };
    public void onDestroy(){away.removeCallbacks(free);stop();importer.close();mail.lock.destroy();super.onDestroy();}
    void render(){if(freed<0)shell();}
    View line(){View v=new View(this);v.setBackgroundColor(LILAC);return v;}
    void animateEmpty(View icon){
        if(icon==null)return;
            if(fx.rich())fx.ready(icon,()->{
                icon.setRotation(-24);icon.setScaleX(.61f);icon.setScaleY(.61f);
                icon.animate().rotation(0).scaleX(1).scaleY(1).setDuration(590).setInterpolator(Aurora.SPRING).start();
            });
    }
    void inbox(){
        mail.inbox.header();
        LinearLayout seg=box(true);seg.setGravity(Gravity.START);
        ArrayList<InboxItem> show=new ArrayList<>();int count=0;
        for(InboxItem m:messages){
            if(!mail.inbox.matches(m))continue;
            if(!read(m))count++;
            if(filter==0||(filter==1?!read(m):saved(m)))show.add(m);
        }
        String[] labels={"All","Unread"+(count>0?"  "+count:""),"Saved"};
        for(int i=0;i<labels.length;i++){
            int j=i;TextView t=center(labels[i],14,i==filter?V:SUB,true);
            t.setSelected(i==filter);if(i==1)unreadLabel=t;
            if(i==filter){t.setBackground(new android.graphics.drawable.InsetDrawable(bg(13,Aurora.alpha(ui.hue,ui.light?40:32)),0,dp(7),0,dp(7)));}
            click(t,()->{filter=j;selected=null;render();});add(seg,t,0,48,1);
        }
        put(page,seg,48);gap(page,14);
        if(!mail.ready&&show.isEmpty()){
            if(mail.failed)inboxExtras();
            return;
        }
        if(show.isEmpty()){
            LinearLayout empty=box(false);pad(empty,17,18);
            FrameLayout icon=new FrameLayout(this);icon.addView(new Aurora.Halo(this,V));icon.addView(icon("Voicemail",V));
            icon.setImportantForAccessibility(4);
            add(empty,icon,90,90,0);
            icon.setTag("emptyIcon");animateEmpty(icon);gap(empty,10);
            TextView heading=center(!mail.inbox.search.isEmpty()?"No matches":new String[]{"No voicemail yet","You’re all caught up","No saved messages"}[filter],23,INK,true);heading.setSingleLine(false);put(empty,heading,-2);gap(empty,10);
            TextView tip=center(!mail.inbox.search.isEmpty()?"Clear the search or try a different name or date.":filter==0?"Check for messages on this phone or import a recording.":"Try a different filter to see your messages.",15,SUB,false);tip.setSingleLine(false);put(empty,tip,-2);
            gap(empty,22);
            TextView primary=button(!mail.inbox.search.isEmpty()?"Clear search":filter==0?"Device voicemail":"Show all messages",()->{
                if(!mail.inbox.search.isEmpty()){mail.inbox.search="";render();}
                else if(filter==0)carrier.show();else{filter=0;render();}
            });
            styleButton(primary,ui.hue,true);add(empty,primary,-2,48,0);
            if(filter==0)add(empty,button("Import audio",this::chooseImport),-2,48,0);
            empty.setBackground(surface(Aurora.PANEL));put(page,empty,-2);inboxExtras();return;
        }
        if(!show.contains(selected))selected=show.get(0);
        selectedDot=null;
        put(page,caption("Messages   /   "+show.size()),40);
        for(InboxItem m:show){
            if(m==selected){gap(page,6);panel(m);gap(page,8);continue;}
            LinearLayout row=box(true);pad(row,6,0);
            View dot=new View(this);dot.setBackground(bg(1,read(m)?0:V));add(row,dot,7,7,0);gap(row,8);
            add(row,avatar(m.id,17,26),46,46,0);gap(row,12);
            LinearLayout info=box(false);put(info,text(name(m.id),17,INK,true),25);
            put(info,text((read(m)?"":"New · ")+source(m)+(summaryAvailable(m)?"  ·  "+m.body:""),14,SUB,false),23);add(row,info,0,-2,1);gap(row,8);
            LinearLayout meta=box(false);
            for(String s:new String[]{stamp(m),time(m.duration)}){
                TextView t=mono(s,12,SUB);t.setGravity(Gravity.END|16);put(meta,t,22);
            }
            add(row,meta,78,-2,0);
            row.setContentDescription(name(m.id)+", "+source(m)+", "+stamp(m)+", "+time(m.duration)+(read(m)?", played":", unread"));
            row.setOnLongClickListener(v->{options(m);return true;});
            click(row,()->{
                int oldY=row.getTop()-((ScrollView)page.getParent()).getScrollY();
                selected=m;render();
                LinearLayout fresh=page;
                View expanded=fresh.findViewWithTag("player");
                if(expanded!=null&&fx.rich())fx.ready(expanded,()->{
                    expandPanel(expanded,dp(78),false,null);
                });
                fresh.post(()->{
                    View card=fresh.findViewWithTag("player");
                    if(card!=null&&fresh.getParent() instanceof ScrollView){
                        ScrollView sc=(ScrollView)fresh.getParent();
                        sc.scrollTo(0,card.getTop()-Math.min(oldY,Math.max(0,sc.getHeight()-card.getHeight()-dp(20))));
                    }
                });
            });put(page,row,78);put(page,line(),1);
        }
        inboxExtras();
    }
    void inboxExtras(){
        gap(page,12);
        int count=MissedCalls.history(prefs).length();
        if(!messages.isEmpty()||filter!=0)item("Device voicemail",carrier.summary(),carrier::show);
        if(!isDialer())item("Incoming calls","Choose Iris as your phone app",this::setup);
        if(count>0)item("Missed call drafts",count+" recent numbers",()->new Replies(this).show());
        item("Voicemail settings",null,mail.settings::show);
    }
    String stamp(InboxItem m){
        return android.text.format.DateFormat.format(android.text.format.DateUtils.isToday(m.date)?"h:mm a":"MMM d",m.date).toString();
    }
    boolean summaryAvailable(InboxItem m){
        return m.local==null&&!m.body.isEmpty()&&!m.body.equals("Imported audio")&&!m.body.equals("Carrier voicemail")&&!m.body.equals("Voice message · Test");
    }
    boolean callable(InboxItem m){return m.id!=null&&m.id.replaceAll("[ ()-]","").matches("[+]?[0-9]{3,15}");}
    String source(InboxItem m){
        if(m.key.startsWith("v"))return "Device voicemail";
        return (m.local.pinned?"Pinned · ":"")+m.local.label;
    }
    void expandPanel(View panel,int min,boolean closing,Runnable done){
        LinearLayout parent=(LinearLayout)panel.getParent();
        int full=panel.getHeight(),start=parent.indexOfChild(panel)+1;
        Rect clip=new Rect();
        fx.run(panel,closing?205:315,IrisMotion.OUT,t->{
            float f=closing?t:1-t;
            int delta=(int)((full-min)*f);
            clip.set(0,0,panel.getWidth(),full-delta);panel.setClipBounds(clip);
            if(closing)panel.setAlpha(1-f);
            for(int i=start;i<parent.getChildCount();i++)parent.getChildAt(i).setTranslationY(-delta);
        },()->{
            panel.setClipBounds(null);
            for(int i=start;i<parent.getChildCount();i++)parent.getChildAt(i).setTranslationY(0);
            if(done!=null)done.run();
        });
    }
    void panel(InboxItem m){
        LinearLayout card=box(false);card.setBackground(surface(Aurora.PANEL));pad(card,18,16);
        LinearLayout top=box(true);
        View face=avatar(m.id,18,26);if(callable(m)){face.setContentDescription("Edit "+name(m.id));click(face,()->edit(m.id));}
        selectedDot=new View(this);selectedDot.setBackground(bg(1,V));if(read(m))selectedDot.setVisibility(View.INVISIBLE);add(top,selectedDot,7,7,0);gap(top,6);add(top,face,48,48,0);gap(top,12);
        LinearLayout info=box(false);put(info,text(name(m.id),20,INK,true),27);
        String number=callable(m)&&!name(m.id).equals(m.id)?m.id+"\n":"";
        String when=android.text.format.DateFormat.format(android.text.format.DateFormat.is24HourFormat(this)?"MMM d, HH:mm":"MMM d, h:mm a",m.date).toString();
        TextView meta=text(number+source(m)+"\n"+when,13,SUB,false);meta.setSingleLine(false);put(info,meta,-2);
        add(top,info,0,-2,1);View more=icon("More",INK);more.setContentDescription("Message options");click(more,()->options(m));add(top,more,48,48,0);
        put(card,top,-2);gap(card,12);
        TextView body=text(m.body,15,INK,false);body.setSingleLine(false);body.setMaxLines(3);body.setLineSpacing(dp(2),1);
        if(m.body.length()>42)click(body,()->{
            if(motion())android.transition.TransitionManager.beginDelayedTransition(card,new android.transition.ChangeBounds().setDuration(Aurora.MEDIUM));
            body.setMaxLines(body.getMaxLines()==3?Integer.MAX_VALUE:3);
        });
        if(summaryAvailable(m)){put(card,body,-2);gap(card,12);}
        LinearLayout controls=box(true);
        FrameLayout toggle=new FrameLayout(this);toggle.setBackground(disc(4,ui.hue,true));add(controls,toggle,48,48,0);gap(controls,12);
        LinearLayout track=box(false);
        SeekBar seek=m.local==null?new VoiceTrack(this,m.audio):new VoiceTrack(this,m.local.audio);seek.setMax(1000);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(V));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(V));pad(seek,10,0);
        put(track,seek,48);
        LinearLayout stamps=box(true);TextView elapsed=mono("0:00",12,INK);add(stamps,elapsed,0,19,1);
        TextView total=mono(time(m.duration),12,SUB);add(stamps,total,-2,19,0);put(track,stamps,19);
        add(controls,track,0,-2,1);put(card,controls,72);
        // The player below fills this in: milliseconds back or forward from where it is.
        java.util.function.IntConsumer[] skip={ms->{}};
        LinearLayout jumps=box(true);
        TextView back=button("−10 s",()->skip[0].accept(-10000));back.setContentDescription("Back 10 seconds");
        TextView forward=button("+10 s",()->skip[0].accept(10000));forward.setContentDescription("Forward 10 seconds");
        add(jumps,back,0,48,1);gap(jumps,8);add(jumps,forward,0,48,1);
        if(callable(m)){
            gap(jumps,8);TextView callBack=button("Call",()->{dial=m.id;open(2);});callBack.setContentDescription("Call back");add(jumps,callBack,0,48,1);
            gap(jumps,8);add(jumps,button("Text",()->message(m.id)),0,48,1);
        }
        put(card,jumps,48);gap(card,8);
        // Where it plays, and the only control that can turn the loudspeaker on.
        Runnable[] moved={()->{}};
        LinearLayout output=box(true);
        TextView where=lines(text("",14,SUB,false)),loud=button("Speaker",()->{});
        Runnable describe=()->{
            boolean on=mail.playback.speaker();
            where.setText(mail.playback.where());
            loud.setSelected(on);styleButton(loud,ui.hue,on);loud.setContentDescription(on?"Speaker on":"Speaker off");
        };
        click(loud,()->{mail.playback.speaker(!mail.playback.speaker());describe.run();moved[0].run();});
        describe.run();
        add(output,where,0,-2,1);gap(output,8);add(output,loud,96,48,0);put(card,output,-2);gap(card,12);
        LinearLayout actions=box(true);
        class Flag extends View {
            final Paint p=new Paint(3);final Path path=new Path();float fill=saved(m)?1:0;
            Flag(){super(Main.this);path.moveTo(5,3);path.lineTo(19,3);path.lineTo(19,21);path.lineTo(12,16);path.lineTo(5,21);path.close();}
            protected void onDraw(Canvas c){
                c.translate(getWidth()/2f,getHeight()/2f);float k=dp(22)/24f;c.scale(k,k);c.translate(-12,-12);
                p.setColor(V);p.setStrokeWidth(1.8f);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);
                p.setStyle(Paint.Style.FILL);c.clipRect(0,22-20*fill,24,24);c.drawPath(path,p);
            }
        }
        Flag flag=new Flag();add(actions,flag,48,48,0);
        TextView bookmark=button(saved(m)?"Unsave":"Save",()->{});
        flag.setImportantForAccessibility(2);click(flag,()->bookmark.performClick());
        click(bookmark,()->{
            boolean keep=!saved(m);if(m.local!=null){mail.inbox.flag(m,false,keep);return;}prefs.edit().putBoolean("saved"+m.key,keep).apply();
            if(filter==2){render();return;}
            float before=flag.fill;
            fx.run(flag,310,IrisMotion.OUT,t->{flag.fill=before+((keep?1:0)-before)*t;flag.setTranslationY(-dp(5)*(float)Math.sin(Math.PI*t));flag.invalidate();},null);
            bookmark.setText(keep?"Unsave":"Save");styleButton(bookmark,ui.hue,keep);bookmark.setSelected(keep);fx.pop(bookmark);
        });bookmark.setSelected(saved(m));styleButton(bookmark,ui.hue,saved(m));add(actions,bookmark,0,48,1);gap(actions,8);
        TextView speed=button(mail.inbox.speed()+"×",()->mail.inbox.speedMenu());
        add(actions,speed,-2,48,0);
        View remove=icon("Delete",danger());remove.setContentDescription("Remove from Iris");
        click(remove,()->removeMessage(m));add(actions,remove,48,48,0);gap(card,12);put(card,actions,48);
        card.setTag("player");put(page,card,-2);enter(card);fx.sweep(card,ui.hue);
        AudioGlyph glyph=new AudioGlyph(this);toggle.addView(glyph);
        if(m.local!=null){localPlayer(m,toggle,glyph,(VoiceTrack)seek,elapsed,total,skip,moved,describe);return;}
        skip[0]=ms->{
            MediaPlayer playing=mail.playback.player;
            if(playing!=null)playing.seekTo(Math.max(0,Math.min(playing.getDuration(),playing.getCurrentPosition()+ms)));
        };
        Runnable icons=()->{((VoiceTrack)seek).playing=mail.playback.player!=null&&mail.playback.player.isPlaying();seek.invalidate();toggle.setContentDescription(mail.playback.player!=null&&mail.playback.player.isPlaying()?"Pause voicemail":"Play voicemail");glyph.setPlaying(mail.playback.player!=null&&mail.playback.player.isPlaying());};
        icons.run();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){if(user)elapsed.setText(time((int)((long)n*m.duration/1000)));if(user&&mail.playback.player!=null&&!s.isPressed())mail.playback.player.seekTo((int)((long)n*mail.playback.player.getDuration()/1000));}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){if(mail.playback.player!=null)mail.playback.player.seekTo((int)((long)s.getProgress()*mail.playback.player.getDuration()/1000));}
        });
        click(toggle,()->{
            if(mail.playback.player!=null){stop();return;}
            describe.run();
            mail.playback.output(chosen->mail.playback.play(m.audio,chosen,mail.inbox.speed(),seek.getProgress(),current->{
                current.setOnCompletionListener(completed->{
                    if(completed!=mail.playback.player)return;
                    seek.setProgress(0);elapsed.setText(time(0));stop();
                });
                markPlayed(m);icons.run();
                seek.postOnAnimation(new Runnable(){
                    int second=-1;
                    public void run(){
                        if(mail.playback.player!=current||!seek.isAttachedToWindow())return;
                        int pos=current.getCurrentPosition(),duration=Math.max(1,current.getDuration());
                        if(!seek.isPressed()){
                            if(pos/1000!=second){second=pos/1000;fx.timeChange(elapsed,time(second));}
                            seek.setProgress((int)(1000L*pos/duration));
                        }
                        seek.postOnAnimation(this);
                    }
                });
            },icons));
        });
        moved[0]=()->{if(mail.playback.player!=null){stop();toggle.performClick();}};
    }
    void localPlayer(InboxItem m,View toggle,AudioGlyph glyph,VoiceTrack seek,TextView elapsed,TextView remaining,
            java.util.function.IntConsumer[] skip,Runnable[] moved,Runnable describe){
        PcmPlayer pcm=mail.playback.pcm;
        class Controls implements PcmPlayer.Listener,SeekBar.OnSeekBarChangeListener {
            long at;
            boolean running;
            void icons(boolean playing){
                running=playing;seek.playing=playing;seek.invalidate();glyph.setPlaying(playing);
                toggle.setContentDescription(playing?"Pause voicemail":"Play voicemail");
            }
            void play(){
                pcm.stop();describe.run();
                mail.playback.output(chosen->{
                    icons(true);pcm.start(m.local.audio,chosen,false,at,mail.inbox.speed(),this);
                });
            }
            public void started(){markPlayed(m);}
            public void position(long pos,long duration){
                if(seek.isPressed())return;
                at=pos;seek.setProgress((int)(1000L*pos/Math.max(1,duration)));
                elapsed.setText(time(pos/1000));remaining.setText("−"+time((duration-pos+999)/1000));
            }
            public void stopped(boolean done,String error){
                icons(false);
                if(!error.isEmpty())toast(error);
                if(done)position(0,m.local.duration);
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int n,boolean user){
                if(user){
                    at=n*m.local.duration/1000;elapsed.setText(time(at/1000));
                    if(!s.isPressed() && running)play();
                }
            }
            public void onStopTrackingTouch(SeekBar s){if(running)play();}
            void jump(int ms){
                at=Math.max(0,Math.min(m.local.duration,at+ms));
                seek.setProgress((int)(1000L*at/Math.max(1,m.local.duration)));elapsed.setText(time(at/1000));
                if(running)play();
            }
        }
        Controls controls=new Controls();controls.icons(false);seek.setOnSeekBarChangeListener(controls);skip[0]=controls::jump;
        moved[0]=()->{if(controls.running)controls.play();};
        click(toggle,()->{if(controls.running)pcm.stop();else controls.play();});
    }
    void options(InboxItem m){
        if(m.local!=null){mail.inbox.options(mail.data.messages.get(m.local.id));return;}
        String[] choices={saved(m)?"Remove from saved":"Save message",read(m)?"Mark unread":"Mark as read","Contact card","Call back","Remove from Iris"};
        LinearLayout menu=form();
        AlertDialog dlg=sheet().setTitle(name(m.id)).setView(scroll(menu)).setNegativeButton("Close",null).create();
        for(int i=0;i<choices.length;i++){
            if((i==2||i==3)&&!callable(m))continue;
            int k=i;if(k==4){gap(menu,8);put(menu,line(),1);}
            TextView option=text(choices[i],16,k==4?danger():INK,false);click(option,()->{
                dlg.dismiss();
                if(k==2){edit(m.id);return;}
                if(k==3){dial=m.id;tab=2;render();return;}
                if(k==4){removeMessage(m);return;}
                prefs.edit().putBoolean((k==0?"saved":"read")+m.key,k==0?!saved(m):!read(m)).apply();render();
            });put(menu,option,52);
        }
        dlg.show();
    }
    /** Opens the texting app with the number filled in. Nothing is written or sent. */
    void message(String number){
        try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)));}
        catch(Exception e){toast("No texting app available");}
    }
    void removeMessage(InboxItem m){
        if(m.local!=null){mail.inbox.trash(Collections.singleton(m.local.id));return;}
        mail.confirm("Hide device voicemail?","The original stays with the provider.","Hide",()->{
            prefs.edit().putBoolean("hide"+m.key,true).apply();messages.remove(m);selected=null;render();
            fx.result("Hidden from Iris",()->{prefs.edit().remove("hide"+m.key).apply();carrier.scan(true);});
        });
    }
    void edit(String id){
        LinearLayout form=form();
        String original=id==null?null:name(id);
        EditText n=new EditText(this),num=new EditText(this);n.setHint("Full name");num.setHint("Phone number");
        n.setSingleLine();num.setInputType(3);input(form,n,"Name","Full name");input(form,num,"Phone number","+91 …");
        if(id!=null){
            if(prefs.contains(PhoneBook.link(id))){
                TextView hint=text("Linked to phone contacts. Editing the name keeps it local to Iris.",13,SUB,false);
                hint.setSingleLine(false);put(form,hint,-2);
            }
            n.setText(original);num.setText(id);num.setEnabled(false);
            if(hasPhoto(id)){
                gap(form,6);TextView remove=button("Remove photo",()->{
                    mail.run(()->photo(id).delete(),removed->{
                        if(!removed){toast("Photo could not be removed");return;}
                        photos.remove(photoName(id));portraits.refresh();render();
                        form.getChildAt(form.getChildCount()-1).setVisibility(View.GONE);toast("Photo removed");
                    },()->toast("Photo could not be removed"));
                });remove.setTextColor(danger());put(form,remove,48);
            }
        }
        AlertDialog dlg=sheet().setTitle(id==null?"New card":"Contact card").setView(scroll(form))
            .setNegativeButton("Cancel",null).setNeutralButton(id!=null&&hasPhoto(id)?"Change photo":"Add photo",null).setPositiveButton("Save",null).show();
        for(int i:new int[]{-1,-3}){
            dlg.getButton(i).setOnClickListener(v->{
                String key=id==null?android.telephony.PhoneNumberUtils.normalizeNumber(num.getText().toString()):id;
                String nm=n.getText().toString().trim();
                if(nm.isEmpty()||key.length()<2){toast("Enter a name and phone number");return;}
                Set<String> all=ids();all.add(key);
                SharedPreferences.Editor saved=prefs.edit().putStringSet("people",all);
                if(!nm.equals(original))saved.putString("name"+key,nm).remove(PhoneBook.link(key));
                saved.apply();
                dlg.dismiss();render();
                if(i==-3){editing=key;pick("image/*",1);}
            });
        }
    }
    void pick(String type,int code){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_LOCAL_ONLY,true),code);}
        catch(Exception e){toast("No file picker available");}
    }
    void incomingAudio(){
        Intent intent=getIntent();
        Object raw=intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if(!(raw instanceof Uri)||!"content".equals(((Uri)raw).getScheme())||intent.getType()==null||!intent.getType().startsWith("audio/")){
            toast("Share an audio file from a supported app");return;
        }
        Uri shared=(Uri)raw;
        ArrayList<String> ids=new ArrayList<>();
        org.json.JSONArray recent=MissedCalls.history(prefs);
        for(int i=0;i<recent.length();i++){
            String number=lookup(recent.optJSONObject(i).optString("n"));if(!ids.contains(number))ids.add(number);
        }
        ArrayList<String> contacts=new ArrayList<>(ids());contacts.sort(Comparator.comparing(this::name));
        for(String n:contacts)if(!ids.contains(n))ids.add(n);
        ids.add("Unknown");
        String[] labels=new String[ids.size()];for(int i=0;i<ids.size();i++)labels[i]=name(ids.get(i));
        sheet().setTitle("Save voice note from").setItems(labels,(d,i)->{
            editing=ids.get(i);importFile(2,shared);
        }).setNegativeButton("Cancel",null).show();
    }
    void chooseImport(){
        ArrayList<String> all=new ArrayList<>(ids());all.sort(Comparator.comparing(this::name));
        String[] labels=new String[all.size()+1];int j=0;for(String id:all)labels[j++]=name(id);labels[j]="Unknown caller";
        sheet().setTitle("Import audio from").setItems(labels,(d,i)->{
            if(i==all.size()){editing="Unknown";pick("audio/*",2);return;}editing=all.get(i);pick("audio/*",2);
        }).show();
    }
    public void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code>=90 && code<=95){
            mail.lock.returned=()->{
                Uri uri=result==RESULT_OK && data!=null?data.getData():null;
                if(uri==null||!"content".equals(uri.getScheme()))return;
                if(code==90)mail.greetings.importFile(uri);else mail.settings.document(code,uri);
            };mail.lock.deliver();return;
        }
        if(code==89){
            importer.start();render();
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&tab==1&&detail==null)
                sheet().setTitle("Import phone contacts?").setMessage("Choose the numbers to add to Iris.").setPositiveButton("Choose",(d,i)->importer.open()).setNegativeButton("Later",null).show();
            return;
        }
        if(code==3){if(isDialer()){toast("Iris is your phone app");render();carrier.opened();}return;}
        if(result!=RESULT_OK||data==null||data.getData()==null||editing==null)return;
        mail.lock.returned=()->importFile(code,data.getData());mail.lock.deliver();
    }
    void importFile(int code,Uri uri){
        String id=editing;
        if(code==2){if("content".equals(uri.getScheme()))mail.importAudio(id,uri);return;}
        if(code!=1)return;
        new Thread(()->{
            File tmp=null;
            try{
                tmp=File.createTempFile("pick",".tmp",getFilesDir());
                if(code==1){
                    Bitmap image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(dec,info,s)->{
                        int max=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
                        dec.setTargetSampleSize(Math.max(1,max/900));dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                    try(FileOutputStream out=new FileOutputStream(tmp)){if(!image.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException();}
                    if(!tmp.renameTo(photo(id)))throw new IOException();
                }
                runOnUiThread(()->{if(!isDestroyed()){photos.add(photoName(id));portraits.refresh();render();}});
            }catch(Exception e){runOnUiThread(()->toast("Unable to open image"));}
            finally{if(tmp!=null)tmp.delete();}
        }).start();
    }
    boolean isDialer(){return getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);}
    void carrierCall(){
        if(!isDialer()){toast("Hold 1 in your default phone app to reach voicemail.");return;}
        call(Uri.fromParts("voicemail","",null));
    }
    void setup(){
        sheet().setTitle("Use Iris for phone calls?")
            .setMessage("Iris will handle incoming and outgoing calls. Enable call notifications. You can switch back in Android’s Default apps settings. Carrier messages depend on your provider.")
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->{
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
                else role();
            }).show();
    }
    public void onRequestPermissionsResult(int req,String[] perms,int[] results){
        super.onRequestPermissionsResult(req,perms,results);
        if(req==PhoneSetup.PERMISSIONS){guide.resume();return;}
        if(req==VoicemailScreens.PERMISSIONS){render();return;}
        if(req==87){mail.lock.returned=mail.settings::diagnostics;mail.lock.deliver();return;}
        if(req==84){
            if(results.length>0&&results[0]==0)mail.update(c->c.calendar=true,mail.settings::show);
            else toast("Calendar access declined. Other rules are unchanged.");
            return;
        }
        if(req==82){
            if(results.length>0&&results[0]==0){portraits.refresh();render();toast("Access granted. Retry your selection.");}
            else toast("Permission declined. Other features remain available.");return;
        }
        if(req==ContactImport.UPDATE){
            if(results.length>0&&results[0]==0){importer.start();importer.updateNames();}
            else toast("Contacts permission is needed to refresh names.");
            return;
        }
        if(req==72){if(results.length>0&&results[0]==0)importer.read();else toast("Contacts access was declined. No contacts imported.");return;}
        if(req==41){carrier.update();if(carrier.permitted()){carrier.observe();carrier.scan(true);}else toast("No voicemail permission. Device inbox remains unavailable.");return;}
        if(req==8){toast(results.length>0&&results[0]==0?"Calling enabled. Tap Call again.":"Phone permission required");return;}
        if(req==23){if(results.length>0&&results[0]==0)toast("Permission granted. Tap Record greeting again.");return;}
        if(req==7&&results.length>0&&results[0]==0)role();
        else if(req==7)toast("Enable notifications to receive call alerts.");
    }
    void role(){
        RoleManager rm=getSystemService(RoleManager.class);
        if(rm.isRoleAvailable(RoleManager.ROLE_DIALER))startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER),3);
        else toast("Phone role unavailable");
    }
    void call(Uri u){
        try{
            if(!isDialer()){
                String dialer=getSystemService(TelecomManager.class).getDefaultDialerPackage();
                if(dialer==null||getPackageName().equals(dialer)){toast("Choose a phone app in Android settings");return;}
                startActivity(new Intent(Intent.ACTION_DIAL,u).setPackage(dialer));
            }
            else if(checkSelfPermission("android.permission.CALL_PHONE")!=0)requestPermissions(new String[]{"android.permission.CALL_PHONE"},8);
            else if("tel".equals(u.getScheme())&&prefs.getBoolean("chooseSim",false)&&!android.telephony.PhoneNumberUtils.isEmergencyNumber(u.getSchemeSpecificPart()))directory.sim(u);
            else directory.place(u,null);
        }catch(Exception e){toast("Calling unavailable");}
    }
}
