package app.iris;

import android.app.*;
import android.content.*;
import android.telecom.*;
import java.util.*;

public class Calls extends InCallService {
    static Calls service;
    static Call current;
    static Phone screen;
    static String session="";
    static boolean repeat;
    Call focus;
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
    final CallOutputs outputs=new CallOutputs(this);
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
        service=this;outputs.audio(getCallAudioState());observe(c);active.add(0,c);c.registerCallback(changes);update(true);
    }
    public void onCallRemoved(Call c){
        Pages.log(this,c);
        String n=ringingNumbers.remove(c);
        DisconnectCause cause=c.getDetails().getDisconnectCause();
        int code=cause==null?DisconnectCause.UNKNOWN:cause.getCode();
        c.unregisterCallback(changes);active.remove(c);update(false);
        if(n!=null&&(code==DisconnectCause.MISSED||code==DisconnectCause.REJECTED))
            Replies.missed(this,n,code==DisconnectCause.REJECTED);
        if(active.isEmpty()){outputs.clear();service=null;}
    }
    public void onBringToForeground(boolean showDialpad){if(current!=null)startActivity(intent());}
    Intent intent(){return new Intent(this,Phone.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);}
    String callerId,callerName,callerNumber;
    void identify(String raw){
        callerNumber=raw;callerName=raw;callerId=null;
        SharedPreferences prefs=getSharedPreferences("iris",0);
        String canonical=ContactImport.identity(android.telephony.PhoneNumberUtils.normalizeNumber(raw));
        for(String id:prefs.getStringSet("people",Collections.emptySet())){
            if(!ContactImport.identity(id).equals(canonical))continue;
            if(callerId!=null){callerId=null;return;}
            callerId=id;
        }
        if(callerId==null)return;
        callerName=prefs.getString("name"+callerId,raw);
        ContactImport.refreshCaller(this,prefs,callerId,session);
    }
    void update(boolean open){
        current=null;
        int best=0;
        for(Call c:active){
            int score=priority(c);
            if(score>best){current=c;best=score;}
        }
        if(focus!=current){
            callerNumber=null;focus=current;session=UUID.randomUUID().toString();repeat=false;
            if(current!=null&&current.getState()==Call.STATE_RINGING){
                String n=Rules.number(number(current));
                Rules r=new Rules(this);
                if("Family".equals(r.people.optString(n))){
                    long now=System.currentTimeMillis(),prior=r.prefs.getLong("family-"+Rules.hash(n),0);
                    repeat=now>=prior&&now-prior<180000;
                    r.prefs.edit().putLong("family-"+Rules.hash(n),now).apply();
                }
            }
        }
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(screen!=null)screen.refresh();
        if(current==null){nm.cancel(11);return;}
        if(!number(current).equals(callerNumber))identify(number(current));
        boolean ringing=current.getState()==Call.STATE_RINGING;
        NotificationChannel channel=new NotificationChannel("calls","Phone calls",NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null,null);nm.createNotificationChannel(channel);
        PendingIntent pi=PendingIntent.getActivity(this,1,intent(),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,"calls").setSmallIcon(R.drawable.signal)
            .setContentTitle(group(current)?"Conference call":callerName).setContentText(ringing?"Incoming call · Tap to open Iris":"Call in progress · Tap for controls")
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_CALL).setContentIntent(pi);
        if(ringing){
            b.setFullScreenIntent(pi,true);
            if(repeat)b.setContentText("Repeat family call within 3 minutes");
        }else b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,group(current)?"End conference":"End call",action("end")).build());
        nm.notify(11,b.build());
        if(open)try{startActivity(intent());}catch(Exception ignored){}
    }
}


