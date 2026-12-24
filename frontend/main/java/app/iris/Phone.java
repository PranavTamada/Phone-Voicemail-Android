package app.iris;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;
import java.util.List;

public class Phone extends Base implements CallScreen {
    String id;
    CallWheel wheel;
    /** A sheet that only makes sense while this call rings. */
    AlertDialog ringSheet;
    private boolean stale;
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
    boolean talking,mute;
    long start;
    int last=-1;
    Call shown;
    String lastLayout="";
    AlertDialog digitsDialog;
    boolean focused;
    static boolean allowAdd(Call c){
        return Calls.service!=null&&Calls.connected(c)&&c==Calls.current&&Calls.service.canAddCall();
    }
    String layoutKey(Call c){
        Call peer=Calls.partner(c,false);
        return c.getDetails().getCallCapabilities()+"|"+Calls.group(c)+"|"+c.getChildren().size()+"|"+allowAdd(c)+"|"+Calls.canMerge(c)
            +"|"+members(c)+"|"+(peer==null?"":Calls.number(peer)+peer.getState()+peer.getDetails().getCallCapabilities());
    }
    private static String members(Call c){
        StringBuilder all=new StringBuilder();
        for(Call child:c.getChildren())all.append(Calls.number(child)).append(child.getDetails().getCallCapabilities()).append(',');
        return all.toString();
    }
    void requestMerge(){
        try{if(!Calls.merge(shown))toast("Merge is unavailable for these calls");}
        catch(RuntimeException ex){toast("The phone could not merge these calls");}
    }
    Handler timer=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Faults.install(this);Calls.screen=this;refresh();if(b==null)handleAction(getIntent());
    }
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);if(digitsDialog!=null)digitsDialog.dismiss();setIntent(i);
        Calls.screen=this;last=-1;refresh();handleAction(i);
    }
    public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);focused=hasFocus;
            }
    boolean resumed;
    @Override public boolean visible(){return resumed && !isFinishing();}
    private void seen(){if(Calls.service!=null)Faults.guard("call notification",Calls.service::seen);}
    public void onResume(){super.onResume();resumed=true;rescue.visible(true);seen();}
    public void onPause(){
        focused=false;resumed=false;rescue.visible(false);seen();
        super.onPause();
    }
    void handleAction(Intent i){
        if(CallRescue.TAKE.equals(i.getAction()) || CallRescue.END.equals(i.getAction())){
            boolean take=CallRescue.TAKE.equals(i.getAction());
            i.setAction(null);
            if(!CallRescue.orphaned(this))return;
            if(take)CallRescue.take(this);else CallRescue.end(this);
            return;
        }
        if(shown==null||shown!=Calls.current||i.getData()==null||!Calls.session.equals(i.getData().getSchemeSpecificPart()))return;
        String verb=i.getAction();
        i.setAction(null);i.setData(null);
        if(shown.getState()==Call.STATE_RINGING){
            if("answer".equals(verb))answer(true);
            if("decline".equals(verb))answer(false);
        }else if("end".equals(verb)){
            if(Calls.service.voicemailOwns(shown))endVoicemail(Calls.service.mail);else shown.disconnect();
        }
    }
    public void onDestroy(){rescue.close();closeOutputs();closeMore();closeRing();closeSims();if(Calls.screen==this)Calls.screen=null;timer.removeCallbacksAndMessages(null);Tidy.later();super.onDestroy();}
    TextView lastTitle;boolean wasRing,previousMute;
    private void closeRing(){if(ringSheet!=null)ringSheet.dismiss();ringSheet=null;}
    private boolean ringing(Call target){
        return shown==target && target==Calls.current && Calls.service!=null && target.getState()==Call.STATE_RINGING;
    }
    /** The four choices for one ringing call. Each one checks that the same call is still ringing. */
    private CallWheel wheel(MailControl flow){
        final Call target=shown;
        String mail=flow.label(target);
        boolean cancel=mail.endsWith("Cancel"),text=target.getDetails().can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT);
        String noMail=!mail.isEmpty()?null:!Voicemail.device()?"This version has no voicemail for calls":
            !Voicemail.ready()?"Voicemail is not running":"This call cannot use voicemail";
        return new CallWheel(this,
            new String[]{"Answer","Decline","Message",cancel?"Cancel voicemail":"Voicemail"},
            new String[]{"Answer","Decline","Message",cancel?"Cancel voicemail":"Voicemail"},
            new String[]{null,null,text?null:"The phone cannot send a text for this call",noMail},way->{
                if(!ringing(target))return;
                if(way==CallWheel.UP)answer(true);
                else if(way==CallWheel.DOWN)answer(false);
                else if(way==CallWheel.LEFT)message(target);
                else flow.request(this,target);
            },()->{if(stale){stale=false;refresh();}});
    }
    private void message(Call target){
        closeRing();
        String[] replies=QuickReplies.list(prefs);
        ringSheet=sheet().setTitle("Decline and send SMS").setItems(replies,(d,k)->{
            if(ringing(target))Calls.service.respond(target,false,replies[k]);
        }).setNegativeButton("Cancel",null).create();
        ringSheet.show();
    }
    /** For TalkBack, switches and keyboards, which cannot drag. */
    void listChoices(CallWheel from){
        closeRing();
        String[] rows=new String[4];
        for(int i=0;i<4;i++)rows[i]=from.why[i]==null?from.spoken[i]:from.spoken[i]+" · unavailable";
        ringSheet=sheet().setTitle("Incoming call").setItems(rows,(d,i)->from.choose(i)).setNegativeButton("Back",null).create();
        ringSheet.show();
    }
    void answer(boolean yes){
        fx.bloom(yes?ui.accent():danger(),stage.getWidth()/2f,stage.getHeight()*.7f,!yes);
        if(shown!=null && shown==Calls.current && Calls.service!=null)Calls.service.respond(shown,yes,null);
    }
    // A state change can rebuild the card before a decode finishes.
    private SignalTile currentCard;
    private void bindPhoto(SignalTile card){
        currentCard=card;
        String caller=id;
        portraits.load(caller,dp(140),image->{
            if(!isFinishing()&&!Calls.group(shown)&&caller.equals(id))currentCard.setPortrait(image);
        });
    }
    @Override public boolean ready(){return focused && !isFinishing() && !isDestroyed();}
    @Override public void keepOn(boolean on){
        int flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if(on)getWindow().addFlags(flag);else getWindow().clearFlags(flag);
    }
    @Override public void explain(String title,String message){
        sheet().setTitle(title).setMessage(message).setPositiveButton("Back to call",null).show();
    }
    @Override public CancellationSignal unlock(Runnable done,Runnable failed){
        CancellationSignal signal=new CancellationSignal();
        new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock voicemail").setDeviceCredentialAllowed(true).build()
            .authenticate(signal,getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){done.run();}
                @Override public void onAuthenticationError(int code,CharSequence message){failed.run();}
            });
        return signal;
    }
    public void renameCaller(String key,String value){
        if(isDestroyed()||isFinishing()||shown!=Calls.current||Calls.group(shown)||!key.equals(id))return;
        if(lastTitle!=null)lastTitle.setText(value);
        if(currentCard!=null)currentCard.setInitials(monogram(value));
    }
    private final RescueCall rescue=new RescueCall(this);
    public void refresh(){
        Call c=Calls.current;
        if(c==null || Calls.service==null){
            closeSims();closeRing();
            // Android recreates this screen after a kill. The call may still be there without its Telecom link.
            if(Calls.service==null && CallRescue.orphaned(this)){rescue.follow();return;}
            finish();return;
        }
        rescue.close();
        try{draw(c);}
        catch(RuntimeException | LinkageError | OutOfMemoryError fault){
            Faults.note("call screen",fault);last=-1;rescue.plain(c);
        }
    }
    private void draw(Call c){
        updateSims(c);
        MailControl flow=Calls.service.mail;
        String layout=layoutKey(c)+"|"+flow.revision,callerId=lookup(Calls.number(c));
        if(last==c.getState()&&shown==c&&layout.equals(lastLayout)&&java.util.Objects.equals(id,callerId))return;
        if(shown!=c||c.getState()!=Call.STATE_RINGING)closeRing();
        // Redrawing under the finger would throw the drag away. The same ringing call can wait for it.
        else if(wheel!=null&&wheel.dragging&&wheel.isAttachedToWindow()){stale=true;return;}
        if(digitsDialog!=null&&(shown!=c||!Calls.connected(c)))digitsDialog.dismiss();
        lastLayout=layout;shown=c;last=c.getState();id=callerId;talking=last!=Call.STATE_RINGING;
        start=c.getDetails().getConnectTimeMillis();
        boolean conference=Calls.group(shown),inSession=Calls.connected(shown);
        Call peer=Calls.partner(shown,false);
        boolean voicemail=flow.owns(shown);
        // Two calls or a conference show the people. One call shows one large portrait.
        boolean party=inSession&&!voicemail&&(conference||peer!=null);
        clocks.clear();
        String displayName=conference?"Conference call":Calls.service!=null&&Calls.service.callerName!=null?Calls.service.callerName:name(id);
        int[] prior=new int[2];if(lastTitle!=null)lastTitle.getLocationInWindow(prior);
        boolean transition=wasRing&&talking;
        int[] priorCard=new int[2];
        if(transition&&currentCard!=null)currentCard.getLocationInWindow(priorCard);
        int priorSize=currentCard==null?0:currentCard.getWidth();
        root.removeAllViews();timer.removeCallbacksAndMessages(null);
        wheel=null;stale=false;
        boolean ring=!talking;wasRing=ring;
        if(ring)closeOutputs();
        closeMore();
        audioSlot=null;
        int height=getResources().getConfiguration().screenHeightDp;
        // A short, wide screen has no room for two rows.
        boolean wide=getResources().getConfiguration().screenWidthDp>=560&&height<480;
        boolean compact=height<(inSession?640:710)||getResources().getConfiguration().fontScale>1.6f;
        while(stage.getChildCount()>1)stage.removeViewAt(0);
        boolean anonymous=id.equals(displayName)&&(!Rules.number(id).isEmpty()||id.matches("[+0-9 ]+"));
        SignalTile card=new SignalTile(this,conference||anonymous?"":monogram(displayName),ring,ui.brand);
        if(conference)card.group=true;else bindPhoto(card);

        View monogram=!compact&&ring&&fx.rich()?new OrbitScene(this,card):card;
        backdrop();
        boolean day=ui.light;
        V=ui.accent();INK=ui.ink;SUB=ui.muted;
        if(Build.VERSION.SDK_INT>=30){
            int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(day?mask:0,mask);
        }else getWindow().getDecorView().setSystemUiVisibility(1792|(day?8208:0));
        
        LinearLayout page=box(false);pad(page,16,compact?4:height<655?12:24);add(root,page,-1,0,1);
        LinearLayout body=page;
        if(ring){
            // The circle keeps its own space. Long names, warnings and large text scroll above it.
            body=box(false);
            ScrollView above=scroll(body);above.setFillViewport(true);above.setVerticalFadingEdgeEnabled(true);
            add(page,above,-1,0,1);
            wheel=wheel(flow);
            float scale=getResources().getConfiguration().fontScale;
            add(page,wheel,-1,Math.max(Math.min(300,height*2/5),Math.round(160+36*Math.min(1.6f,scale))),0);
        }
        LinearLayout tag=box(true);tag.setGravity(17);
        if(!compact){
            GradientDrawable badge=glass(11);
            badge.setStroke(Math.max(1,dp(1)/2),Aurora.alpha(V,58));
            tag.setBackground(badge);pad(tag,13,0);
        }
        View pulse=new SignalTile(this,null,ring,V);add(tag,pulse,30,24,0);gap(tag,8);
        TextView status=mono(ring?(Calls.repeat?"REPEAT FAMILY CALL":"INCOMING CALL"):"CONNECTING",13,INK);
        status.setLetterSpacing(.09f);status.setTextSize(12);
        add(tag,status,-2,compact?30:36,0);add(body,tag,-2,compact?32:38,0);
        if(talking){
            timer.post(new Runnable(){public void run(){
                for(Runnable clock:clocks)clock.run();
                if(party)status.setText(conference?"CONFERENCE":"TWO CALLS");
                else if(last==Call.STATE_ACTIVE)fx.timeChange(status,voicemail?"VOICEMAIL":"CONNECTED   "+time((int)Math.max(0,(System.currentTimeMillis()-start)/1000)));
                else if(last==Call.STATE_HOLDING)status.setText("ON HOLD");
                else if(last==Call.STATE_AUDIO_PROCESSING)status.setText(CallProcessing.label(c));
                else if(last==Call.STATE_SELECT_PHONE_ACCOUNT)status.setText("CHOOSE A SIM");
                else if(last==Call.STATE_DIALING)status.setText("DIALING");
                else if(last==Call.STATE_DISCONNECTING||last==Call.STATE_DISCONNECTED)status.setText("CALL ENDED");
                timer.postDelayed(this,1000);
            }});
        }
        if(party)people(body);
        else{
            add(body,new Space(this),1,0,compact?1:ring?.40f:.5f);
            if(compact){
                int space=getResources().getConfiguration().screenHeightDp;
                if(space>=(inSession?475:490))add(body,card,60,60,0);else if(ring&&space>=420)add(body,card,42,42,0);
            }
            else{
                int side=inSession?Math.min(176,height/5):Math.min(213,height*23/100);
                if(monogram instanceof OrbitScene)add(body,monogram,-1,Math.min(260,height*25/100),0);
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
            Call waiting=ring?other():null;
            if(waiting!=null)put(body,lines(center("Answer puts "+named(waiting)+" on hold",14,V,false)),-2);
            add(body,new Space(this),1,0,compact?1:ring?.36f:.5f);
        }
        gap(body,compact?2:6);
        FrameLayout dock=layers();
        dock.setBackground(bg(17,ui.card));dock.setClipToOutline(true);
        LinearLayout panel=box(false);pad(panel,compact?3:8,compact?4:11);
        GradientDrawable surface=glass(17);surface.setStroke(1,ui.border);panel.setBackground(surface);
        if(ring){
            String warning=Calls.repeat?"Repeat trusted call":Calls.service.warning;
            if(warning!=null)put(body,lines(center(warning,14,Calls.repeat?V:danger(),true)),-2);
            // While voicemail checks or connects, its state takes the place of the explanation.
            String mail=flow.label(shown),note=mail.endsWith("Cancel")?mail.replace(" · Cancel","")+"…":flow.note();
            if(!note.isEmpty()){
                TextView text=lines(center(note,14,INK,false));
                text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                put(body,text,-2);
            }
            gap(body,6);
            if(motion()&&!compact)fx.appear(wheel,125,12);
            return;
        }else{
            // Built from the bottom up: End, then the row, then whatever this call needs above it. Nothing below moves.
            if(voicemail){
                closeOutputs();audioSlot=null;
                MailPanel.draw(this,panel,flow.progress());
            }else{
                CallOutputs audio=outputs();
                if(audio!=null)mute=audio.muted;
                boolean held=last==Call.STATE_HOLDING;
                LinearLayout extra=box(true);
                // Android takes the hold capability away from both calls while one of them is held, so it says nothing here.
                if(peer!=null&&peer.getState()==Call.STATE_HOLDING)extra(extra,"Swap",()->{
                    if(Calls.partner(shown,false)==peer&&peer.getState()==Call.STATE_HOLDING)peer.unhold();
                });
                else if(conference&&shown.getDetails().can(Call.Details.CAPABILITY_SWAP_CONFERENCE))extra(extra,"Swap",()->shown.swapConference());
                if(Calls.canMerge(shown))extra(extra,"Merge",this::requestMerge);
                if(held&&peer==null)extra(extra,"Resume",()->{if(shown!=null&&shown.getState()==Call.STATE_HOLDING)shown.unhold();});
                if(extra.getChildCount()>0){put(panel,extra,-2);gap(panel,compact?4:10);}
                LinearLayout row=box(true);
                add(row,control("Mute",mute?"Unmute":"Mute",mute,()->{if(Calls.service!=null)Calls.service.setMuted(!mute);}),0,-2,1);
                View keys=control("Keypad","Keypad",false,this::tones);
                if(last!=Call.STATE_ACTIVE)keys.setVisibility(View.INVISIBLE);
                add(row,keys,0,-2,1);
                audioSlot=box(false);add(row,audioSlot,0,-2,1);drawOutput();
                View more=control("More","More",false,this::more);
                if(extras().isEmpty())more.setVisibility(View.INVISIBLE);
                add(row,more,0,-2,1);
                previousMute=mute;put(panel,row,-2);
            }
            gap(panel,compact?4:12);
            Runnable finishCall=()->{
                fx.bloom(danger(),stage.getWidth()*.5f,stage.getHeight()*.87f,true);
                if(shown!=null&&shown==Calls.current){
                    if(flow.owns(shown))endVoicemail(flow);else shown.disconnect();
                }
            };
            String endLabel=voicemail?"End":conference?"End conference":"End call";
            LinearLayout endBar=box(true);endBar.setGravity(Gravity.CENTER);
            endBar.setBackground(bg(20,END,END));
            View glyph=icon("End",Color.WHITE);glyph.setImportantForAccessibility(2);
            add(endBar,glyph,34,36,0);gap(endBar,8);
            add(endBar,center(endLabel,18,Color.WHITE,true),-2,40,0);
            endBar.setContentDescription(endLabel);
            click(endBar,finishCall);put(panel,endBar,compact?56:68);
        }
        dock.addView(panel,new FrameLayout.LayoutParams(-1,-2));add(body,dock,Math.min(wide?600:340,Math.max(200,getResources().getConfiguration().screenWidthDp-32)),-2,0);
        if(motion()&&!compact&&(transition||prior[1]==0)){enter(dock);fx.sweep(dock,V);}
    }
    private static final int END=0xffb3261e;
    private final List<Runnable> clocks=new java.util.ArrayList<>();
    private void extra(LinearLayout row,String label,Runnable run){
        if(row.getChildCount()>0)gap(row,8);
        add(row,large(label,run),0,52,1);
    }
    /** A button that fills its place, for the few actions above the row. */
    TextView large(String label,Runnable run){
        TextView t=center(label,17,INK,true);
        GradientDrawable face=bg(14,Aurora.alpha(V,34));face.setStroke(dp(1),Aurora.alpha(V,120));
        t.setBackground(face);click(t,run);return t;
    }
    /** Ending voicemail keeps what the caller has said so far. A second tap does not wait for that. */
    private Call endedMail;
    private void endVoicemail(MailControl flow){
        MailControl.Progress now=flow.progress();
        if(now!=null&&now.canSave()&&endedMail!=shown){endedMail=shown;now.saveNow();}
        else flow.cancel();
    }
    /** What this one call can do besides the row of buttons. */
    private List<String> extras(){
        List<String> all=new java.util.ArrayList<>();
        if(shown==null||!Calls.connected(shown))return all;
        if(last==Call.STATE_ACTIVE&&Calls.partner(shown,false)==null&&shown.getDetails().can(Call.Details.CAPABILITY_HOLD))all.add("Hold");
        if(allowAdd(shown))all.add("Add call");
        return all;
    }
    private AlertDialog moreDialog;
    private void closeMore(){if(moreDialog!=null)moreDialog.dismiss();moreDialog=null;}
    private void more(){
        closeMore();
        final Call target=shown;List<String> rows=extras();
        if(rows.isEmpty())return;
        moreDialog=sheet().setItems(rows.toArray(new String[0]),(d,i)->{
            if(target!=Calls.current||!extras().contains(rows.get(i)))return;
            if("Hold".equals(rows.get(i)))target.hold();else numberPad(true);
        }).setNegativeButton("Back",null).create();
        moreDialog.show();
    }
    private Call other(){
        for(Call c:Calls.service.active)if(c!=shown&&Calls.connected(c)&&c.getState()==Call.STATE_ACTIVE)return c;
        return null;
    }
    String named(Call c){
        Calls service=Calls.service;
        if(Calls.group(c))return "Conference call";
        if(service!=null&&c==Calls.current&&service.callerName!=null)return service.callerName;
        String known=service==null?null:service.names.get(c);
        return known!=null?known:name(lookup(Calls.number(c)));
    }
    /** Every connected call in the order it began, so no card changes its place when the calls are swapped. */
    private void people(LinearLayout body){
        List<Call> calls=new java.util.ArrayList<>();
        for(Call c:Calls.service.active)if(Calls.connected(c))calls.add(c);
        calls.sort(java.util.Comparator.comparingLong(c->c.getDetails().getCreationTimeMillis()));
        LinearLayout list=box(false);pad(list,0,10);
        for(Call c:calls){
            put(list,person(c),-2);gap(list,8);
            if(Calls.group(c))for(Call child:c.getChildren()){put(list,member(child),-2);gap(list,6);}
        }
        ScrollView all=scroll(list);all.setFillViewport(true);list.setGravity(Gravity.CENTER_VERTICAL);
        add(body,all,-1,0,1);
    }
    private View person(Call c){
        boolean talkingNow=c.getState()==Call.STATE_ACTIVE,many=Calls.group(c);
        String label=named(c),number=lookup(Calls.number(c));
        LinearLayout row=box(true);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(72));pad(row,14,10);
        GradientDrawable card=bg(18,talkingNow?Aurora.alpha(V,30):ui.card);card.setStroke(dp(talkingNow?2:1),talkingNow?V:ui.border);
        row.setBackground(card);
        SignalTile tile=new SignalTile(this,many||number.equals(label)?"":monogram(label),false,ui.brand);
        tile.group=many;tile.setImportantForAccessibility(2);
        if(!many)portraits.load(number,dp(48),image->{if(!isFinishing())tile.setPortrait(image);});
        add(row,tile,48,48,0);gap(row,12);
        LinearLayout text=box(false);
        TextView who=text(label,20,INK,true),state=text("",15,talkingNow?V:SUB,true);
        put(text,who,-2);put(text,state,-2);add(row,text,0,-2,1);
        if(c==shown){lastTitle=who;currentCard=tile;}
        Runnable clock=()->state.setText(talkingNow?"Talking now   "+time(Math.max(0,(System.currentTimeMillis()-c.getDetails().getConnectTimeMillis())/1000)):"On hold");
        clock.run();clocks.add(clock);
        row.setContentDescription(label+(talkingNow?", talking now":", on hold"));
        return row;
    }
    /** One person in the conference, with only what the network allows for them. */
    private View member(Call c){
        String label=named(c);
        LinearLayout row=box(true);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(56));pad(row,14,4);
        row.setBackground(bg(14,ui.card));
        TextView who=text(label,17,INK,false);add(row,who,0,-2,1);
        Call.Details can=c.getDetails();
        if(can.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)){
            TextView alone=button("Talk alone",()->{if(c.getParent()!=null)c.splitFromConference();});
            alone.setContentDescription("Talk alone with "+label);add(row,alone,-2,48,0);
        }
        if(can.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)){
            gap(row,6);
            TextView remove=button("Remove",c::disconnect);remove.setTextColor(danger());
            remove.setContentDescription("Remove "+label);add(row,remove,-2,48,0);
        }
        return row;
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
        TextView caption=center(label,13,INK,false);
        caption.setAutoSizeTextTypeUniformWithConfiguration(8,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        put(col,caption,23);col.setSelected(on);col.setContentDescription(label);click(col,r);return col;
    }
    AlertDialog outputDialog;
    LinearLayout outputList,audioSlot;
    String outputKey;
    CallOutputs outputs(){
        return Calls.service==null?null:Calls.service.outputs;
    }
    public void audioChanged(){
        if(isFinishing()||isDestroyed()||Calls.current==null||!talking)return;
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
        boolean pending=audio!=null&&audio.pending!=null,headset=headset(audio);
        String key=(current==null?"":current.id+current.label)+pending+headset;
        if(audioSlot.getChildCount()>0&&key.equals(outputKey))return;
        outputKey=key;audioSlot.removeAllViews();
        int route=current==null?0:current.route;
        boolean loud=route==CallAudioState.ROUTE_SPEAKER;
        View control;
        if(headset){
            boolean external=route!=0&&route!=CallAudioState.ROUTE_EARPIECE;
            String label=pending?"Switching…":route==CallAudioState.ROUTE_BLUETOOTH?"Bluetooth":
                route==CallAudioState.ROUTE_WIRED_HEADSET?"Headset":loud?"Speaker":"Phone";
            control=control(current==null?"Speaker":current.icon(),label,external,this::openOutputs);
            control.setContentDescription("Choose audio output"+(current==null?"":", current output "+current.label));
        }else{
            // Without a headset there is nothing to choose. One tap is enough.
            control=control("Speaker","Speaker",loud,this::toggleSpeaker);
            control.setContentDescription("Speaker, "+(pending?"switching":loud?"on":"off"));
        }
        put(audioSlot,control,-2);
    }
    static boolean headset(CallOutputs audio){
        if(audio!=null)for(CallOutputs.Option option:audio.options)
            if(option.route==CallAudioState.ROUTE_BLUETOOTH||option.route==CallAudioState.ROUTE_WIRED_HEADSET)return true;
        return false;
    }
    private void toggleSpeaker(){
        CallOutputs audio=outputs();
        if(audio==null)return;
        int wanted=audio.active!=null&&audio.active.route==CallAudioState.ROUTE_SPEAKER?CallAudioState.ROUTE_EARPIECE:CallAudioState.ROUTE_SPEAKER;
        for(CallOutputs.Option option:audio.options)if(option.route==wanted){audio.choose(option.id);return;}
        openOutputs();
    }
    void closeOutputs(){if(outputDialog!=null)outputDialog.dismiss();}
    void openOutputs(){
        if(outputs()==null||outputDialog!=null)return;
        outputList=form();
        outputDialog=sheet().setTitle("Audio output")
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
            });
            row.setEnabled(audio.pending==null);
            put(outputList,row,58);gap(outputList,4);
        }
        if(!hasBluetooth){
            TextView note=text("To use Bluetooth, connect a headset with phone calls enabled.",13,SUB,false);
            note.setSingleLine(false);pad(note,10,6);put(outputList,note,-2);
        }
    }
    AlertDialog simDialog;
    private Call simCall;
    private List<PhoneAccountHandle> simAccounts;
    /** Dismissing never cancels the call. Rotation and a remote end also pass through here. */
    void closeSims(){
        AlertDialog open=simDialog;
        simDialog=null;simCall=null;simAccounts=null;
        if(open!=null)open.dismiss();
    }
    void updateSims(Call c){
        Calls service=Calls.service;
        if(service==null||!service.needsAccount(c)){closeSims();return;}
        List<PhoneAccountHandle> accounts=SimChoice.offered(c);
        if(simDialog!=null&&simCall==c&&accounts.equals(simAccounts))return;
        closeSims();
        if(isFinishing()||isDestroyed())return;
        LinearLayout list=form();
        List<SimChoice> choices=SimChoice.list(this,c);
        for(SimChoice choice:choices){
            LinearLayout row=box(false);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(56));pad(row,12,8);row.setBackground(bg(12,Aurora.alpha(V,23)));
            put(row,text(choice.label,17,INK,true),-2);
            if(!choice.detail.isEmpty()){
                TextView detail=text(choice.detail,14,SUB,false);
                detail.setSingleLine(false);put(row,detail,-2);
            }
            row.setContentDescription("Call with "+choice.label+(choice.detail.isEmpty()?"":", "+choice.detail));
            click(row,()->{
                if(service.selectAccount(c,choice.account))closeSims();
                else toast("Could not use this SIM. Choose again.");
            });
            put(list,row,-2);gap(list,6);
        }
        if(choices.isEmpty()){
            TextView note=text("No SIM is available for this call. Check that a SIM is active, then call again.",15,INK,false);
            note.setSingleLine(false);put(list,note,-2);
        }
        AlertDialog dialog=sheet().setTitle(choices.isEmpty()?"No SIM available":"Choose a SIM").setView(scroll(list))
            .setNegativeButton(choices.isEmpty()?"End call":"Cancel call",(d,i)->service.cancelAccount(c)).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d->service.cancelAccount(c));
        simDialog=dialog;simCall=c;simAccounts=accounts;
        dialog.show();
    }
    void tones(){numberPad(false);}
    void numberPad(boolean second){
        Call c=shown;
        if((c==null||c!=Calls.current||second&&!allowAdd(c)))return;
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
                    if(c!=Calls.current||c.getState()!=Call.STATE_ACTIVE)return;
                    key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    c.playDtmfTone(ch);root.postDelayed(c::stopDtmfTone,180);
                });
                if(second&&ch=='0')key.setOnLongClickListener(v->{insertDigit(number,"+");return true;});
                add(row,key,0,keyHeight(),1);
            }
            put(grid,row,-2);
        }
        AlertDialog.Builder builder=sheet().setTitle(second?"Add call":"Keypad").setView(scroll(grid));
        if(second)builder.setNegativeButton("Cancel",null);
        AlertDialog dialog=builder.setPositiveButton(second?"Call":"Done",null).create();
        digitsDialog=dialog;dialog.setOnDismissListener(d->{if(digitsDialog==dialog)digitsDialog=null;});
        dialog.show();dialog.getWindow().setGravity(Gravity.BOTTOM);
        if(second)dialog.getButton(-1).setOnClickListener(v->{
            String value=android.telephony.PhoneNumberUtils.stripSeparators(number.getText().toString());
            if(!value.matches("[+]?[0-9]+")){number.setError("Enter a phone number");return;}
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
}
