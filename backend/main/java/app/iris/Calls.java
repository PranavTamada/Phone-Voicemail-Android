package app.iris;

import android.app.*;
import android.content.*;
import android.telecom.*;
import java.util.*;

public class Calls extends InCallService {
    static Calls service;
    static volatile Call current;
    static CallScreen screen;
    static String session="";
    static boolean repeat;
    final MailControl mail=voicemail();
    /** The phone works without voicemail, whatever is wrong with it. */
    private MailControl voicemail(){
        try{return new Voicemail(this);}
        catch(RuntimeException | LinkageError broken){
            return new MailControl(this){
                String label(Call call){return "";}
                void request(CallScreen screen,Call call){}
            };
        }
    }
    boolean voicemailOwns(Call c){return Faults.ask("voicemail",false,()->mail.owns(c));}
    @Override public void onCreate(){super.onCreate();Faults.install(this);}
    Call focus;
    final Map<Call,String> names=new IdentityHashMap<>();
    final Map<Call,String> ringingNumbers=new IdentityHashMap<>();
    void observe(Call c){
        if(c.getState()==Call.STATE_RINGING)ringingNumbers.put(c,number(c));
        if(c.getState()==Call.STATE_ACTIVE||c.getState()==Call.STATE_HOLDING)ringingNumbers.remove(c);
    }

