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
    Listen listen;
    final DeviceInbox carrier=new DeviceInbox(this);
    protected void onStart(){super.onStart();carrier.start();importer.start();}
    protected void onStop(){importer.stop();carrier.stop();super.onStop();}
    public void onResume(){
        super.onResume();
        if(!carrier.registered)carrier.opened();
    }
    static class Message {
        String key,id,body;long date; Uri audio;int duration;
        Message(String key,String id,String body,long date,Uri audio,int duration){
            this.key=key;this.id=id;this.body=body;this.date=date;this.audio=audio;this.duration=duration;
        }
    }
    ArrayList<Message> messages=new ArrayList<>();
    Message selected;
    MediaPlayer player;
    int tab,filter;
    String editing,dial="";
    LinearLayout page;
    TextView unreadLabel;
    View selectedDot;
    void markPlayed(Message m){
        prefs.edit().putBoolean("read"+m.key,true).apply();
        if(selectedDot!=null){
            View dot=selectedDot;fx.run(dot,220,IrisMotion.OUT,t->{dot.setAlpha(1-t);dot.setScaleX(1-t);dot.setScaleY(1-t);},()->dot.setVisibility(View.INVISIBLE));
        }
        int count=0;
        for(Message item:messages)if(!read(item))count++;
        unreadLabel.setText(count==0?"Unread":"Unread  "+count);
    }
    Handler handler=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle state){
        super.onCreate(state);
        // A process exit during Undo must not leave hidden recordings indefinitely.
        for(String hidden:prefs.getAll().keySet()){
            if(hidden.matches("hide(b[0-9a-f]{32}|i[0-9]{13})")&&prefs.getBoolean(hidden,false)){
                String key=hidden.substring(4);
                if(System.currentTimeMillis()-prefs.getLong("undoTime"+key,0)>7000)new File(getFilesDir(),key).delete();
            }
        }
        if(!prefs.contains("cleanInbox")){
            Set<String> all=ids();
            SharedPreferences.Editor change=prefs.edit();
            String[] legacy={"Maya Rao","Leo Martin","Asha Shah","Noah Wells"};
            for(int i=0;i<legacy.length;i++){
                String id="+1202555011"+i;
                if(legacy[i].equals(name(id))&&!photo(id).exists()&&!r.people.has(id)&&!prefs.getAll().containsValue(id)){
                    all.remove(id);change.remove("name"+id);
                }
            }
            change.putStringSet("people",all).putBoolean("cleanInbox",true).apply();
        }
        if(state!=null){editing=state.getString("editing");tab=state.getInt("tab");prior=state.getInt("prior");detail=state.getString("detail");dial=state.getString("dial","");}
        else if("app.iris.STATUS".equals(getIntent().getAction()))tab=3;
        else if(Intent.ACTION_DIAL.equals(getIntent().getAction())){
            tab=2;if(getIntent().getData()!=null)dial=getIntent().getData().getSchemeSpecificPart();
        }
        load();render();
        if(state==null&&fx.rich()&&tab==0){
            fx.appear(page,0,15);fx.sweep(dock,ui.hue);
            fx.ready(stage,()->fx.bloom(ui.hue,stage.getWidth()*.5f,stage.getHeight()*.31f,false));
        }
        if(state==null&&Replies.ACTION.equals(getIntent().getAction()))new Replies(this).show();
        if(state==null&&Intent.ACTION_SEND.equals(getIntent().getAction()))incomingAudio();
        if(state==null&&tab==0&&!prefs.getString("url","").isEmpty())new Mailbox(this).download();
    }
    public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("editing",editing);b.putInt("tab",tab);b.putInt("prior",prior);b.putString("detail",detail);b.putString("dial",dial);}
    void load(){
        messages.clear();Mailbox.load(this);
        for(String k:prefs.getStringSet("imports",Collections.emptySet())){
            Uri u=Uri.fromFile(new File(getFilesDir(),k));
            messages.add(new Message(k,prefs.getString(k,"Unknown"),"Imported audio",Long.parseLong(k.substring(1)),u,duration(u)));
        }
        messages.sort((a,b)->Long.compare(b.date,a.date));
        if(carrier.enabled())carrier.scan(false);
    }
    int duration(Uri u){
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{r.setDataSource(this,u);return Integer.parseInt(r.extractMetadata(9))/1000;}
        catch(Exception e){return 0;}finally{try{r.release();}catch(Exception ignored){}}
    }
    boolean read(Message m){return prefs.getBoolean("read"+m.key,false);}
    boolean saved(Message m){return prefs.getBoolean("saved"+m.key,false);}
    void stop(){
        handler.removeCallbacksAndMessages(null);
        if(player!=null){player.release();player=null;}
    }
    public void onPause(){if(listen!=null)listen.close();super.onPause();if(player!=null && player.isPlaying()){player.pause();render();}}
    public void onDestroy(){stop();super.onDestroy();}
    void render(){shell();}
    String syncLabel="";
    void updateSync(String label){
        runOnUiThread(()->{syncLabel=label;if(!isDestroyed()&&tab==0&&player==null)render();});
    }
    View line(){View v=new View(this);v.setBackgroundColor(LILAC);return v;}
    void animateEmpty(View icon){
        if(icon==null)return;
            if(fx.rich())fx.ready(icon,()->{
                icon.setRotation(-24);icon.setScaleX(.61f);icon.setScaleY(.61f);
                icon.animate().rotation(0).scaleX(1).scaleY(1).setDuration(590).setInterpolator(Aurora.SPRING).start();
            });
    }
    void inbox(){
        if(!syncLabel.isEmpty()){
            TextView state=text(syncLabel,14,SUB,false);state.setSingleLine(false);state.setMinimumHeight(dp(40));put(page,state,-2);
            if(syncLabel.startsWith("Syncing")){fx.sweep(state,ui.hue);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);}else fx.appear(state,0,5);
        }
        if(!prefs.getString("url","").isEmpty()){
            TextView live=button(prefs.getString("url","").startsWith("http://127.")?"Test monitor":"Monitor voicemail",()->{listen=new Listen(this);listen.show();});
            styleButton(live,ui.hue,true);put(page,live,48);
        }
        LinearLayout seg=box(true);seg.setGravity(Gravity.START);
        ArrayList<Message> show=new ArrayList<>();int count=0;
        for(Message m:messages){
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
        if(show.isEmpty()){
            LinearLayout empty=box(false);pad(empty,17,18);
            FrameLayout icon=new FrameLayout(this);icon.addView(new Aurora.Halo(this,V));icon.addView(icon("Voicemail",V));
            icon.setImportantForAccessibility(4);
            add(empty,icon,90,90,0);
            icon.setTag("emptyIcon");animateEmpty(icon);gap(empty,10);
            TextView heading=center(new String[]{"No voicemail yet","You’re all caught up","No saved messages"}[filter],23,INK,true);heading.setSingleLine(false);put(empty,heading,-2);gap(empty,10);
            TextView tip=center(filter==0?"Check for messages on this phone or import a recording.":"Try a different filter to see your messages.",15,SUB,false);tip.setSingleLine(false);put(empty,tip,-2);
            gap(empty,22);
            TextView primary=button(filter==0?"Device voicemail":"Show all messages",()->{if(filter==0)carrier.show();else{filter=0;render();}});
            styleButton(primary,ui.hue,true);add(empty,primary,-2,48,0);
            if(filter==0)add(empty,button("Import audio",this::chooseImport),-2,48,0);
            empty.setBackground(surface(Aurora.PANEL));put(page,empty,-2);inboxExtras();return;
        }
        if(!show.contains(selected))selected=show.get(0);
        selectedDot=null;
        put(page,caption("Messages   /   "+show.size()),40);
        for(Message m:show){
            if(m==selected){gap(page,6);panel(m);gap(page,8);continue;}
            LinearLayout row=box(true);pad(row,6,0);
            View dot=new View(this);dot.setBackground(bg(1,read(m)?0:V));add(row,dot,7,7,0);gap(row,8);
            add(row,avatar(m.id,17,26),46,46,0);gap(row,12);
            LinearLayout info=box(false);put(info,text(name(m.id),17,INK,true),25);
            put(info,text(source(m)+(summaryAvailable(m)?"  ·  "+m.body:""),14,SUB,false),23);add(row,info,0,-2,1);gap(row,8);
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
        int count=Replies.history(prefs).length();
        if(!messages.isEmpty()||filter!=0)item("Device voicemail",carrier.summary(),carrier::show);
        if(!isDialer())item("Incoming calls","Choose Iris as your phone app",this::setup);
        if(!prefs.getString("url","").isEmpty())item("Sync mailbox",serverState(),()->new Mailbox(this).sync(true));
        if(count>0)item("Missed call drafts",count+" recent numbers",()->new Replies(this).show());
        item("Mailbox options",null,this::settings);
    }
    String stamp(Message m){
        return android.text.format.DateFormat.format(android.text.format.DateUtils.isToday(m.date)?"h:mm a":"MMM d",m.date).toString();
    }
    boolean summaryAvailable(Message m){
        return !m.body.isEmpty()&&!m.body.equals("Imported audio")&&!m.body.equals("Carrier voicemail")&&!m.body.equals("Voice message · Test");
    }
    boolean callable(Message m){return m.id!=null&&m.id.replaceAll("[ ()-]","").matches("[+]?[0-9]{3,15}");}
    String source(Message m){
        if(m.key.startsWith("v"))return "Device voicemail";
        if(!m.key.startsWith("b"))return "Imported audio";
        try{
            org.json.JSONObject data=new org.json.JSONObject(prefs.getString("mail-"+m.key.substring(1),"{}"));
            if(data.optBoolean("test")||data.optString("status").equalsIgnoreCase("Test"))return "Test message";
        }catch(Exception ignored){}
        return "Iris server";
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
    void panel(Message m){
        LinearLayout card=box(false);card.setBackground(surface(Aurora.PANEL));pad(card,18,16);
        LinearLayout top=box(true);
        View face=avatar(m.id,18,26);if(callable(m)){face.setContentDescription("Edit "+name(m.id));click(face,()->edit(m.id));}
        selectedDot=new View(this);selectedDot.setBackground(bg(1,V));if(read(m))selectedDot.setVisibility(View.INVISIBLE);add(top,selectedDot,7,7,0);gap(top,6);add(top,face,48,48,0);gap(top,12);
        LinearLayout info=box(false);put(info,text(name(m.id),20,INK,true),27);
        TextView meta=text(source(m)+"  ·  "+stamp(m),13,SUB,false);meta.setSingleLine(false);put(info,meta,-2);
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
        SeekBar seek=new VoiceTrack(this,m.audio);seek.setMax(1000);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(V));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(V));pad(seek,10,0);
        put(track,seek,48);
        LinearLayout stamps=box(true);TextView elapsed=mono("0:00",12,INK);add(stamps,elapsed,0,19,1);
        TextView total=mono(time(m.duration),12,SUB);add(stamps,total,-2,19,0);put(track,stamps,19);
        add(controls,track,0,-2,1);put(card,controls,72);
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
            boolean keep=!saved(m);prefs.edit().putBoolean("saved"+m.key,keep).apply();
            if(filter==2){render();return;}
            float before=flag.fill;
            fx.run(flag,310,IrisMotion.OUT,t->{flag.fill=before+((keep?1:0)-before)*t;flag.setTranslationY(-dp(5)*(float)Math.sin(Math.PI*t));flag.invalidate();},null);
            bookmark.setText(keep?"Unsave":"Save");styleButton(bookmark,ui.hue,keep);bookmark.setSelected(keep);fx.pop(bookmark);
        });bookmark.setSelected(saved(m));styleButton(bookmark,ui.hue,saved(m));add(actions,bookmark,0,48,1);gap(actions,8);
        View remove=icon("Delete",danger());remove.setContentDescription("Remove from Iris");
        click(remove,()->removeMessage(m));add(actions,remove,48,48,0);gap(card,12);put(card,actions,48);
        card.setTag("player");put(page,card,-2);enter(card);fx.sweep(card,ui.hue);
        AudioGlyph glyph=new AudioGlyph(this);toggle.addView(glyph);
        Runnable icons=()->{((VoiceTrack)seek).playing=player!=null&&player.isPlaying();seek.invalidate();toggle.setContentDescription(player!=null&&player.isPlaying()?"Pause voicemail":"Play voicemail");glyph.setPlaying(player!=null&&player.isPlaying());};
        icons.run();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){if(user)elapsed.setText(time((int)((long)n*m.duration/1000)));if(user&&player!=null&&!s.isPressed())player.seekTo((int)((long)n*player.getDuration()/1000));}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){if(player!=null)player.seekTo((int)((long)s.getProgress()*player.getDuration()/1000));}
        });
        click(toggle,()->{
            try{
                if(player==null){
                    player=MediaPlayer.create(this,m.audio);
                    if(player==null)throw new IOException();
                    player.setOnCompletionListener(p->{seek.removeCallbacks((Runnable)toggle.getTag());p.seekTo(0);seek.setProgress(0);elapsed.setText(time(0));icons.run();});
                    player.seekTo((int)((long)seek.getProgress()*player.getDuration()/1000));
                    final MediaPlayer current=player;
                    final int duration=Math.max(1,current.getDuration());
                    Runnable ticker=new Runnable(){
                        int second=-1,anchor;long stamp;
                        public void run(){
                            if(player!=current||!seek.isAttachedToWindow())return;
                            long now=SystemClock.uptimeMillis();
                            if(seek.isPressed()){stamp=0;second=-1;}
                            else{
                                if(now-stamp>=125){anchor=current.getCurrentPosition();stamp=now;}
                                int pos=Math.min(duration,anchor+(int)(now-stamp));
                                if(pos/1000!=second){second=pos/1000;fx.timeChange(elapsed,time(second));}
                                seek.setProgress((int)(1000L*pos/duration));
                            }
                            seek.postOnAnimation(this);
                    }};toggle.setTag(ticker);
                }
                Runnable tick=(Runnable)toggle.getTag();seek.removeCallbacks(tick);
                if(player.isPlaying())player.pause();else{player.start();markPlayed(m);seek.postOnAnimation(tick);}
                icons.run();
            }catch(Exception e){stop();icons.run();toast("Audio unavailable. Try importing a local copy.");}
        });
    }
    void options(Message m){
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
    void removeMessage(Message m){
                sheet().setMessage("Remove this message from Iris? The original source is unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(a,b)->{
                    stop();messages.remove(m);
                    Set<String> files=new HashSet<>(prefs.getStringSet("imports",Collections.emptySet()));
                    boolean local=files.remove(m.key);
                    String meta="mail-"+m.key.substring(1);
                    String original=prefs.getString(meta,null);
                    SharedPreferences.Editor editor=prefs.edit().putStringSet("imports",files).putBoolean("hide"+m.key,true).putLong("undoTime"+m.key,System.currentTimeMillis());
                    if(m.key.startsWith("b"))editor.remove(meta);editor.apply();
                    View folding=selected==m?page.findViewWithTag("player"):null;
                    if(selected==m)selected=null;
                    if(folding!=null&&fx.rich()){
                        expandPanel(folding,0,true,()->{if(!isDestroyed()&&tab==0&&folding.getParent()==page)render();});
                    }else render();
                    fx.result("Removed from Iris",()->{
                        Set<String> restored=new HashSet<>(prefs.getStringSet("imports",Collections.emptySet()));
                        if(local)restored.add(m.key);
                        SharedPreferences.Editor edit=prefs.edit().remove("hide"+m.key).remove("undoTime"+m.key).putStringSet("imports",restored);
                        if(m.key.startsWith("b")&&original!=null)edit.putString(meta,original);edit.apply();
                        messages.removeIf(v->v.key.equals(m.key));messages.add(m);messages.sort((x,y)->Long.compare(y.date,x.date));
                        filter=0;selected=m;if(tab==0)render();
                    });
                    if(local||m.key.startsWith("b"))new Handler(Looper.getMainLooper()).postDelayed(()->{
                        if(prefs.getBoolean("hide"+m.key,false)&&System.currentTimeMillis()-prefs.getLong("undoTime"+m.key,0)>=6900)new File(getFilesDir(),m.key).delete();
                    },7000);
                }).show();
    }
    void preview(String id){preview(id,false);}
    void preview(String id,boolean sample){if(Calls.current!=null){toast("Finish the current call before previewing");return;}startActivity(new Intent(this,Phone.class).putExtra("demo",id).putExtra("samplePhoto",sample));}
    void edit(String id){
        LinearLayout form=form();
        String original=id==null?null:name(id);
        EditText n=new EditText(this),num=new EditText(this);n.setHint("Full name");num.setHint("Phone number");
        n.setSingleLine();num.setInputType(3);input(form,n,"Name","Full name");input(form,num,"Phone number","+91 …");
        if(id!=null){
            if(prefs.contains(ContactImport.link(id))){
                TextView hint=text("Linked to phone contacts. Editing the name keeps it local to Iris.",13,SUB,false);
                hint.setSingleLine(false);put(form,hint,-2);
            }
            n.setText(original);num.setText(id);num.setEnabled(false);
            gap(form,8);put(form,button("Preview incoming call",()->preview(id)),46);
            if(photo(id).exists()){
                gap(form,6);TextView remove=button("Remove photo",()->{
                    if(!photo(id).delete()){toast("Photo could not be removed");return;}
                    cache.remove(id);render();form.getChildAt(form.getChildCount()-1).setVisibility(View.GONE);toast("Photo removed");
                });remove.setTextColor(danger());put(form,remove,48);
            }
        }
        AlertDialog dlg=sheet().setTitle(id==null?"New card":"Contact card").setView(scroll(form))
            .setNegativeButton("Cancel",null).setNeutralButton(id!=null&&photo(id).exists()?"Change photo":"Add photo",null).setPositiveButton("Save",null).show();
        for(int i:new int[]{-1,-3}){
            dlg.getButton(i).setOnClickListener(v->{
                String key=id==null?android.telephony.PhoneNumberUtils.normalizeNumber(num.getText().toString()):id;
                String nm=n.getText().toString().trim();
                if(nm.isEmpty()||key.length()<2){toast("Enter a name and phone number");return;}
                Set<String> all=ids();all.add(key);
                SharedPreferences.Editor saved=prefs.edit().putStringSet("people",all);
                if(!nm.equals(original))saved.putString("name"+key,nm).remove(ContactImport.link(key));
                saved.apply();
                dlg.dismiss();render();
                if(i==-3){editing=key;pick("image/*",1);}
            });
        }
    }
    void pick(String type,int code){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type),code);}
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
        org.json.JSONArray recent=Replies.history(prefs);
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
        if(code==90){if(result==RESULT_OK&&data!=null&&data.getData()!=null)tools.importWave(data.getData());return;}
        if(code==89){
            importer.start();render();
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&tab==1&&detail==null)
                sheet().setTitle("Import phone contacts?").setMessage("Choose the numbers to add to Iris.").setPositiveButton("Choose",(d,i)->importer.open()).setNegativeButton("Later",null).show();
            return;
        }
        if(code==3){if(isDialer()){toast("Iris is your phone app");render();carrier.opened();}return;}
        if(result!=RESULT_OK||data==null||data.getData()==null||editing==null)return;
        importFile(code,data.getData());
    }
    void importFile(int code,Uri uri){
        String id=editing;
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
                    if(!tmp.renameTo(photo(id)))throw new IOException();cache.remove(id);
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
                        byte[] buf=new byte[16384];int len;long total=0;
                        while((len=in.read(buf))!=-1){if((total+=len)>100000000)throw new IOException();out.write(buf,0,len);}
                    }
                    if(duration(Uri.fromFile(tmp))<1)throw new IOException();
                    String k="i"+System.currentTimeMillis();if(!tmp.renameTo(new File(getFilesDir(),k)))throw new IOException();
                    Set<String> files=new HashSet<>(prefs.getStringSet("imports",Collections.emptySet()));files.add(k);
                    prefs.edit().putStringSet("imports",files).putString(k,id).apply();
                }
                runOnUiThread(()->{if(code==2){filter=0;selected=null;load();}render();});
            }catch(Exception e){runOnUiThread(()->toast(code==1?"Unable to open image":"Choose audio at least 1 second long and under 100 MB"));}
            finally{if(tmp!=null)tmp.delete();}
        }).start();
    }
    boolean isDialer(){return getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);}
    void settings(){
        String[] choices={"Preview incoming call","Device voicemail",isDialer()?"Phone app settings":"Set as default phone app","Call carrier voicemail","Import audio","Missed call drafts"};
        sheet().setTitle("Iris").setItems(choices,(d,i)->{
            if(i==0)preview("Iris");
            if(i==1)carrier.show();
            if(i==2){
                if(isDialer())startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
                else setup();
            }
            if(i==3){
                if(!isDialer()){toast("Hold 1 in your default phone app to reach voicemail.");return;}
                call(Uri.fromParts("voicemail","",null));
            }
            if(i==4)chooseImport();
            if(i==5)new Replies(this).show();
        }).show();
    }
    void setup(){
        sheet().setTitle("Use Iris for phone calls?")
            .setMessage("This test build will handle incoming and outgoing calls. Enable call notifications. You can switch back in Android’s Default apps settings. Carrier messages depend on your provider.")
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->{
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
                else role();
            }).show();
    }
    public void onRequestPermissionsResult(int req,String[] perms,int[] results){
        super.onRequestPermissionsResult(req,perms,results);
        if(req==82){
            if(results.length>0&&results[0]==0){render();toast("Access granted. Retry your selection.");}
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
