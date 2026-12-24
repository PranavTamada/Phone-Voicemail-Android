package app.iris;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.text.*;
import android.telecom.*;
import android.net.Uri;
import java.util.*;
import org.json.*;

class Pages extends StatusPage {
    int prior;
    LinearLayout contactList;
    String query="";
    int contactLimit=60;
    String detail;
    long renderedLog;
    static String[] tabs={"Voicemail","Contacts","Keypad","Status","Calls","Settings"};
    /** Pages that are opened from Settings, or are Settings. They have a Back arrow and no place in the dock. */
    static boolean side(int tab){return tab==5||tab==3;}
    static int revealY=-1;
    boolean launched;
    GlassDock dock;
    int contactScroll;
    ScrollView keypad;EditText keypadField;int driftId;
    float downX,downY;
    boolean possible,sliding,pulling;
    View origin;
    boolean excluded(View v,int x,int y){
        Rect bounds=new Rect();if(!v.getGlobalVisibleRect(bounds)||!bounds.contains(x,y))return false;
        if(v instanceof EditText||v instanceof HorizontalScrollView||v instanceof SeekBar||v instanceof Switch)return true;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)if(excluded(g.getChildAt(i),x,y))return true;
        }
        return false;
    }
    public boolean dispatchTouchEvent(MotionEvent e){
        if(m==null||m.page==null||dock==null)return super.dispatchTouchEvent(e);
        int a=e.getActionMasked();float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
        if(a==0){
            downX=e.getRawX();downY=e.getRawY();sliding=pulling=false;
            origin=m.page;
            possible=e.getX()>dp(24)&&e.getX()<stage.getWidth()-dp(24)&&e.getY()<root.getHeight()-dp(92)
                &&!excluded(origin,(int)downX,(int)downY);
        }else if(possible&&origin==m.page){
            int pos=GlassDock.index(m.tab);
            if(a==2&&!sliding&&!pulling&&Math.hypot(dx,dy)>dp(15)){
                sliding=Math.abs(dx)>1.65f*Math.abs(dy)&&((side(m.tab)||detail!=null)?dx>0:pos>=0);
                pulling=m.tab==0&&dy>Math.abs(dx)*1.6f&&!((View)m.page.getParent()).canScrollVertically(-1)&&m.mail.playback.player==null;
                if(!sliding&&!pulling){possible=false;return super.dispatchTouchEvent(e);}
                MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(3);super.dispatchTouchEvent(cancel);cancel.recycle();
            }
            if(sliding||pulling){
                if(a==2){
                    if(sliding&&fx.rich()){
                        float f=Math.max(-1,Math.min(1,dx/(float)Math.max(1,stage.getWidth())));
                        origin.setTranslationX(f*dp(104));dock.drag=-f;dock.invalidate();
                    }
                    if(pulling){origin.setTranslationY(Math.min(dp(64),Math.max(0,dy*.38f)));pullIndicator(Math.max(0,dy)/dp(105));}
                }else if(a==1||a==3){
                    possible=false;dock.drag=0;dock.invalidate();
                    int next=pos+(dx<0?1:-1);
                    if(sliding&&a==1&&dx>dp(78)&&(detail!=null||side(m.tab)))onBackPressed();
                    else if(sliding&&a==1&&Math.abs(dx)>dp(78)&&pos>=0&&next>=0&&next<GlassDock.ORDER.length)open(GlassDock.ORDER[next]);
                    else{
                        origin.animate().translationX(0).translationY(0).setDuration(motion()?240:0).setInterpolator(Aurora.SPRING).start();
                        if(pulling&&a==1&&dy>=dp(105)){
                            if(m.carrier.permitted()&&m.isDialer())m.carrier.scan(true);
                            else m.carrier.show();
                        }
                    }
                    if(indicator!=null){stage.removeView(indicator);indicator=null;}
                    pulling=sliding=false;
                }
                return true;
            }
        }else if(origin!=m.page&&indicator!=null){stage.removeView(indicator);indicator=null;}
        return super.dispatchTouchEvent(e);
    }
    ProgressBar indicator;
    void pullIndicator(float progress){
        if(indicator==null){
            indicator=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
            indicator.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(V));indicator.setBackground(surface(24));
            FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            p.topMargin=root.getPaddingTop()+dp(6);stage.addView(indicator,p);
        }
        indicator.setAlpha(Math.min(progress,1));indicator.setScaleX(.55f+.45f*Math.min(progress,1));indicator.setScaleY(indicator.getScaleX());
        indicator.setContentDescription(progress>=1?"Release to refresh":"Pull to refresh");
    }
    // Cache only short, local pages. Message lists, people and history always read current data.
    ScrollView statusCache,emptyCache;
    boolean navigating,observing;
    String statusKey;
    final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->clearScreens();
    void clearScreens(){statusCache=emptyCache=null;}
    public void onPause(){
        if(observing){prefs.unregisterOnSharedPreferenceChangeListener(changes);observing=false;}
        clearScreens();super.onPause();
    }
    void open(int i){
        if(i==5&&!side(m.tab))prior=m.tab;
        int diff=GlassDock.index(i)-GlassDock.index(m.tab);
        detail=null;m.tab=i;navigating=true;try{m.render();}finally{navigating=false;}
        if(motion()){
            float direction=diff==0?0:Math.signum(diff);
            View page=m.page;float delta=direction*dp(55)*fx.gain();
            page.setAlpha(.16f);page.setTranslationX(delta);
            page.animate().alpha(1).translationX(0).setDuration(fx.rich()?335:150).setInterpolator(IrisMotion.OUT).start();
            int ticket=++driftId;
            if(stage.getBackground()==sky&&!ui.black&&fx.rich()){
                float amount=direction*.24f*fx.gain();
                fx.run(page,570,IrisMotion.OUT,t->{if(ticket==driftId){sky.drift=amount*(1-t);sky.invalidateSelf();}},null);
            }else sky.drift=0;
        }
        if(i==0)m.carrier.opened();
    }
    public void onBackPressed(){
        if(detail!=null){
            String old=detail;View source=heroImage;detail=null;
            int[] pos=new int[2];if(source!=null)source.getLocationInWindow(pos);
            m.render();ScrollView sc=(ScrollView)m.page.getParent();
            sc.post(()->sc.scrollTo(0,contactScroll));
            fx.ready(sc,()->{
                sc.scrollTo(0,contactScroll);
                View target=contactList.findViewWithTag("photo"+old);
                if(source!=null&&target!=null&&fx.rich())morph(target,pos,source.getWidth(),source.getHeight(),true);
            });
        }else if(m.tab==3)open(5);
        else if(m.tab==5)open(side(prior)?0:prior);else if(m.tab!=0)open(0);else super.onBackPressed();
    }
    public void onResume(){
        super.onResume();
        if(m.tab==4&&prefs.getLong("lastEvent",0)!=renderedLog)m.render();
        if(m.tab==0&&prefs.getInt("replyRev",0)!=replyRev)m.render();
    }
    int replyRev;
    Object systemBack;
    @android.annotation.TargetApi(34)
    void updateBack(){
        android.window.OnBackInvokedDispatcher dispatcher=getOnBackInvokedDispatcher();
        if(systemBack!=null&&m.tab!=0)return;
        if(systemBack!=null){dispatcher.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)systemBack);systemBack=null;}
        if(m.tab==0&&detail==null)return;
        android.window.OnBackAnimationCallback callback=new android.window.OnBackAnimationCallback(){
            public void onBackStarted(android.window.BackEvent event){m.page.animate().cancel();}
            public void onBackProgressed(android.window.BackEvent event){
                if(!fx.rich())return;
                float t=event.getProgress();
                m.page.setTranslationX((event.getSwipeEdge()==0?1:-1)*t*dp(70));
                m.page.setScaleX(1-t*.065f);m.page.setScaleY(1-t*.065f);m.page.setAlpha(1-.25f*t);
            }
            public void onBackCancelled(){m.page.animate().translationX(0).scaleX(1).scaleY(1).alpha(1).setDuration(motion()?220:0).setInterpolator(IrisMotion.OUT).start();}
            public void onBackInvoked(){onBackPressed();}
        };
        systemBack=callback;dispatcher.registerOnBackInvokedCallback(0,callback);
    }
    private String shownPage="";
    void shell(){
        if(Build.VERSION.SDK_INT>=34)updateBack();
        m.stop();
        // Redrawing the page already on screen keeps the reader's place. Moving to a page starts at its top.
        String showing=m.tab+"|"+detail;
        int place=0;
        if(root.getChildCount()>0){
            if(!navigating && showing.equals(shownPage))place=root.getChildAt(0).getScrollY();
            m.page.animate().cancel();root.removeViewAt(0);
        }
        shownPage=showing;
        r.resolve();scene(r.active);
        stage.setBackground(m.tab==4?new ColorDrawable(ui.base):sky);
        if(!observing){prefs.registerOnSharedPreferenceChangeListener(changes);observing=true;}
        if(!navigating)clearScreens();
        boolean empty=m.tab==0&&m.filter==0&&m.messages.isEmpty()&&m.mail.inbox.search.isEmpty();
        String key=m.tab==3?r.active+"|"+r.end+"|"+r.manual()+"|"+audience+"|"+System.currentTimeMillis()/60000:null;
        ScrollView reuse=null;
        if(m.tab==2&&keypad!=null&&keypadField.getText().toString().equals(m.dial))reuse=keypad;
        if(empty)reuse=emptyCache;
        if(m.tab==3&&key.equals(statusKey))reuse=statusCache;
        if(reuse!=null){
            m.page=(LinearLayout)reuse.getChildAt(0);
            m.page.setTranslationX(0);m.page.setTranslationY(0);m.page.setAlpha(1);
            m.page.setScaleX(1);m.page.setScaleY(1);
            root.addView(reuse,0);reuse.scrollTo(0,0);dock.selectTab(m.tab);
            if(m.tab==3&&heroMotion!=null&&fx.rich())heroMotion.run();
            if(empty&&fx.rich())m.animateEmpty(m.page.findViewWithTag("emptyIcon"));
            return;
        }
        ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);sc.setFillViewport(true);
        LinearLayout page=m.page=box(false);pad(page,Aurora.GUTTER,12);sc.addView(page);root.addView(sc,0,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout top=box(true);
        if(side(m.tab)||detail!=null){add(top,tool("Back","Back",this::onBackPressed),48,48,0);gap(top,10);}
        String title=detail!=null?"Contact":tabs[m.tab];
        TextView label=text(title,Aurora.DISPLAY,INK,true);label.setLetterSpacing(-.035f);
        label.setAutoSizeTextTypeUniformWithConfiguration(19,33,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout headings=box(false);
        TextView brand=mono("IRIS",11,V);brand.setLetterSpacing(.32f);
        LinearLayout wordmark=box(true);View sign=icon("Motion",V);
        sign.setImportantForAccessibility(2);add(wordmark,sign,29,29,0);gap(wordmark,4);add(wordmark,brand,-2,20,0);
        if(!launched){fx.symbol(brand);launched=true;}put(headings,wordmark,22);put(headings,label,46);add(top,headings,0,-2,1);
        
        if(m.tab==1&&detail==null){add(top,tool("Add","New contact",m.directory::add),48,48,0);gap(top,1);}
        if(m.tab==0||m.tab==4||m.tab==1&&detail==null){add(top,tool("More",m.tab==0?"Search and manage voicemail":m.tab==1?"More for contacts":"Search and filter calls",this::more),48,48,0);gap(top,1);}
        if(!side(m.tab))add(top,tool("Settings","Settings",()->open(5)),48,48,0);
        put(page,top,-2);gap(page,18);
        if(m.tab==0 && detail==null)VoicemailScreens.card(m);
        switch(m.tab){
            case 0:if(empty)emptyCache=sc;else emptyCache=null;replyRev=prefs.getInt("replyRev",0);m.inbox();break;
            case 1:contacts();break;
            case 2:keypad=sc;keypadView();break;
            case 3:statusPage();statusKey=key;statusCache=sc;break;
            case 4:history();break;
            default:preferences();
        }
        if(place>0){
            int back=place;
            sc.post(()->sc.scrollTo(0,back));
        }
        gap(page,18);
        if(dock==null){
        LinearLayout footer=box(false);pad(footer,16,10);
        GlassDock nav=dock=new GlassDock(this);nav.setBackground(glass(16));pad(nav,5,3);nav.setElevation(dp(4));
        for(int i:GlassDock.ORDER){
            int j=i,c=m.tab==i?ui.accent():SUB;LinearLayout item=box(false);item.setGravity(17);
            View icon=icon(i==1?"Cards":i==4?"History":tabs[i],c);icon.setImportantForAccessibility(2);
            add(item,icon,44,30,0);
            TextView t=center(tabs[i],13,c,true);
            t.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);put(item,t,24);item.setSelected(i==m.tab);item.setContentDescription(tabs[i]);
            click(item,()->open(j));add(nav,item,0,62,1);
        }
        put(footer,nav,-2);put(root,footer,-2);
        }
        dock.selectTab(m.tab);
        if(revealY>=0&&m.tab==5){
            int y=revealY;revealY=-1;
            fx.ready(root,()->{
                Rect clip=new Rect();
                fx.run(root,460,IrisMotion.OUT,t->{
                    clip.set(0,(int)(y*(1-t)),root.getWidth(),(int)(y+(root.getHeight()-y)*t));
                    root.setClipBounds(clip);
                },()->root.setClipBounds(null));
            });
        }
    }
    LinearLayout group;
    void prefGroup(String title){
        if(group!=null)gap(m.page,18);
        TextView header=caption(title);header.setAccessibilityHeading(true);put(m.page,header,32);
        group=box(false);group.setBackground(glass(18));pad(group,12,4);put(m.page,group,-2);
    }
    void pref(String glyph,String label,String note,Runnable action){
        if(group.getChildCount()>0){
            LinearLayout edge=box(true);gap(edge,46);add(edge,m.line(),0,1,1);put(group,edge,1);
        }
        LinearLayout row=box(true);boolean danger=glyph.equals("Delete");
        int tone=danger?danger():glyph.equals("Photo")||glyph.equals("Motion")||glyph.equals("Chat")?(ui.light?V:ui.gleam):V;
        View symbol=icon(glyph,tone);symbol.setImportantForAccessibility(2);symbol.setBackground(disc(1,tone,true));
        add(row,symbol,35,35,0);gap(row,11);
        LinearLayout copy=box(false);
        wrap(copy,label,15,danger?danger():INK);
        ((TextView)copy.getChildAt(0)).setTypeface(Typeface.create("sans-serif-medium",0));
        if(note!=null){gap(copy,2);wrap(copy,note,13,SUB);}
        add(row,copy,0,-2,1);
        View arrow=icon("Chevron",SUB);arrow.setImportantForAccessibility(2);
        add(row,arrow,26,32,0);
        click(row,action);pad(row,0,9);row.setMinimumHeight(dp(62));put(group,row,-2);
    }
    void chooseTheme(){
        LinearLayout list=box(false);pad(list,12,5);
        ScrollView viewport=scroll(list);
        AlertDialog chooser=sheet().setTitle("Theme").setView(viewport).setNegativeButton("Cancel",null).create();
        View selected=null;
        for(int pair=0;pair<=12;pair++){
            if(pair==0)put(list,caption("Iris originals"),31);
            if(pair==2){
                LinearLayout labels=box(true);
                add(labels,caption("Dark"),0,31,1);gap(labels,8);add(labels,caption("Light"),0,31,1);put(list,labels,31);
            }
            int left=pair==0?0:pair==1?2:3+(pair-2)*2;
            LinearLayout row=box(true);
            int count=pair==1?1:2;
            for(int j=0;j<count;j++){
                int choice=left+j;
                int[] colors=Aurora.colors[choice];
                boolean active=choice==ui.index;
                LinearLayout cell=box(false);cell.setGravity(Gravity.CENTER_VERTICAL);pad(cell,10,7);
                GradientDrawable paper=bg(13,colors[0],colors[1]);
                paper.setStroke(active?dp(2):1,active?colors[2]:ui.border);cell.setBackground(paper);
                LinearLayout samples=box(true);
                for(int swatch:colors){
                    View chip=new View(this);GradientDrawable tile=bg(5,swatch);
                    tile.setStroke(1,0x55aaaaaa);chip.setBackground(tile);
                    add(samples,chip,16,16,0);gap(samples,3);
                }
                add(samples,new Space(this),0,1,1);
                int fg=Color.luminance(colors[0])>.5f?colors[3]:Color.WHITE;
                if(active){add(samples,center("✓",15,fg,true),20,22,0);selected=row;}
                put(cell,samples,22);gap(cell,3);
                TextView label=text(Aurora.themes[choice],13,fg,true);label.setSingleLine(false);
                put(cell,label,-2);cell.setMinimumHeight(dp(71));
                cell.setSelected(active);cell.setContentDescription(Aurora.themes[choice]);
                click(cell,()->{
                    chooser.dismiss();if(choice==ui.index)return;
                    revealY=fx.rich()?stage.getHeight()/2:-1;
                    prefs.edit().putInt("theme",choice).apply();recreate();
                });
                if(j==1)gap(row,8);
                add(row,cell,0,-2,1);
            }
            put(list,row,-2);gap(list,8);
        }
        chooser.show();
        View anchor=selected;
        if(anchor!=null)viewport.post(()->viewport.scrollTo(0,Math.max(0,anchor.getTop()-viewport.getHeight()/3)));
    }
    /** The rare settings stay folded until they are asked for. */
    boolean advanced;
    void preferences(){
        group=null;
        prefGroup("Calls");
        pref("Phone","Phone app",m.isDialer()?"Iris is your phone app":"Make Iris your phone app",this::phoneSetup);
        pref("Phone","Call settings","SIM, reading out names, quiet hours",m.tools::settings);
        pref("Chat","Quick replies","Texts for calls you decline",m.tools::quickReplies);
        pref("Delete","Blocked numbers",null,()->{
            try{startActivity(getSystemService(TelecomManager.class).createManageBlockedNumbersIntent());}catch(Exception e){toast("Make Iris your phone app first");}
        });
        prefGroup("Voicemail");
        if(Voicemail.device())pref("Voicemail","How long it rings","Iris answers "+VoicemailScreens.automaticState(m).toLowerCase(Locale.ROOT),()->VoicemailScreens.automatic(m));
        else pref("Motion","Greetings",null,m.mail.greetings::show);
        pref("Settings","Backup, lock and storage",null,m.mail.settings::storage);
        prefGroup("Look");
        pref("Theme","Theme",Aurora.themes[ui.index],this::chooseTheme);
        pref("Motion","Movement",IrisMotion.modes[fx.mode],()->select("Movement",Arrays.asList(IrisMotion.modes),IrisMotion.modes[fx.mode],n->{
            fx.stop();fx.mode=Arrays.asList(IrisMotion.modes).indexOf(n);prefs.edit().putInt("motion",fx.mode).apply();m.render();
            fx.sweep(dock,ui.hue);
        }));
        prefGroup("More");
        pref("Settings",advanced?"Hide advanced settings":"Advanced","Rarely needed",()->{advanced=!advanced;m.render();});
        if(advanced){
            prefGroup("Voicemail details");
            pref("Settings","Voicemail settings","Silence, recording and callers",m.mail.settings::show);
            if(Voicemail.device())pref("Voicemail","Voicemail status","Checks, restarts and Stop voicemail",()->VoicemailScreens.settings(m));
            pref("Motion","Schedules","Other greetings for people and times",m.mail.rules::show);
            pref("Voicemail","Voicemail of this phone",m.carrier.summary(),m.carrier::show);
            pref("Voicemail","Call carrier voicemail","Your network's own mailbox",m::carrierCall);
            pref("Voicemail","Import audio","Add a recording to your messages",m::chooseImport);
            prefGroup("Calls and contacts");
            pref("Settings","Phone setup","The first steps again",m.guide::open);
            pref("Phone","Speed dial","Hold a keypad digit to call",m.tools::speedDial);
            pref("Chat","Missed call drafts","Reminders and prepared texts",()->new Replies(m).show());
            pref("Cards","Caller names",checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0?"Uses your phone contacts":"Allow access to phone contacts",()->{
                if(m.directory.permission(android.Manifest.permission.READ_CONTACTS,82))toast("Caller names are on");
            });
            pref("Delete","Clear call list","Only the calls that Iris lists",()->sheet().setMessage("Clear the call list of Iris? Your messages and the phone's own list stay.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{
                prefs.edit().remove("events").putLong("lastEvent",System.currentTimeMillis()).apply();toast("Call list cleared");
            }).show());
            prefGroup("Status and tests");
            pref("Status","Status",r.active,()->open(3));
            pref("Light","Colour of the status",r.active,()->tints(r.active));
            pref("Settings","Phone diagnostics","What this phone allows",m.checks::show);
        }
        group=null;put(m.page,mono("IRIS   /   "+Capabilities.VERSION,12,SUB),56);
    }
    void tints(String s){
        LinearLayout l=box(false);pad(l,18,8);
        ScrollView sc=new ScrollView(this);sc.addView(l);
        AlertDialog d=sheet().setTitle(s+" · Colour").setView(sc).setNegativeButton("Cancel",null)
            .setNeutralButton("Reset",(a,b)->{prefs.edit().remove("tint."+s).apply();m.render();}).create();
        for(int i=0;i<Aurora.names.length;i++){
            int j=i;LinearLayout row=box(true);View dot=new View(this);dot.setBackground(bg(4,Aurora.palette[i]));
            add(row,dot,21,21,0);gap(row,14);boolean selected=Aurora.color(prefs,s)==Aurora.palette[i];
            row.setSelected(selected);add(row,text(Aurora.names[i],16,INK,selected),0,48,1);
            if(selected)add(row,center("✓",18,V,true),32,48,0);
            click(row,()->{prefs.edit().putInt("tint."+s,Aurora.palette[j]).apply();d.dismiss();m.render();if(fx.rich())fx.bloom(Aurora.palette[j],stage.getWidth()*.2f,stage.getHeight()/2f,false);});put(l,row,49);
        }
        d.show();
    }
    void contacts(){
        if(detail!=null){contactDetail(detail);return;}
        EditText e=new EditText(this);e.setHint("Search names or numbers");e.setSingleLine();e.setTextSize(16);e.setHintTextColor(SUB);
        e.setTextColor(INK);e.setBackground(null);pad(e,3,0);e.setText(query);
        e.setOnFocusChangeListener((x,focus)->{
            if(fx.rich())((View)x.getParent()).animate().scaleX(focus?1.025f:1).scaleY(focus?1.045f:1).setDuration(240).setInterpolator(Aurora.SPRING).start();
        });
        LinearLayout search=box(true);search.setBackground(glass(25));pad(search,7,0);
        View lens=icon("Search",SUB);lens.setImportantForAccessibility(2);add(search,lens,40,48,0);
        add(search,e,0,52,1);put(m.page,search,52);
        e.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable s){query=s.toString();contactLimit=60;drawContacts();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        if(ids().isEmpty()){
            TextView importPeople=button("Import phone contacts",()->m.importer.open());importPeople.setTag("importer");
            styleButton(importPeople,ui.hue,true);gap(m.page,8);put(m.page,importPeople,48);
        }
        contactList=box(false);put(m.page,contactList,-2);drawContacts();
    }
    /** Everything rare about the page in front. */
    void more(){
        if(m.tab==0){if(m.mail.available())m.mail.inbox.menu();return;}
        if(m.tab==1){
            m.mail.choose("Contacts",Arrays.asList("Import phone contacts","Update names from the phone","Contacts of phone accounts","Find duplicates"),i->{
                if(i==0)m.importer.open();
                if(i==1)m.importer.updateNames();
                if(i==2)PhoneContacts.open(m);
                if(i==3)m.directory.duplicates();
            });
            return;
        }
        m.mail.choose("Calls",Arrays.asList("Search",RecentCalls.missedOnly?"Show all calls":"Show missed calls only","Older calls of this phone"),i->{
            if(i==0)RecentCalls.find(m);
            if(i==1){RecentCalls.missedOnly=!RecentCalls.missedOnly;m.render();}
            if(i==2)m.tools.history();
        });
    }
    String lastFav;
    void drawContacts(){
        HashMap<Object,Integer> old=new HashMap<>();
        for(int i=0;i<contactList.getChildCount();i++){
            View v=contactList.getChildAt(i);if(v.getTag()!=null)old.put(v.getTag(),v.getTop());
        }
        int sequence=0;
        contactList.removeAllViews();ArrayList<String> ids=new ArrayList<>(ids());
        ids.removeIf(id->!name(id).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))&&!id.contains(query));
        ids.sort(Comparator.comparing(this::name,String.CASE_INSENSITIVE_ORDER));
        LinearLayout strip=box(true);
        for(String id:ids)if(prefs.getBoolean("fav"+id,false)){
            LinearLayout tile=box(false);tile.setBackground(glass(22));pad(tile,7,7);
            View v=avatar(id,34,17);put(tile,v,116);gap(tile,4);put(tile,center(name(id),15,INK,true),27);
            click(tile,()->reveal(id,v));add(strip,tile,134,-2,0);gap(strip,10);
        }
        if(strip.getChildCount()>0){
            gap(contactList,16);put(contactList,caption("Favourites"),30);
            HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);scroll.addView(strip);put(contactList,scroll,-2);
        }
        gap(contactList,16);put(contactList,caption("Contacts  /  "+ids.size()),30);
        if(ids.isEmpty()){
            gap(contactList,24);put(contactList,center(query.isEmpty()?"Your contact cards appear here":"No matching contacts",16,SUB,false),56);
            put(contactList,button("Add contact",m.directory::add),50);
        }
        for(String id:ids.subList(0,Math.min(contactLimit,ids.size()))){
            LinearLayout row=box(true);View pic=avatar(id,20,18);pic.setTag("photo"+id);add(row,pic,54,54,0);gap(row,13);
            LinearLayout info=box(false);put(info,lines(text(name(id),17,INK,true)),-2);put(info,lines(mono(id,12,SUB)),-2);
            add(row,info,0,-2,1);
            View fav=icon("Star",prefs.getBoolean("fav"+id,false)?ui.gleam:SUB);fav.setContentDescription(prefs.getBoolean("fav"+id,false)?"Unfavourite":"Favourite");
            fav.setSelected(prefs.getBoolean("fav"+id,false));
            if(id.equals(lastFav)){fx.ready(fav,()->fx.pop(fav));lastFav=null;}
            click(fav,()->{lastFav=id;toggleFav(id);drawContacts();});add(row,fav,48,48,0);
            View phone=icon("Phone",ui.accent());click(phone,()->m.call(Uri.fromParts("tel",id,null)));add(row,phone,48,48,0);
            row.setTag("row"+id);row.setMinimumHeight(dp(78));
            if(sequence++<9&&fx.rich()){
                Integer from=old.get(row.getTag());
                if(from==null)fx.appear(row,sequence*24,14);
                else fx.ready(row,()->{row.setTranslationY(Math.max(-dp(160),Math.min(dp(160),from-row.getTop())));row.animate().translationY(0).setDuration(310).setInterpolator(IrisMotion.OUT).start();});
            }
            row.setOnLongClickListener(v->{m.edit(id);return true;});click(row,()->reveal(id,pic));put(contactList,row,-2);put(contactList,m.line(),1);
        }
        if(ids.size()>contactLimit)put(contactList,button("Show more",()->{contactLimit+=60;drawContacts();}),48);
    }
    void toggleFav(String id){prefs.edit().putBoolean("fav"+id,!prefs.getBoolean("fav"+id,false)).apply();}
    void reveal(String id,View v){
        int[] pos=new int[2];v.getLocationInWindow(pos);int w=v.getWidth(),h=v.getHeight();
        contactScroll=((ScrollView)m.page.getParent()).getScrollY();
        detail=id;m.render();morph(heroImage,pos,w,h,false);
    }
    void morph(View target,int[] pos,int w,int h,boolean back){
        if(!fx.rich()||w<1||h<1)return;
        Runnable start=()->{
            int[] to=new int[2];target.getLocationInWindow(to);
            target.setPivotX(0);target.setPivotY(0);
            float sx=w/(float)Math.max(1,target.getWidth()),sy=h/(float)Math.max(1,target.getHeight());
            fx.run(target,back?345:460,IrisMotion.FLOW,t->{
                float f=1-t;
                target.setTranslationX((pos[0]-to[0])*f);target.setTranslationY((pos[1]-to[1])*f);
                target.setScaleX(1+(sx-1)*f);target.setScaleY(1+(sy-1)*f);
                target.setAlpha(.62f+.38f*t);
                if(target.getBackground() instanceof GradientDrawable){
                    ((GradientDrawable)target.getBackground()).setCornerRadius(dp(9)+(back?f:t)*dp(6));target.invalidateOutline();
                }
            },()->{target.setPivotX(target.getWidth()/2f);target.setPivotY(target.getHeight()/2f);});
        };
        if(back)start.run();else fx.ready(target,start);
    }
    View heroImage;
    void contactDetail(String id){
        FrameLayout card=new Facet.Panel(this);card.setBackground(bg(15,ui.card));card.setClipToOutline(true);
        heroImage=card;boolean photoPresent=hasPhoto(id);
        if(photoPresent){
            View photo=avatar(id,90,30);card.addView(photo);
            if(fx.rich()){
                photo.setScaleX(1.12f);photo.setScaleY(1.12f);
                ((ScrollView)m.page.getParent()).setOnScrollChangeListener((v,x,y,oldX,oldY)->
                    photo.setTranslationY(Math.min(photo.getHeight()*.055f,Math.max(0,y*.18f))));
            }
        }
        else{
            card.setBackground(surface(Aurora.PANEL));
            LinearLayout identity=box(false);pad(identity,12,18);add(identity,avatar(id,29,45),82,82,0);gap(identity,8);
            put(identity,lines(center(name(id),24,INK,true)),-2);
            TextView num=mono(id,14,SUB);num.setGravity(17);put(identity,num,28);card.addView(identity);put(m.page,card,-2);
        }
        if(photoPresent){
        Bitmap image=portraits.cached(id,portraitSize(true));int tint=image==null?ui.hue:Aurora.sample(image);
        if(image!=null)sky.shift(tint);
        LinearLayout overlay=box(false);overlay.setGravity(Gravity.BOTTOM);pad(overlay,20,20);
        GradientDrawable g=bg(15,0x00000000,Aurora.alpha(tint,34),0xfa05060a);g.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);overlay.setBackground(g);
        put(overlay,lines(text(name(id),30,Aurora.PEARL,true)),-2);put(overlay,mono(id,15,Aurora.PEARL),24);card.addView(overlay);put(m.page,card,Math.min(430,getResources().getConfiguration().screenWidthDp));}
        gap(m.page,16);LinearLayout row=box(true);TextView call=button("Call",()->m.call(Uri.fromParts("tel",id,null)));styleButton(call,V,true);
        add(row,call,0,54,1);gap(row,6);add(row,button("Edit",()->m.edit(id)),0,54,1);gap(row,6);
        TextView share=button("Share",()->ShareSheet.show(m,id,"TEL:"+ShareCard.escape(id)+"\r\n"));
        share.setContentDescription("Share contact");add(row,share,0,54,1);gap(row,6);
        View fav=tool("Star",prefs.getBoolean("fav"+id,false)?"Unfavourite":"Favourite",()->{toggleFav(id);m.render();});
        fav.setSelected(prefs.getBoolean("fav"+id,false));if(prefs.getBoolean("fav"+id,false))fav.setBackground(disc(8,ui.gleam,true));
        add(row,fav,54,54,0);put(m.page,row,54);
        item("Phone profile","Numbers, email, notes and account edits",()->m.directory.profile(id));

        m.directory.reputation(id);
        m.mail.inbox.profile(id);
        item("Status text",r.people.optString(Rules.number(id),"Private reply"),()->caller(id));
        item("Draft a reply",null,()->new Replies(m).compose(Rules.number(id)));
    }
    void history(){
        if(m.isDialer())MissedNotice.seen(m);
        renderedLog=prefs.getLong("lastEvent",0);ArrayList<JSONObject> events=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs.getString("events","[]"));for(int i=0;i<a.length();i++)events.add(a.getJSONObject(i));}catch(Exception ignored){}
        for(InboxItem msg:m.messages)if(msg.local!=null||msg.key.startsWith("v")){
            JSONObject e=new JSONObject();Rules.put(e,"kind","Voicemail");Rules.put(e,"date",msg.date);Rules.put(e,"id",msg.id);Rules.put(e,"sec",msg.duration);Rules.put(e,"key",msg.key);events.add(e);
        }
        events.sort((a,b)->Long.compare(b.optLong("date"),a.optLong("date")));
        // Only a filter that is on is shown. A tap ends it.
        if(RecentCalls.missedOnly)put(m.page,button("Missed calls only · show all",()->{RecentCalls.missedOnly=false;m.render();}),48);
        if(!RecentCalls.search.isEmpty())put(m.page,button("Search · "+RecentCalls.search+" · clear",()->{RecentCalls.search="";m.render();}),48);
        if(events.isEmpty()){
            gap(m.page,56);add(m.page,icon("History",V),78,78,0);put(m.page,center("No calls yet",22,INK,true),54);
            wrap(m.page,"Your calls and voicemails appear here.",15,SUB);
            if(!m.isDialer()){gap(m.page,20);put(m.page,button("Set up incoming calls",this::phoneSetup),50);}return;
        }
        String day="";
        List<JSONObject> rows=RecentCalls.shown(m,events);
        if(rows.isEmpty()&&!events.isEmpty())put(m.page,center("No matching calls",16,SUB,false),56);
        for(JSONObject event:rows){
            String kind=event.optString("kind"),id=lookup(event.optString("id"));
            long ms=event.optLong("date");String date=android.text.format.DateUtils.isToday(ms)?"Today":android.text.format.DateFormat.format("MMM d, yyyy",ms).toString();
            if(!date.equals(day)){day=date;gap(m.page,8);put(m.page,caption(day),40);}
            LinearLayout row=box(true);add(row,avatar(id,17,23),46,46,0);gap(row,12);
            LinearLayout info=box(false);put(info,lines(text(prefs.getString("name"+id,event.optString("caller",id)),17,INK,true)),-2);
            String glyph=kind.equals("Incoming")?"↙  ":kind.equals("Outgoing")?"↗  ":kind.equals("Missed")?"↘  ":"◉  ";
            int color=kind.equals("Missed")?danger():kind.equals("Voicemail")?V:SUB;
            put(info,lines(text(glyph+kind+(event.optInt("count",1)>1?" ("+event.optInt("count")+")":"")+(event.optInt("sec")>0?"   "+time(event.optInt("sec")):""),13,color,false)),-2);add(row,info,0,-2,1);
            add(row,mono(android.text.format.DateFormat.format("h:mm a",ms).toString(),12,SUB),-2,40,0);
            if(event.has("key"))click(row,()->{for(InboxItem msg:m.messages)if(event.optString("key").equals(msg.key))m.selected=msg;m.filter=0;m.mail.inbox.search="";open(0);});
            else if(id.matches("[+0-9 ]+")&&id.length()>1){View phone=icon("Phone",V);click(phone,()->m.call(Uri.fromParts("tel",id,null)));add(row,phone,48,48,0);click(row,()->{m.tab=1;detail=id;m.render();});}
            if(!event.has("key"))row.setOnLongClickListener(v->{RecentCalls.options(m,event);return true;});
            row.setMinimumHeight(dp(76));put(m.page,row,-2);
        }
    }
    void keypadView(){
        EditText field=keypadField=new EditText(this);field.setInputType(3);field.setText(m.dial);field.setSelection(field.length());field.setGravity(17);
        field.setHint("Enter number");field.setHintTextColor(SUB);field.setTextSize(m.dial.isEmpty()?18:33);field.setTextColor(INK);field.setBackground(null);field.setSingleLine();field.setShowSoftInputOnFocus(false);
        field.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable s){boolean erase=m.dial.length()>s.length();m.dial=s.toString();
                if(fx.rich()&&!erase&&s.length()>0){
                    int end=field.getSelectionStart();
                    if(end>0){
                        IrisMotion.Roll cell=new IrisMotion.Roll(null);
                        s.setSpan(cell,end-1,end,33);
                        fx.run(field,175,IrisMotion.OUT,t->{cell.t=t;field.invalidate();},()->s.removeSpan(cell));
                    }
                }
                field.setTextSize(s.length()==0?18:33);}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        add(m.page,new Space(this),1,0,1);
        LinearLayout suggestions=box(false);put(m.page,suggestions,-2);
        LinearLayout display=box(true);
        add(display,new Space(this),48,1,0);add(display,field,0,54,1);
        View del=icon("Erase",SUB);del.setContentDescription("Delete digit");
        click(del,()->{
            int pos=field.getSelectionStart(),end=field.getSelectionEnd();
            if(pos>=0&&end>=0&&pos!=end){field.getText().delete(Math.min(pos,end),Math.max(pos,end));return;}
            if(pos>0){
                if(fx.rich()&&field.getLayout()!=null){
                    float x=field.getLayout().getPrimaryHorizontal(pos-1)+field.getTotalPaddingLeft()-field.getScrollX();
                    TextView ghost=center(field.getText().subSequence(pos-1,pos).toString(),29,INK,false);
                    int u=dp(26);ghost.measure(View.MeasureSpec.makeMeasureSpec(u,1073741824),View.MeasureSpec.makeMeasureSpec(field.getHeight(),1073741824));
                    ghost.layout((int)x,0,(int)x+u,field.getHeight());ViewGroup oldPage=display;oldPage.getOverlay().add(ghost);
                    ghost.setTranslationX(field.getLeft());fx.run(display,205,IrisMotion.OUT,t->{ghost.setTranslationY(field.getTop()+t*dp(21));ghost.setAlpha(1-t);},()->{oldPage.getOverlay().remove(ghost);});
                }
                field.getText().delete(pos-1,pos);
            }
        });del.setOnLongClickListener(v->{field.setText("");return true;});
        add(display,del,48,52,0);put(m.page,display,56);gap(m.page,4);
        String[] letters={"","ABC","DEF","GHI","JKL","MNO","PQRS","TUV","WXYZ","","＋",""};
        int height=keyHeight();
        for(int i=0;i<4;i++){
            LinearLayout row=box(true);
            for(int j=0;j<3;j++){
                int k=i*3+j;String digit="123456789*0#".substring(k,k+1);
                LinearLayout key=box(false);keySurface(key);key.setGravity(17);put(key,center(digit,25,INK,false),32);
                TextView hints=mono(k==0?"":letters[k],10,SUB);hints.setGravity(17);hints.setLetterSpacing(.17f);put(key,hints,15);
                key.setContentDescription(digit+" "+letters[k]);click(key,()->{key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);KeypadTone.play(m,digit.charAt(0));insertDigit(field,digit);});
                if(k==10)key.setOnLongClickListener(v->{
                    TextView zero=(TextView)key.getChildAt(0);zero.setText("+");fx.pop(zero);
                    zero.postDelayed(()->zero.setText("0"),440);
                    insertDigit(field,"+");return true;});
                if(k==0)key.setOnLongClickListener(v->{if(m.isDialer())m.call(Uri.fromParts("voicemail","",null));else toast("Set Iris as default to call voicemail");return true;});
                if(k>=1&&k<=8)key.setOnLongClickListener(v->{SpeedDial.press(m,k+1);return true;});
                add(row,key,0,height,1);
            }
            put(m.page,row,height);
        }
        gap(m.page,8);LinearLayout actions=box(true);
        add(actions,new Space(this),0,1,1);
        View phone=icon("Phone",V);phone.setContentDescription("Place call");phone.setBackground(disc(2,V,true));
        phone.setAlpha(m.dial.isEmpty()?.58f:1);
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int d,int c){}
            public void onTextChanged(CharSequence s,int a,int d,int c){}
            public void afterTextChanged(Editable s){
                m.tools.suggest(suggestions,field);
                phone.animate().alpha(s.length()==0?.58f:1).setDuration(motion()?175:0).start();
                if(s.length()==1)fx.pop(phone);
            }
        });
        click(phone,()->{if(!m.dial.isEmpty())m.call(Uri.fromParts("tel",m.dial,null));else toast("Enter a phone number");});add(actions,phone,56,56,0);
        add(actions,new Space(this),0,1,1);put(m.page,actions,58);
    }
}
