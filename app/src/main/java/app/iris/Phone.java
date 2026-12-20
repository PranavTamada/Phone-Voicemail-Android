package app.iris;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;

public class Phone extends Base {
    String demo,id;
    View instructions,portraitStage;
    
    void backdrop(){
        if(ui.black){stage.setBackgroundColor(Color.BLACK);return;}
        stage.setBackground(new android.graphics.drawable.Drawable(){
            final Paint p=new Paint(3);
            final Shader left=new RadialGradient(0,0,1,Aurora.alpha(ui.brand,ui.light?43:30),0,Shader.TileMode.CLAMP);
            final Shader right=new RadialGradient(0,0,1,Aurora.alpha(ui.gleam,ui.light?53:47),0,Shader.TileMode.CLAMP);
            void glow(Canvas c,Shader shader,float x,float y,float w,float h){
                c.save();c.translate(x,y);c.scale(w,h);p.setShader(shader);c.drawRect(-1,-1,1,1,p);c.restore();
            }
            public void draw(Canvas c){
                float w=getBounds().width(),h=getBounds().height();
                c.drawColor(ui.base);glow(c,left,w*.09f,h*.32f,w*.78f,h*.33f);
                glow(c,right,w*.96f,h*.41f,w*.86f,h*.36f);
            }
            public int getOpacity(){return PixelFormat.OPAQUE;}
            public void setAlpha(int a){}
            public void setColorFilter(ColorFilter f){}
        });
    }
    boolean talking,ended,mute;
    long start;
    int last=-1;
    Call shown;
    String previewPeer="",lastLayout="";
    boolean previewGroup;
    AlertDialog digitsDialog;
    void resetPreview(){previewPeer="";previewGroup=false;mute=false;previewAudio=new CallOutputs(null);}
    static boolean allowAdd(Call c){
        return Calls.service!=null&&Calls.connected(c)&&c==Calls.current&&Calls.service.canAddCall();
    }
    String layoutKey(Call c){
        Call peer=Calls.partner(c,false);
        return c.getDetails().getCallCapabilities()+"|"+Calls.group(c)+"|"+c.getChildren().size()+"|"+allowAdd(c)+"|"+Calls.canMerge(c)
            +"|"+(peer==null?"":Calls.number(peer)+peer.getState()+peer.getDetails().getCallCapabilities());
    }
    void requestMerge(){
        if(demo!=null){
            if(previewPeer.isEmpty()||Calls.current!=null)return;
            previewGroup=true;refresh();return;
        }
        try{if(!Calls.merge(shown))toast("Merge is unavailable for these calls");}
        catch(RuntimeException ex){toast("The phone could not merge these calls");}
    }
    Handler timer=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle b){
        super.onCreate(b);demo=getIntent().getStringExtra("demo");
        if(b!=null && demo!=null){talking=b.getBoolean("talking");ended=b.getBoolean("ended");start=b.getLong("start");previewPeer=b.getString("peer","");previewGroup=b.getBoolean("group");}
        if(Calls.current!=null)demo=null;
        if(demo==null)Calls.screen=this;
        refresh();if(b==null)handleAction(getIntent());
    }
    public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("talking",talking);b.putBoolean("ended",ended);b.putLong("start",start);b.putString("peer",previewPeer);b.putBoolean("group",previewGroup);}
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);if(digitsDialog!=null)digitsDialog.dismiss();resetPreview();setIntent(i);demo=i.getStringExtra("demo");
        if(Calls.current!=null)demo=null;
        if(demo==null){Calls.screen=this;ended=false;last=-1;refresh();handleAction(i);}else{talking=false;ended=false;refresh();}
    }
    void handleAction(Intent i){
        if(demo!=null||shown==null||shown!=Calls.current||i.getData()==null||!Calls.session.equals(i.getData().getSchemeSpecificPart()))return;
        String verb=i.getAction();
        i.setAction(null);i.setData(null);
        if(shown.getState()==Call.STATE_RINGING){
            if("answer".equals(verb))answer(true);
            if("decline".equals(verb))answer(false);
        }else if("end".equals(verb))shown.disconnect();
    }
    public void onDestroy(){closeOutputs();if(Calls.screen==this)Calls.screen=null;timer.removeCallbacksAndMessages(null);super.onDestroy();}
    TextView lastTitle;boolean wasRing,previousMute;
    TextView testBadge;
    void testLabel(){
        if(testBadge==null)return;
        Calls service=Calls.service;
        if(service==null||service.test.target==null||service.test.target!=shown)testBadge.setVisibility(View.GONE);
        else testBadge.setText(service.test.label());
    }
    void answer(boolean yes){
        float x=ox>0?ox:stage.getWidth()/2f,y=oy>0?oy+delta:stage.getHeight()*.7f;
        fx.bloom(yes?ui.accent():danger(),x,y,!yes);
        if(demo==null){
            if(shown==null||shown!=Calls.current)return;
            if(Calls.service!=null)Calls.service.test.cancelWaiting();
            if(yes)shown.answer(VideoProfile.STATE_AUDIO_ONLY);else shown.reject(false,null);
        }else{talking=yes;ended=!yes;start=System.currentTimeMillis();refresh();}
    }
    // A state change can rebuild the card before a decode finishes.
    private SignalTile currentCard;
    private String loadingKey;
    private void bindPhoto(SignalTile card){
        currentCard=card;
        final boolean sample=demo!=null&&getIntent().getBooleanExtra("samplePhoto",false);
        final String key=sample?"sample:fronalpstock":"caller:"+id;
        Bitmap hit=cache.get(key);
        if(hit!=null){loadingKey=null;card.setPortrait(hit);return;}
        if(key.equals(loadingKey))return;
        loadingKey=key;
        final java.io.File file=sample?null:photo(id);
        final int target=dp(140);
        new Thread(()->{
            Bitmap result=null;
            try{
                if(sample||file.isFile()){
                    ImageDecoder.Source source=sample?ImageDecoder.createSource(getResources(),R.raw.fronalpstock):ImageDecoder.createSource(file);
                    result=ImageDecoder.decodeBitmap(source,(decoder,info,src)->{
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        int edge=Math.min(target,Math.min(w,h));
                        float factor=edge/(float)Math.min(w,h);
                        int tw=Math.max(edge,Math.round(w*factor)),th=Math.max(edge,Math.round(h*factor));
                        decoder.setTargetSize(tw,th);
                        int x=(tw-edge)/2,y=(th-edge)/2;
                        decoder.setCrop(new Rect(x,y,x+edge,y+edge));
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                    result.prepareToDraw();
                }
            }catch(java.io.IOException|RuntimeException ignored){result=null;}
            final Bitmap image=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||!key.equals(loadingKey))return;
                loadingKey=null;
                if(image!=null){cache.put(key,image);currentCard.setPortrait(image);}
            });
        },"Iris caller photo").start();
    }
    void renameCaller(String key,String value){
        if(isDestroyed()||isFinishing()||shown!=Calls.current||Calls.group(shown)||!key.equals(id))return;
        if(lastTitle!=null)lastTitle.setText(value);
        if(currentCard!=null)currentCard.setInitials(monogram(value));
    }
    void refresh(){
        if(demo==null){
            Call c=Calls.current;
            if(c==null){finish();return;}
            String layout=layoutKey(c),callerId=lookup(Calls.number(c));
            if(last==c.getState()&&shown==c&&layout.equals(lastLayout)&&java.util.Objects.equals(id,callerId))return;
            if(digitsDialog!=null&&(shown!=c||!Calls.connected(c)))digitsDialog.dismiss();
            lastLayout=layout;
            shown=c;last=c.getState();id=callerId;talking=last!=Call.STATE_RINGING;
            start=c.getDetails().getConnectTimeMillis();
        }else id=demo;
        boolean conference=demo==null?Calls.group(shown):previewGroup;
        boolean inSession=demo==null?Calls.connected(shown):talking;
        Call peer=demo==null?Calls.partner(shown,false):null;
        boolean mergeable=demo==null?Calls.canMerge(shown):!previewPeer.isEmpty()&&!previewGroup;
        boolean addable=demo==null?allowAdd(shown):previewPeer.isEmpty();
        String displayName=conference?"Conference call":demo==null&&Calls.service!=null&&Calls.service.callerName!=null?Calls.service.callerName:name(id);
        int[] prior=new int[2];if(lastTitle!=null)lastTitle.getLocationInWindow(prior);
        boolean transition=wasRing&&talking;
        int[] priorCard=new int[2];
        if(transition&&currentCard!=null)currentCard.getLocationInWindow(priorCard);
        int priorSize=currentCard==null?0:currentCard.getWidth();
        root.removeAllViews();timer.removeCallbacksAndMessages(null);
        if(overlay!=null){root.getOverlay().remove(overlay);overlay=null;}tracking=false;
        boolean ring=!ended&&!talking;wasRing=ring;
        if(ring||ended)closeOutputs();
        audioSlot=null;
        int height=getResources().getConfiguration().screenHeightDp;
        boolean compact=height<(inSession?640:560)||getResources().getConfiguration().fontScale>1.6f;
        while(stage.getChildCount()>1)stage.removeViewAt(0);
        boolean anonymous=id.equals(displayName)&&(!Rules.number(id).isEmpty()||id.matches("[+0-9 ]+")||id.equals("Iris"));
        SignalTile card=new SignalTile(this,conference||anonymous?"":monogram(displayName),ring,ui.brand);
        if(conference){
            card.group=true;
            loadingKey=null;
        }else bindPhoto(card);

        View monogram=!compact&&ring&&fx.rich()?new OrbitScene(this,card):card;
        portraitStage=monogram;instructions=null;backdrop();
        boolean day=ui.light;
        V=ui.accent();INK=ui.ink;SUB=ui.muted;
        if(Build.VERSION.SDK_INT>=30){
            int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(day?mask:0,mask);
        }else getWindow().getDecorView().setSystemUiVisibility(1792|(day?8208:0));
        
        LinearLayout body=box(false);pad(body,16,compact?4:height<655?12:24);add(root,body,-1,0,1);
        LinearLayout tag=box(true);tag.setGravity(17);
        if(!compact){
            GradientDrawable badge=glass(11);
            badge.setStroke(Math.max(1,dp(1)/2),Aurora.alpha(V,58));
            tag.setBackground(badge);pad(tag,13,0);
        }
        View pulse=new SignalTile(this,null,ring,V);add(tag,pulse,30,24,0);gap(tag,8);
        TextView status=mono(ended?"PREVIEW ENDED":ring?(demo!=null?"CALL PREVIEW":Calls.repeat?"REPEAT FAMILY CALL":"INCOMING CALL"):"CONNECTING",13,INK);
        status.setLetterSpacing(.09f);status.setTextSize(12);
        add(tag,status,-2,compact?30:36,0);add(body,tag,-2,compact?32:38,0);
        if(talking){
            timer.post(new Runnable(){public void run(){
                if(demo!=null||last==Call.STATE_ACTIVE)fx.timeChange(status,(demo==null?"CONNECTED":"PREVIEW")+"   "+time((int)Math.max(0,(System.currentTimeMillis()-start)/1000)));
                else if(last==Call.STATE_HOLDING)status.setText("ON HOLD");
                else if(last==Call.STATE_DIALING)status.setText("DIALING");
                else if(last==Call.STATE_DISCONNECTING||last==Call.STATE_DISCONNECTED)status.setText("CALL ENDED");
                timer.postDelayed(this,1000);
            }});
        }
        add(body,new Space(this),1,0,compact?1:ring?.40f:.5f);
        if(compact){
            int space=getResources().getConfiguration().screenHeightDp;
            if(space>=(inSession?475:370))add(body,card,60,60,0);else if(ring&&space>=315)add(body,card,42,42,0);
        }
        else{
            int side=inSession?Math.min(176,height/5):Math.min(213,height*23/100);
            if(monogram instanceof OrbitScene)add(body,monogram,-1,Math.min(294,height*33/100),0);
            else add(body,monogram,side,side,0);
        }
        TextView title=center(displayName,compact?29:40,INK,true);title.setLetterSpacing(-.04f);
        title.setAutoSizeTextTypeUniformWithConfiguration(18,compact?29:40,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout identity=box(false);put(body,identity,-2);put(identity,title,compact?42:60);lastTitle=title;
        if(ring){
            fx.appear(title,90,17);
            if(fx.rich()){
                View symbol=monogram;fx.ready(symbol,()->{
                    fx.run(symbol,640,IrisMotion.OUT,t->{float a=.84f+.16f*t;symbol.setScaleX(a);symbol.setScaleY(a);symbol.setAlpha(.18f+.82f*t);},null);
                    
                });
            }
        }else if(transition&&fx.rich())fx.ready(title,()->{
            int[] to=new int[2];title.getLocationInWindow(to);
            if(priorSize>0&&card.getWidth()>0){
                int[] target=new int[2];card.getLocationInWindow(target);
                float scale=priorSize/(float)card.getWidth();
                card.setScaleX(scale);card.setScaleY(scale);
                card.setTranslationY(priorCard[1]-target[1]+(priorSize-card.getWidth())*.5f);
                card.animate().scaleX(1).scaleY(1).translationY(0).setDuration(350).setInterpolator(IrisMotion.FLOW).start();
            }
            identity.setTranslationY(prior[1]-to[1]);identity.animate().translationY(0).setInterpolator(IrisMotion.FLOW).setDuration(350).start();
        });
        if(!compact&&!conference&&!name(id).equals(id)){
            TextView number=mono(id,16,SUB);number.setGravity(17);put(identity,number,30);if(ring)fx.appear(number,145,9);
        }
        if(conference||peer!=null||!previewPeer.isEmpty()){
            String note;
            if(conference){
                int count=demo!=null?2:shown.getChildren().size();
                note=count>0?count+" connected lines":"Group call";
            }else if(demo!=null)note="Second line  ·  "+previewPeer;
            else note=(peer.getState()==Call.STATE_HOLDING?"On hold":"Other call")+"  ·  "+name(lookup(Calls.number(peer)));
            put(body,center(note,14,V,false),26);
        }
        add(body,new Space(this),1,0,compact?1:ring?.36f:.5f);
        gap(body,compact?2:6);
        FrameLayout dock=layers();
        dock.setBackground(bg(17,ui.card));dock.setClipToOutline(true);
        LinearLayout panel=box(false);pad(panel,8,compact?4:11);
        GradientDrawable surface=glass(17);surface.setStroke(1,ui.border);panel.setBackground(surface);
        testBadge=null;
        if(demo==null&&Calls.service!=null&&Calls.service.test.target==shown){
            LoopTest test=Calls.service.test;
            testBadge=button(test.label(),()->{if(test.answered)test.finish("Stopped by user");else test.cancelWaiting();});
            testBadge.setTextColor(danger());put(body,testBadge,48);
        }
        if(ring){
            if(demo==null&&Calls.service!=null){
                String warning=Calls.repeat?"Repeat trusted call":Calls.service.warning;
                if(warning!=null)put(body,center(warning,14,Calls.repeat?V:danger(),true),25);
                if(shown.getDetails().can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)){
                    Call target=shown;
                    put(body,button("Decline with SMS",()->{
                        if(Calls.service!=null)Calls.service.test.cancelWaiting();
                        String[] replies={"I can’t talk now. I’ll call you back.","I’m in a meeting. Please text me.","I’m driving. I’ll call later."};
                        sheet().setTitle("Decline and send SMS").setItems(replies,(d,k)->{
                            if(target==Calls.current&&target.getState()==Call.STATE_RINGING){if(Calls.service!=null)Calls.service.test.cancelWaiting();target.reject(true,replies[k]);}
                        }).setNegativeButton("Cancel",null).show();
                    }),48);
                }
            }
            CallGuide hint=new CallGuide(this,compact);instructions=hint;
            hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            hint.setFocusable(true);
            hint.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                final int accept=0x01020001,reject=0x01020002;
                public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(v,info);
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(accept,"Answer call"));
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(reject,"Decline call"));
                }
                public boolean performAccessibilityAction(View v,int action,Bundle args){
                    if(action==accept||action==reject){answer(action==accept);return true;}
                    return super.performAccessibilityAction(v,action,args);
                }
            });
            add(body,hint,Math.min(246,getResources().getConfiguration().screenWidthDp-34),-2,0);
            add(body,new Space(this),1,0,compact?2.8f:height<680?.4f:.24f);
            if(motion()&&!compact)fx.appear(hint,125,12);
            return;
        }else if(ended){
            LinearLayout row=box(true);
            add(row,action("Phone","Replay",ui.accent(),()->{resetPreview();ended=false;refresh();}),0,-2,1);
            add(row,action("End","Done",INK,this::finish),0,-2,1);
            put(panel,row,-2);
        }else{
            {
                CallOutputs audio=outputs();
                if(demo==null&&audio!=null)mute=audio.muted;
                LinearLayout row=box(true);
                add(row,control("Mute",mute?"Unmute":"Mute",mute,()->{if(demo!=null){mute=!mute;refresh();}else if(Calls.service!=null)Calls.service.setMuted(!mute);}),0,-2,1);
                audioSlot=box(false);add(row,audioSlot,0,-2,1);drawOutput();
                add(row,control("Keypad","Keys",false,this::tones),0,-2,1);
                if(demo==null&&(last==Call.STATE_HOLDING||shown.getDetails().can(Call.Details.CAPABILITY_HOLD))){
                    add(row,control("Pause",last==Call.STATE_HOLDING?"Resume":"Hold",last==Call.STATE_HOLDING,()->{if(last==Call.STATE_HOLDING)shown.unhold();else shown.hold();}),0,-2,1);
                }
                previousMute=mute;put(panel,row,-2);gap(panel,compact?3:9);
                if(inSession&&(addable||mergeable||peer!=null)){
                    LinearLayout lines=box(true);
                    if(addable)add(lines,button("Add call",()->numberPad(true)),0,48,1);
                    if(peer!=null&&peer.getState()==Call.STATE_HOLDING&&peer.getDetails().can(Call.Details.CAPABILITY_HOLD)){
                        add(lines,button("Swap",()->{if(Calls.partner(shown,false)==peer&&peer.getState()==Call.STATE_HOLDING)peer.unhold();}),0,48,1);
                    }
                    if(mergeable||peer!=null){
                        TextView merge=button("Merge",this::requestMerge);
                        styleButton(merge,ui.hue,true);merge.setEnabled(mergeable);merge.setAlpha(mergeable?1:.45f);
                        add(lines,merge,0,48,1);
                    }
                    put(panel,lines,-2);gap(panel,4);
                    if(peer!=null&&!mergeable&&!compact)put(panel,center("Merge unavailable for these calls",12,SUB,false),23);
                }
            }
            Runnable finishCall=()->{
                fx.bloom(danger(),stage.getWidth()*.5f,stage.getHeight()*.87f,true);
                if(demo==null){if(shown!=null&&shown==Calls.current)shown.disconnect();}
                else{talking=false;ended=true;refresh();}
            };
            LinearLayout endBar=box(true);endBar.setGravity(Gravity.CENTER);
            endBar.setBackground(bg(11,Aurora.alpha(danger(),40),Aurora.alpha(danger(),24)));
            View glyph=icon("End",danger());glyph.setImportantForAccessibility(2);
            add(endBar,glyph,34,36,0);gap(endBar,6);
            add(endBar,center(demo==null?(conference?"End conference":"End call"):"End preview",15,danger(),true),-2,40,0);
            endBar.setContentDescription(demo==null?(conference?"End conference":"End call"):"End preview");
            click(endBar,finishCall);put(panel,endBar,50);
        }
        dock.addView(panel,new FrameLayout.LayoutParams(-1,-2));add(body,dock,Math.min(306,Math.max(200,getResources().getConfiguration().screenWidthDp-40)),-2,0);
        if(motion()&&!compact&&(transition||ended||prior[1]==0)){enter(dock);fx.sweep(dock,V);}
    }
    View action(String type,String label,int tint,Runnable r){
        LinearLayout col=box(false);int size=43;
        View v=icon(type,tint);v.setImportantForAccessibility(2);v.setBackground(disc(1,tint,true));add(col,v,size,size,0);
        gap(col,3);put(col,center(label,13,tint,true),21);col.setContentDescription(label);click(col,r);return col;
    }
    View control(String type,String label,boolean on,Runnable r){
        LinearLayout col=box(false);View v=icon(type,on?V:INK);v.setSelected(on);
        boolean changed=type.equals("Mute")?previousMute!=on:on;
        if(changed&&fx.rich()){
            fx.ready(v,()->{
                fx.pop(v);
                if(type.equals("Mute"))
                    fx.run(v,265,IrisMotion.OUT,t->{v.setTag(type.equals("Mute")&&!on?1-t:t);v.invalidate();},null);
            });
            if(on)fx.sweep(v,V);
        }
        v.setBackground(disc(1,on?V:INK,on));add(col,v,39,39,0);
        put(col,center(label,13,INK,false),23);col.setSelected(on);col.setContentDescription(label);click(col,r);return col;
    }
    CallOutputs previewAudio=new CallOutputs(null);
    AlertDialog outputDialog;
    LinearLayout outputList,audioSlot;
    String outputKey;
    CallOutputs outputs(){
        if(demo!=null)return previewAudio;
        return Calls.service==null?null:Calls.service.outputs;
    }
    void audioChanged(){
        if(isFinishing()||isDestroyed()||demo!=null||Calls.current==null||!talking)return;
        CallOutputs audio=outputs();
        if(audio==null)return;
        if(mute!=audio.muted){last=-1;refresh();}
        else drawOutput();
        if(outputDialog!=null)drawChoices();
    }
    void drawOutput(){
        if(audioSlot==null)return;
        CallOutputs audio=outputs();
        CallOutputs.Option current=audio==null?null:audio.active;
        boolean pending=audio!=null&&audio.pending!=null;
        String key=(current==null?"":current.id+current.label)+pending;
        if(audioSlot.getChildCount()>0&&key.equals(outputKey))return;
        outputKey=key;audioSlot.removeAllViews();
        int route=current==null?0:current.route;
        boolean external=route!=0&&route!=CallAudioState.ROUTE_EARPIECE;
        String label=pending?"Switching…":route==CallAudioState.ROUTE_BLUETOOTH?"Bluetooth":
            route==CallAudioState.ROUTE_WIRED_HEADSET?"Headset":external?"Speaker":"Audio";
        View control=control(external?current.icon():"Speaker",label,external,this::openOutputs);
        TextView caption=(TextView)((LinearLayout)control).getChildAt(1);
        caption.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        control.setContentDescription("Choose audio output"+(current==null?"":", current output "+current.label));
        put(audioSlot,control,-2);
    }
    void closeOutputs(){if(outputDialog!=null)outputDialog.dismiss();}
    void openOutputs(){
        if(outputs()==null||outputDialog!=null)return;
        outputList=form();
        outputDialog=sheet().setTitle(demo==null?"Audio output":"Audio output preview")
            .setView(scroll(outputList)).setNegativeButton("Cancel",null).create();
        outputDialog.setOnDismissListener(d->{outputDialog=null;outputList=null;});
        drawChoices();outputDialog.show();
    }
    void drawChoices(){
        CallOutputs audio=outputs();
        if(audio==null||outputList==null){closeOutputs();return;}
        outputList.removeAllViews();
        if(audio.options.isEmpty())put(outputList,text("Waiting for call audio…",15,SUB,false),48);
        boolean hasBluetooth=false;
        for(CallOutputs.Option option:audio.options){
            boolean selected=audio.selected(option);
            boolean bluetooth=option.route==CallAudioState.ROUTE_BLUETOOTH;
            hasBluetooth|=bluetooth;
            LinearLayout row=box(true);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,10,5);
            if(selected)row.setBackground(bg(12,Aurora.alpha(V,23)));
            View symbol=icon(option.icon(),selected?V:INK);
            symbol.setBackground(disc(1,selected?V:INK,selected));add(row,symbol,36,36,0);gap(row,12);
            LinearLayout labels=box(false);
            TextView title=text(option.label,16,selected?V:INK,true);
            put(labels,title,24);
            if(bluetooth&&!"Bluetooth".equalsIgnoreCase(option.label))put(labels,text("Bluetooth",13,SUB,false),19);
            add(row,labels,0,-2,1);
            boolean waiting=audio.pending==option;
            add(row,center(selected?"✓":waiting?"…":"",19,V,true),26,36,0);
            row.setSelected(selected);
            row.setContentDescription((bluetooth?"Bluetooth, ":"")+option.label+(selected?", selected":""));
            click(row,()->{
                if(outputs()!=audio||audio.find(option.id)==null){drawChoices();return;}
                closeOutputs();audio.choose(option.id);
                if(demo!=null)drawOutput();
            });
            row.setEnabled(audio.pending==null);
            put(outputList,row,58);gap(outputList,4);
        }
        if(!hasBluetooth){
            TextView note=text(demo!=null?"Bluetooth devices appear during real calls.":"To use Bluetooth, connect a headset with phone calls enabled.",13,SUB,false);
            note.setSingleLine(false);pad(note,10,6);put(outputList,note,-2);
        }
    }
    void tones(){numberPad(false);}
    void numberPad(boolean second){
        boolean preview=demo!=null;
        Call c=shown;
        if(!preview&&(c==null||c!=Calls.current||second&&!allowAdd(c)))return;
        LinearLayout sheetContent=form();
        EditText number=new EditText(this);
        number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);number.setSingleLine(true);
        number.setShowSoftInputOnFocus(false);number.setTextColor(INK);number.setHintTextColor(SUB);
        number.setTextSize(22);number.setBackground(null);number.setHint("Enter number");
        if(second){
            LinearLayout entry=box(true);
            add(entry,number,0,52,1);
            View erase=icon("Erase",SUB);erase.setContentDescription("Delete digit");
            click(erase,()->{
                int a=number.getSelectionStart(),b=number.getSelectionEnd();
                if(a<0||b<0)return;
                if(a!=b)number.getText().delete(Math.min(a,b),Math.max(a,b));
                else if(a>0)number.getText().delete(a-1,a);
            });
            erase.setOnLongClickListener(v->{number.setText("");return true;});
            add(entry,erase,48,48,0);put(sheetContent,entry,54);
        }
        LinearLayout grid=sheetContent;
        String[] letters={"","ABC","DEF","GHI","JKL","MNO","PQRS","TUV","WXYZ","","",""};
        for(int i=0;i<4;i++){
            LinearLayout row=box(true);
            for(int n=0;n<3;n++){
                int k=i*3+n;char ch="123456789*0#".charAt(k);
                LinearLayout key=box(false);keySurface(key);key.setGravity(17);
                put(key,center(String.valueOf(ch),25,INK,false),32);
                TextView hint=center(letters[k],10,SUB,false);hint.setLetterSpacing(.14f);put(key,hint,15);
                key.setContentDescription(String.valueOf(ch));
                click(key,()->{
                    if(second){insertDigit(number,String.valueOf(ch));return;}
                    if(preview){key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);fx.pop(key);return;}
                    if(c!=Calls.current||c.getState()!=Call.STATE_ACTIVE)return;
                    key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    c.playDtmfTone(ch);root.postDelayed(c::stopDtmfTone,180);
                });
                if(second&&ch=='0')key.setOnLongClickListener(v->{insertDigit(number,"+");return true;});
                add(row,key,0,keyHeight(),1);
            }
            put(grid,row,-2);
        }
        AlertDialog.Builder builder=sheet().setTitle(second?(preview?"Add call preview":"Add call"):"Keypad").setView(scroll(grid));
        if(second)builder.setNegativeButton("Cancel",null);
        AlertDialog dialog=builder.setPositiveButton(second?(preview?"Simulate call":"Call"):"Done",null).create();
        digitsDialog=dialog;dialog.setOnDismissListener(d->{if(digitsDialog==dialog)digitsDialog=null;});
        dialog.show();dialog.getWindow().setGravity(Gravity.BOTTOM);
        if(second)dialog.getButton(-1).setOnClickListener(v->{
            String value=android.telephony.PhoneNumberUtils.stripSeparators(number.getText().toString());
            if(!value.matches("[+]?[0-9]+")){number.setError("Enter a phone number");return;}
            if(preview){
                if(demo==null||Calls.current!=null){dialog.dismiss();return;}
                dialog.dismiss();previewPeer=value;refresh();return;
            }
            if(c!=Calls.current||!allowAdd(c)){dialog.dismiss();toast("Cannot add a call right now");return;}
            if(checkSelfPermission("android.permission.CALL_PHONE")!=0){
                requestPermissions(new String[]{"android.permission.CALL_PHONE"},18);return;
            }
            try{
                getSystemService(TelecomManager.class).placeCall(android.net.Uri.fromParts("tel",value,null),new Bundle());
                dialog.dismiss();
            }catch(RuntimeException ex){toast("Could not add this call");}
        });
    }
    float ox,oy,delta,speed;long lastMove;
    boolean tracking,armed;
    View overlay;
    public boolean dispatchTouchEvent(MotionEvent e){
        if(talking||ended||root.getHeight()==0)return super.dispatchTouchEvent(e);
        int act=e.getActionMasked();
        if(act==0){
            tracking=true;ox=e.getX();oy=e.getY();delta=0;armed=false;lastMove=e.getEventTime();speed=0;
        }else if(tracking&&act==2){
            float newDelta=e.getY()-oy;
            speed=.6f*speed+.4f*Math.min(1,Math.abs(newDelta-delta)*35/(dp(48)*Math.max(1,e.getEventTime()-lastMove)));
            delta=newDelta;lastMove=e.getEventTime();
            if(overlay==null&&Math.abs(delta)>dp(10)){
                MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(3);super.dispatchTouchEvent(cancel);cancel.recycle();
                overlay=new Rail();root.getOverlay().add(overlay);overlay.layout(0,0,root.getWidth(),root.getHeight());
            }
            if(overlay!=null){
                boolean ready=Math.abs(delta)>=dp(96);
                if(ready!=armed)root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                armed=ready;
                if(instructions!=null){
                    instructions.animate().cancel();instructions.setAlpha(0);
                    if(fx.rich()){
                        instructions.setTranslationY(Math.max(-dp(7),Math.min(dp(7),delta*.1f)));
                        portraitStage.animate().cancel();portraitStage.setTranslationY(Math.max(-dp(10),Math.min(dp(10),delta*.08f)));
                    }
                }
                ((Rail)overlay).move(delta,speed);return true;
            }
        }else if(act==1||act==3){
            tracking=false;
            if(overlay!=null){
                Rail orb=(Rail)overlay;overlay=null;
                if(instructions!=null){
                    int duration=fx.rich()?220:0;
                    if(!(act==1&&armed)){
                        instructions.animate().setStartDelay(duration==0?0:115).translationY(0).alpha(1).setDuration(duration)
                            .setInterpolator(IrisMotion.OUT).withEndAction(()->{if(instructions!=null)instructions.animate().setStartDelay(0);}).start();
                    }
                    portraitStage.animate().translationY(0).setDuration(duration).setInterpolator(IrisMotion.OUT).start();
                }
                if((act==1&&armed)||!fx.rich())root.getOverlay().remove(orb);
                else{
                    float startDelta=delta;
                    fx.run(root,205,IrisMotion.OUT,t->{orb.move(startDelta*(1-.96f*t),0);orb.setAlpha(1-t);},()->root.getOverlay().remove(orb));
                }
                if(act==1&&armed){root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);answer(delta<0);}
                return true;
            }
        }
        super.dispatchTouchEvent(e);return true;
    }
    final class Rail extends View {
        final Paint p=new Paint(3);
        final View accept=icon("Phone",Aurora.PEARL),decline=icon("End",Aurora.PEARL);
        final Path detail=new Path(),loop=new Path(),fill=new Path();
        final PathMeasure perimeter=new PathMeasure();
        final Typeface medium=Typeface.create("sans-serif-medium",0);
        final Shader[] haze=new Shader[2],tile=new Shader[2];
        final int[] pos=new int[2];float travel,velocity,cx,cy;
        Rail(){super(Phone.this);
            Facet.build(loop,-1,-1,1,1,.34f);perimeter.setPath(loop,true);
            for(int i=0;i<2;i++){
                int color=i==0?ui.accent():danger();
                haze[i]=new RadialGradient(0,0,1,color,0,Shader.TileMode.CLAMP);
                tile[i]=new LinearGradient(-1,-1,1,1,new int[]{Aurora.mix(color,Color.WHITE,.52f),Aurora.mix(color,Aurora.OBS,.53f),Aurora.mix(color,Aurora.OBS,.78f)},null,Shader.TileMode.CLAMP);
            }
            root.getLocationInWindow(pos);cx=ox-pos[0];cy=oy-pos[1];
            accept.layout(0,0,dp(52),dp(52));decline.layout(0,0,dp(52),dp(52));}
        void move(float delta,float speed){travel=delta;velocity=speed;invalidate();}
        protected void onDraw(Canvas c){
            float amount=Math.min(1,Math.abs(travel)/dp(96));
            boolean up=travel<0;
            int color=up?ui.accent():danger();
            float x=Math.min(getWidth()-dp(43),Math.max(dp(43),cx));
            float y=Math.min(getHeight()-dp(46),Math.max(dp(46),cy+travel));
            float r=dp(29)+dp(5)*amount;
            c.drawColor(Aurora.alpha(Aurora.VOID,90+(int)(34*amount)));
            p.setStyle(Paint.Style.FILL);
            c.save();c.translate(x,y);float extent=getWidth()*.92f;c.scale(extent,extent);
            p.setShader(haze[up?0:1]);p.setAlpha(52+(int)(72*amount));c.drawRect(-1,-1,1,1,p);c.restore();p.setShader(null);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(2));p.setColor(Aurora.alpha(color,93));
            c.drawLine(x,cy,x,y,p);
            p.setColor(Aurora.PEARL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(15));p.setTypeface(medium);
            float ly=y<dp(120)?y+dp(77):y-dp(64);
            String action=amount>=1?(up?"Release to answer":"Release to decline"):(up?"↑  Answer":"↓  Decline");
            float tw=p.measureText(action)/2+dp(12),lx=Math.max(tw+4,Math.min(x,getWidth()-tw-4));
            p.setColor(Aurora.alpha(ui.card,239));Facet.paint(c,detail,lx-tw,ly-dp(21),lx+tw,ly+dp(11),dp(17),p);
            p.setColor(Aurora.mix(color,INK,.50f));c.drawText(action,lx,ly,p);
            c.translate(x,y);
            float rise=fx.rich()?.72f+.28f*Math.min(1,amount*3):1;c.scale(rise,rise);
            float stretch=fx.rich()?velocity*.21f*(1-.65f*amount):0;
            c.scale(1-stretch*.46f,1+stretch);
            c.save();c.scale(r,r);p.setShader(tile[up?0:1]);p.setAlpha(255);c.drawPath(loop,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f/r);p.setColor(0x9affffff);c.drawPath(loop,p);c.restore();
            float outer=r+dp(6);c.save();c.scale(outer,outer);p.setStrokeWidth(dp(2)/outer);p.setColor(0x44ffffff);c.drawPath(loop,p);
            fill.rewind();perimeter.getSegment(0,perimeter.getLength()*amount,fill,true);
            p.setColor(color);p.setStrokeWidth(dp(3)/outer);c.drawPath(fill,p);c.restore();
            c.translate(-dp(26),-dp(26));(up?accept:decline).draw(c);
        }
    }
}