    PendingIntent action(String verb){
        Intent i=intent().setAction(verb).setData(android.net.Uri.parse("iris:"+session));
        return PendingIntent.getActivity(this,2,i,PendingIntent.FLAG_IMMUTABLE);
    }
    ArrayList<Call> active=new ArrayList<>();
    static boolean top(Call c){
        return c!=null&&c.getParent()==null&&c.getState()!=Call.STATE_DISCONNECTED
                &&c.getState()!=Call.STATE_DISCONNECTING;
    }
    static boolean connected(Call c){
        return top(c)&&(c.getState()==Call.STATE_ACTIVE||c.getState()==Call.STATE_HOLDING);
    }
    static boolean group(Call c){
        return c!=null&&(c.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE)||!c.getChildren().isEmpty());
    }
    static Call partner(Call c,boolean mergeOnly){
        if(!connected(c)||service==null)return null;
        for(Call other:service.active){
            if(other==c||!connected(other))continue;
            if(!mergeOnly||c.getConferenceableCalls().contains(other)||other.getConferenceableCalls().contains(c))return other;
        }
        return null;
    }
    static boolean canMerge(Call c){
        return connected(c)&&(partner(c,true)!=null||c.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE));
    }
    static boolean merge(Call c){
        if(c!=current||!canMerge(c))return false;
        Call other=partner(c,true);
        if(other==null)c.mergeConference();
        else if(c.getConferenceableCalls().contains(other))c.conference(other);
        else other.conference(c);
        return true;
    }
    static int priority(Call c){
        if(!top(c))return 0;
        switch(c.getState()){
            case Call.STATE_RINGING:return 6;
            case Call.STATE_CONNECTING:case Call.STATE_DIALING:case Call.STATE_SELECT_PHONE_ACCOUNT:return 5;
            case Call.STATE_ACTIVE:return group(c)?4:3;
            case Call.STATE_HOLDING:return 1;
            default:return 2;
        }
    }
    public void onCanAddCallChanged(boolean allowed){update(false);}
    Call.Callback changes=new Call.Callback(){
        public void onConferenceableCallsChanged(Call c,List<Call> others){update(false);}
        public void onParentChanged(Call c,Call parent){update(false);}
        public void onChildrenChanged(Call c,List<Call> children){update(false);}
        public void onStateChanged(Call c,int state){observe(c);update(false);}
        public void onDetailsChanged(Call c,Call.Details d){observe(c);update(false);}
    };
    static String number(Call c){
        if(c==null||c.getDetails().getHandle()==null)return "Private";
        String n=c.getDetails().getHandle().getSchemeSpecificPart();return n==null||n.isEmpty()?"Private":n;
    }
    private final Set<Call> handled=Collections.newSetFromMap(new IdentityHashMap<>());
    void respond(Call target,boolean answer,String sms){
        if(target!=null && current==target && voicemailOwns(target)){respondOverVoicemail(target,answer,sms);return;}
        if(target==null || current!=target || target.getState()!=Call.STATE_RINGING || !handled.add(target))return;
        Faults.guard("voicemail",()->mail.normal(target));
        try{
            if(answer)target.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY);
            else target.reject(sms!=null,sms);
        }catch(RuntimeException failure){
            handled.remove(target);
            if(screen!=null)screen.toast("Call control unavailable");
        }
    }
    /** The owner's Answer or Decline beats voicemail, even after voicemail asked Telecom to answer. */
    private void respondOverVoicemail(Call target,boolean answer,String sms){
        boolean ringing=target.getState()==Call.STATE_RINGING;
        if(!Faults.ask("voicemail",true,()->mail.ownerChose(target,answer)))return;
        try{
            if(answer){if(ringing)target.answer(VideoProfile.STATE_AUDIO_ONLY);}
            else{
                if(ringing && sms!=null)target.reject(true,sms);
                // An answer may already be on its way, and reject does nothing to an answered call.
                target.disconnect();
            }
        }catch(RuntimeException failure){
            if(screen!=null)screen.toast("Call control unavailable");
        }
    }
    boolean answerForMail(Call target){
        if(target==null || current!=target || !mail.owns(target) || active.size()!=1 ||
            target.getState()!=Call.STATE_RINGING || !handled.add(target))return false;
        try{stopAnnouncement();target.answer(VideoProfile.STATE_AUDIO_ONLY);return true;}
        catch(RuntimeException unavailable){handled.remove(target);return false;}
    }
    private final Set<Call> accountSent=Collections.newSetFromMap(new IdentityHashMap<>());
    /** True until the owner picks a SIM. Telecom may take a moment to leave this state afterwards. */
    boolean needsAccount(Call c){
        return c!=null&&c==current&&c.getState()==Call.STATE_SELECT_PHONE_ACCOUNT&&!accountSent.contains(c);
    }
    boolean selectAccount(Call c,PhoneAccountHandle account){
        if(!needsAccount(c)||!SimChoice.offered(c).contains(account))return false;
        accountSent.add(c);
        try{
            // false: use this SIM for one call and leave the system default alone.
            c.phoneAccountSelected(account,false);
            return true;
        }catch(RuntimeException failure){
            accountSent.remove(c);
            return false;
        }
    }
    void cancelAccount(Call c){
        if(!needsAccount(c))return;
        try{c.disconnect();}
        catch(RuntimeException failure){if(screen!=null)screen.toast("Call control unavailable");}
    }
    public void onDestroy(){
        Faults.guard("voicemail",mail::shutdown);Faults.guard("announcement",this::stopAnnouncement);
        Faults.guard("flip",flip::stop);outputs.clear();
        for(Call call:active)Faults.guard("call list",()->call.unregisterCallback(changes));
        if(service==this){service=null;current=null;session="";if(screen!=null)screen.finish();}
        proximity.release(0);later.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    final CallOutputs outputs=new CallOutputs(this);
    final Proximity proximity=new Proximity(this);
    final FlipSilence flip=new FlipSilence(this,()->{quiet=true;stopAnnouncement();});
    public void onCallAudioStateChanged(CallAudioState state){outputs.audio(state);}
    public void onMuteStateChanged(boolean muted){outputs.setMuted(muted);}
    @android.annotation.TargetApi(34)
    public void onAvailableCallEndpointsChanged(List<CallEndpoint> endpoints){
        CallOutputs.Modern.available(outputs,endpoints);
    }
    @android.annotation.TargetApi(34)
    public void onCallEndpointChanged(CallEndpoint endpoint){
        outputs.active=CallOutputs.Modern.option(endpoint);outputs.changed();
    }
    public void onCallAdded(Call c){
        if(active.contains(c)){update(false);return;}
        // The call is shown first. Everything that is only useful comes after it and may fail alone.
        service=this;active.add(0,c);c.registerCallback(changes);
        Faults.guard("audio",()->outputs.audio(getCallAudioState()));
        Faults.guard("call list",()->observe(c));
        Faults.guard("voicemail",()->mail.added(c));
        update(true);
    }
    public void onCallRemoved(Call c){
        Faults.guard("voicemail",()->mail.removed(c));handled.remove(c);accountSent.remove(c);
        String savedName=names.remove(c),n=ringingNumbers.remove(c);
        c.unregisterCallback(changes);active.remove(c);update(false);
        Faults.guard("history",()->record(c,savedName,n));
        if(active.isEmpty()){outputs.clear();service=null;}
    }
    private void record(Call c,String savedName,String n){
        CallHistory.log(this,c,savedName);
        if(c.getDetails().getConnectTimeMillis()>0)CallbackReminder.cancel(this,number(c));
        Call.Details details=c.getDetails();
        if(details.getCallDirection()==Call.Details.DIRECTION_INCOMING){
            String key=PhoneBook.key(number(c));
            SharedPreferences p=getSharedPreferences("iris",0);
            if(!key.isEmpty()&&details.getConnectTimeMillis()>0)p.edit().remove("short:"+key).apply();
            else if(!key.isEmpty()&&details.getDisconnectCause()!=null&&details.getDisconnectCause().getCode()==DisconnectCause.MISSED
                &&System.currentTimeMillis()-details.getCreationTimeMillis()<12000)
                p.edit().putInt("short:"+key,p.getInt("short:"+key,0)+1).apply();
        }
        DisconnectCause cause=c.getDetails().getDisconnectCause();
        int code=cause==null?DisconnectCause.UNKNOWN:cause.getCode();
        if(n!=null&&(code==DisconnectCause.MISSED||code==DisconnectCause.REJECTED))
            MissedCalls.missed(this,n,code==DisconnectCause.REJECTED,savedName);
    }
    public void onBringToForeground(boolean showDialpad){if(current!=null)startActivity(intent());}
    Intent intent(){return Screens.phone(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);}
    String callerId,callerName,callerNumber;
    void identify(String raw){
        callerNumber=raw;callerName=raw;callerId=null;
        SharedPreferences prefs=getSharedPreferences("iris",0);
        String canonical=PhoneBook.identity(android.telephony.PhoneNumberUtils.normalizeNumber(raw));
        for(String id:prefs.getStringSet("people",Collections.emptySet())){
            if(!PhoneBook.identity(id).equals(canonical))continue;
            if(callerId!=null){callerId=null;return;}
            callerId=id;
        }
        if(callerId==null){
            if(current!=null&&android.os.Build.VERSION.SDK_INT>=30){
                CharSequence contact=current.getDetails().getContactDisplayName();
                if(contact!=null&&!contact.toString().trim().isEmpty())callerName=contact.toString();
            }
            if(raw.equals(callerName)&&!canonical.isEmpty()&&checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0){
                String token=session;
                new Thread(()->{
                    String label=PhoneBook.lookupName(this,raw);
                    if(label==null)return;
                    getMainExecutor().execute(()->{
                        if(service!=this||!token.equals(session)||!raw.equals(callerNumber)||current==null)return;
                        callerName=label;
                        if(screen!=null)screen.renameCaller(raw,label);
                        update(false);
                    });
                },"IrisNumberLookup").start();
            }
            return;
        }
        callerName=prefs.getString("name"+callerId,raw);
        PhoneBook.refreshCaller(this,prefs,callerId,session);
    }
    android.speech.tts.TextToSpeech announcer;
    boolean announced,quiet;
    String warning;
    void stopAnnouncement(){
        if(announcer!=null){announcer.stop();announcer.shutdown();announcer=null;}
    }
    void announce(){
        if(announced||quiet||callerName==null||callerName.equals(callerNumber)||!getSharedPreferences("iris",0).getBoolean("announce",false))return;
        if(getSystemService(android.media.AudioManager.class).getRingerMode()!=android.media.AudioManager.RINGER_MODE_NORMAL||
            getSystemService(NotificationManager.class).getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL)return;
        String token=session;announced=true;
        announcer=new android.speech.tts.TextToSpeech(this,status->getMainExecutor().execute(()->{
            if(status==0&&announcer!=null&&token.equals(session)&&current!=null&&current.getState()==Call.STATE_RINGING){
                announcer.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
                if(OfflineVoice.select(announcer))announcer.speak("Call from "+callerName,0,null,token);
            }
        }));
    }
    void update(boolean open){
        Call next=null;
        int best=0;
        for(Call c:active){
            int score=priority(c);
            if(score>best){next=c;best=score;}
        }
        current=next;
        if(focus!=current){
            stopAnnouncement();announced=false;quiet=false;warning=null;rang=android.os.SystemClock.elapsedRealtime();
            callerNumber=null;focus=current;session=UUID.randomUUID().toString();repeat=false;
            if(current!=null&&current.getState()==Call.STATE_RINGING)Faults.guard("caller rules",this::classify);
        }
        if(current!=null&&!number(current).equals(callerNumber)){
            String raw=number(current);
            if(!Faults.guard("caller name",()->identify(raw))){callerNumber=raw;callerName=raw;callerId=null;}
        }
        Faults.guard("ringing extras",()->{
            if(current==null||current.getState()!=Call.STATE_RINGING){stopAnnouncement();flip.stop();}
            else flip.start();
        });
        Faults.guard("voicemail",mail::changed);
        Faults.guard("proximity",proximity::update);
        if(screen!=null)Faults.guard("call screen",()->screen.refresh());
        Faults.guard("call notification",this::announceCall);
        // Android gives a screen no touches while it slides in. A call must be answerable at once.
        if(open&&current!=null)try{startActivity(intent(),ActivityOptions.makeCustomAnimation(this,0,0).toBundle());}catch(Exception ignored){}
    }
    private void classify(){
        String n=PhoneBook.key(number(current));
        Rules r=new Rules(this);r.resolve();
        SharedPreferences p=r.prefs;
        long now=System.currentTimeMillis(),prior=p.getLong("lastRing:"+n,0);
        boolean trusted=p.getBoolean("trusted:"+n,false)||"Family".equals(r.people.optString(n));
        boolean again=!n.isEmpty()&&now>=prior&&now-prior<180000;
        repeat=trusted&&again&&p.getBoolean("bypass",true);
        if(!n.isEmpty())p.edit().putLong("lastRing:"+n,now).apply();
        boolean spam=p.getBoolean("spam:"+n,false);
        if(!trusted&&(spam||p.getInt("short:"+n,0)>=3))warning=spam?"Marked as spam":"Possible spam · repeated short calls";
        if(warning==null&&android.os.Build.VERSION.SDK_INT>=30&&current.getDetails().getCallerNumberVerificationStatus()==Connection.VERIFICATION_STATUS_FAILED)
            warning="Network could not verify this number";
        boolean busy=!"Available".equals(r.active)&&p.getBoolean("quiet",false);
        quiet=!repeat&&(busy||spam&&p.getBoolean("silenceSpam",false));
        if(quiet&&active.size()==1)try{getSystemService(TelecomManager.class).silenceRinger();}catch(SecurityException ignored){}
    }
    /** The call screen came to the front or left it. */
    void seen(){if(current!=null&&current.getState()==Call.STATE_RINGING)announceCall();}
    private static final long APPEARS=1300;
    private final android.os.Handler later=new android.os.Handler(android.os.Looper.getMainLooper());
    private long rang;
    private String channel="";
    /**
     * Android draws a call banner over the circle, although the circle is already there. So the banner waits for the
     * call screen and comes only when that does not appear. A locked or dark phone gets everything at once.
     */
    private boolean banner(){
        if(screen!=null&&screen.visible())return false;
        if(getSystemService(KeyguardManager.class).isKeyguardLocked()||!getSystemService(android.os.PowerManager.class).isInteractive())return true;
        long left=rang+APPEARS-android.os.SystemClock.elapsedRealtime();
        if(left<=0)return true;
        later.removeCallbacksAndMessages(null);
        later.postDelayed(()->{if(service==this)Faults.guard("call notification",this::seen);},left+20);
        return false;
    }
    private void announceCall(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(current==null){nm.cancel(11);later.removeCallbacksAndMessages(null);channel="";return;}

        boolean ringing=current.getState()==Call.STATE_RINGING;
        names.put(current,callerName);
        boolean banner=ringing&&Faults.ask("call banner",true,this::banner);
        String wanted=banner?"calls":"calls-shown";
        NotificationChannel kind=new NotificationChannel(wanted,banner?"Phone calls":"Calls on the screen",
            banner?NotificationManager.IMPORTANCE_HIGH:NotificationManager.IMPORTANCE_LOW);
        kind.setSound(null,null);nm.createNotificationChannel(kind);
        // A notification that is already showing keeps its old kind.
        if(!wanted.equals(channel)&&!channel.isEmpty())nm.cancel(11);
        channel=wanted;
        PendingIntent pi=PendingIntent.getActivity(this,1,intent(),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,wanted).setSmallIcon(R.drawable.signal)
            .setContentTitle(group(current)?"Conference call":callerName).setContentText(ringing?"Incoming call · Tap to open Iris":"Call in progress · Tap for controls")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_CALL).setContentIntent(pi);
        if(ringing){
            if(banner)b.setFullScreenIntent(pi,true);
            b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Decline",action("decline")).build());
            b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Answer",action("answer")).build());
            if(repeat)b.setContentText("Repeat trusted call within 3 minutes");
            else if(warning!=null)b.setContentText(warning);
            Faults.guard("announcement",this::announce);
        }else b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,group(current)?"End conference":"End call",action("end")).build());
        try{nm.notify(11,b.build());}catch(SecurityException denied){ /* Preserve the in-call screen. */ }
    }
}


