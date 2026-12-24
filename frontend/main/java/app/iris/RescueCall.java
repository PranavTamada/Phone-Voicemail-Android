package app.iris;

import android.graphics.Color;
import android.os.*;
import android.telecom.Call;
import android.view.*;
import android.widget.*;

/**
 * Two last-resort call screens. One is for a call that Android took away from Iris after Iris was killed.
 * The other replaces the normal screen when drawing it fails. Both are plain on purpose.
 */
final class RescueCall {
    private final Phone phone;
    private final Handler timer=new Handler(Looper.getMainLooper()),later=new Handler(Looper.getMainLooper());
    private String shown="";
    boolean open;
    RescueCall(Phone phone){this.phone=phone;}
    void close(){timer.removeCallbacksAndMessages(null);later.removeCallbacksAndMessages(null);open=false;shown="";CallRescue.onScreen=false;}
    /** The notice would only cover this screen. It comes back when the owner leaves. */
    void visible(boolean yes){
        if(!open)return;
        CallRescue.onScreen=yes;CallRescue.check(phone);
    }
    /** Follows the call by asking Android, because Telecom no longer reports it here. */
    void follow(){
        timer.removeCallbacksAndMessages(null);
        if(phone.isFinishing())return;
        if(Calls.service!=null){close();phone.last=-1;phone.refresh();return;}
        if(!CallRescue.orphaned(phone)){
            CallRescue.check(phone);close();phone.finish();return;
        }
        if(!open){open=true;visible(phone.resumed);}
        boolean ringing=CallRescue.ringing(phone),mail=CallRescue.voicemail(phone),muted=CallRescue.muted(phone),loud=CallRescue.speaker(phone);
        String key=ringing+"|"+mail+"|"+muted+"|"+loud;
        if(!key.equals(shown)){shown=key;draw(ringing,mail,muted,loud);}
        timer.postDelayed(this::follow,700);
    }
    private void draw(boolean ringing,boolean mail,boolean muted,boolean loud){
        LinearLayout page=page();
        line(page,ringing?"Incoming call":mail?"Voicemail stopped":"Call in progress",28);
        line(page,ringing?"Iris was restarted while the phone was ringing.":
            mail?"The caller cannot hear you. Take the call or end it.":"Iris was restarted during this call. You are still connected.",17);
        gap(page);
        if(ringing){
            button(page,"Answer",0xff1b7f4c,()->CallRescue.answer(phone));
            button(page,"Decline",0xffb3261e,()->CallRescue.end(phone));
        }else{
            if(mail)button(page,"Take call",0xff1b7f4c,()->{CallRescue.take(phone);phone.toast("You are connected. The caller can hear you.");});
            else{
                button(page,muted?"Unmute":"Mute",0xff3b3f52,()->{
                    if(!CallRescue.mute(phone,!muted)){phone.toast("Use the phone's own call screen to mute");CallRescue.open(phone);}
                });
                button(page,loud?"Speaker off":"Speaker",0xff3b3f52,()->{
                    CallRescue.speaker(phone,!loud);
                    // Android usually leaves the speaker to the phone app that now owns the call. Its screen has the button.
                    later.postDelayed(()->{
                        if(!open || CallRescue.speaker(phone)!=loud)return;
                        phone.toast("Use Speaker on this screen");CallRescue.open(phone);
                    },700);
                });
            }
            button(page,"End call",0xffb3261e,()->{
                CallRescue.end(phone);
                later.postDelayed(()->{if(open && CallRescue.orphaned(phone))CallRescue.open(phone);},1500);
            });
        }
        button(page,"Open the phone's call screen",0xff262a38,()->CallRescue.open(phone));
    }
    /** The normal screen could not be drawn. The call itself is healthy and Telecom still talks to Iris. */
    void plain(Call call){
        LinearLayout page=page();
        boolean ringing=call.getState()==Call.STATE_RINGING;
        String name=Calls.service==null || Calls.service.callerName==null?Calls.number(call):Calls.service.callerName;
        line(page,name,30);line(page,ringing?"Incoming call":"Call in progress",17);gap(page);
        if(ringing){
            button(page,"Answer",0xff1b7f4c,()->{if(Calls.service!=null)Calls.service.respond(call,true,null);});
            button(page,"Decline",0xffb3261e,()->{if(Calls.service!=null)Calls.service.respond(call,false,null);});
            return;
        }
        button(page,"Mute or unmute",0xff3b3f52,()->{if(Calls.service!=null)Calls.service.setMuted(!Calls.service.outputs.muted);});
        button(page,"Speaker on or off",0xff3b3f52,()->{
            Calls service=Calls.service;
            if(service==null)return;
            int now=service.getCallAudioState()==null?0:service.getCallAudioState().getRoute();
            service.setAudioRoute(now==android.telecom.CallAudioState.ROUTE_SPEAKER?
                android.telecom.CallAudioState.ROUTE_WIRED_OR_EARPIECE:android.telecom.CallAudioState.ROUTE_SPEAKER);
        });
        button(page,"End call",0xffb3261e,call::disconnect);
    }
    private LinearLayout page(){
        LinearLayout page=new LinearLayout(phone);
        page.setOrientation(LinearLayout.VERTICAL);page.setGravity(Gravity.CENTER);
        int side=phone.dp(24);page.setPadding(side,side*2,side,side*2);
        ScrollView all=new ScrollView(phone);all.setFillViewport(true);all.setBackgroundColor(0xff0b0d14);
        all.addView(page,new ViewGroup.LayoutParams(-1,-2));
        phone.timer.removeCallbacksAndMessages(null);phone.wheel=null;
        phone.root.removeAllViews();phone.root.addView(all,new LinearLayout.LayoutParams(-1,-1));
        return page;
    }
    private void line(LinearLayout page,String text,int size){
        TextView v=new TextView(phone);v.setText(text);v.setTextSize(size);v.setTextColor(Color.WHITE);v.setGravity(Gravity.CENTER);
        page.addView(v,new LinearLayout.LayoutParams(-1,-2));
    }
    private void gap(LinearLayout page){page.addView(new Space(phone),new LinearLayout.LayoutParams(1,phone.dp(36)));}
    private void button(LinearLayout page,String text,int color,Runnable run){
        Button b=new Button(phone);b.setText(text);b.setAllCaps(false);b.setTextSize(18);b.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(phone.dp(18));b.setBackground(shape);b.setMinHeight(phone.dp(64));
        b.setOnClickListener(v->{run.run();if(open)timer.postDelayed(()->{shown="";follow();},250);});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=phone.dp(14);
        page.addView(b,p);
    }
}
