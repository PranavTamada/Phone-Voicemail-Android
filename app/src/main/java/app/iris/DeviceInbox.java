package app.iris;

import android.app.AlertDialog;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;

import android.provider.VoicemailContract.Voicemails;
import android.widget.*;
import java.util.*;
import java.io.IOException;

/** Read-only access to audio already deposited in Android's voicemail provider. */
final class DeviceInbox {
    final Main m;
    final Handler main=new Handler(Looper.getMainLooper());
    boolean visible,registered,checking,deferred;
    static final String ACCESS="com.android.voicemail.permission.ADD_VOICEMAIL";
    boolean permitted(){return m.checkSelfPermission(ACCESS)==0;}
    void checkNow(){
        if(!permitted()){
            m.sheet().setTitle("Voicemail access")
                .setMessage("Android requires its Add voicemail permission even to open this inbox. Iris only reads the entries. It never adds, edits or deletes carrier messages.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->m.requestPermissions(new String[]{ACCESS},41)).show();
        }else{observe();scan(true);}
    }
    int generation;
    String lastResult="";
    AlertDialog dialog;
    TextView report,checkButton;
    final Runnable refresh=()->scan(false);
    final ContentObserver changes=new ContentObserver(main){
        public void onChange(boolean self){
            if(!visible||!enabled())return;
            main.removeCallbacks(refresh);main.postDelayed(refresh,600);
        }
    };
    DeviceInbox(Main owner){m=owner;}
    boolean enabled(){return m.prefs.getBoolean("sync",false);}
    String summary(){
        if(!m.isDialer())return "Phone role required";
        if(!permitted())return "Tap Check now to allow voicemail access.";
        if(checking)return "Checking Android’s inbox…";
        if(!lastResult.isEmpty())return lastResult;
        return enabled()?"Refresh while Iris is open":"Check for existing recordings";
    }
    void opened(){
        if(visible&&enabled()&&m.isDialer()&&permitted()){
            observe();scan(false);
        }
    }
    void start(){
        visible=true;
        if(!m.isDialer()||!permitted()){clear();update();return;}
        if(enabled()){observe();scan(false);}
    }
    void observe(){
        if(!visible||registered||!m.isDialer()||!enabled()||!permitted())return;
        try{
            m.getContentResolver().registerContentObserver(Voicemails.CONTENT_URI,true,changes);
            registered=true;
        }catch(SecurityException ignored){}
    }
    void stop(){
        visible=false;generation++;checking=false;
        main.removeCallbacks(refresh);
        if(registered){m.getContentResolver().unregisterContentObserver(changes);registered=false;}
    }
    void clear(){
        if(m.messages.removeIf(a->a.key.startsWith("v"))){
            if(m.selected!=null&&m.selected.key.startsWith("v")){m.selected=null;m.stop();}
            if(m.tab==0||m.tab==4)m.render();
        }
    }
    void update(){
        if(report!=null)report.setText(summary());
        if(checkButton!=null){checkButton.setEnabled(!checking);checkButton.setAlpha(checking?.5f:1f);}
    }
    void show(){
        LinearLayout l=m.box(false);m.pad(l,21,8);
        m.wrap(l,"Iris can play messages your carrier has already made available to Android.",15,m.INK);
        m.gap(l,14);
        LinearLayout box=m.box(false);m.pad(box,14,12);box.setBackground(m.glass(18));
        m.put(box,m.caption("Device inbox"),25);
        report=m.text("",15,m.INK,true);report.setSingleLine(false);m.put(box,report,-2);m.put(l,box,-2);
        m.gap(l,12);
        boolean role=m.isDialer();
        if(role){
            Switch sw=new Switch(m);sw.setText("Refresh while Iris is open");sw.setTextColor(m.INK);sw.setTextSize(14);
            sw.setChecked(enabled());m.put(l,sw,50);
            sw.setOnCheckedChangeListener((v,on)->{
                m.prefs.edit().putBoolean("sync",on).apply();
                if(on){observe();checkNow();}
                else{
                    stop();visible=true;lastResult="Automatic refresh off";update();
                }
            });
        }
        m.wrap(l,"This does not activate Jio voicemail, change call forwarding, or let Iris record a cellular call.",14,m.SUB);
        m.gap(l,12);
        checkButton=m.button(role?"Check now":"Set as phone app",()->{
            if(role)checkNow();else{dialog.dismiss();m.setup();}
        });
        m.styleButton(checkButton,m.ui.hue,true);m.put(l,checkButton,48);update();
        ScrollView sc=new ScrollView(m);sc.addView(l);
        dialog=m.sheet().setTitle("Device voicemail").setView(sc).setPositiveButton("Done",null).show();
        dialog.setOnDismissListener(d->{report=null;checkButton=null;if(m.tab==5)m.render();});
    }
    // Never tear down active playback when a new carrier item arrives.
    void displayChanges(){
        if(m.isDestroyed()||m.isFinishing()||!visible)return;
        if(m.player!=null&&m.player.isPlaying()){
            if(!deferred){deferred=true;main.postDelayed(()->{deferred=false;displayChanges();},900);}
            return;
        }
        if(m.tab==0||m.tab==4||m.tab==5)m.render();
    }
    void scan(boolean manual){
        if(!visible||checking||!m.isDialer()||!permitted())return;
        checking=true;update();
        final int seq=++generation;
        new Thread(()->{
            List<Main.Message> list=new ArrayList<>();
            String result;boolean ok=false;
            try(Cursor c=m.getContentResolver().query(Voicemails.CONTENT_URI,
                new String[]{Voicemails._ID,Voicemails.NUMBER,Voicemails.DATE,Voicemails.DURATION,Voicemails.TRANSCRIPTION,Voicemails.HAS_CONTENT},null,null,null)){
                if(c==null)throw new IOException();
                int pending=0;
                while(c.moveToNext()){
                    String k="v"+c.getLong(0);if(m.prefs.getBoolean("hide"+k,false))continue;
                    if(c.getInt(5)==0){pending++;continue;}
                    Uri u=ContentUris.withAppendedId(Voicemails.CONTENT_URI,c.getLong(0));
                    String n=c.getString(1),s=c.getString(4);
                    list.add(new Main.Message(k,n==null||n.isEmpty()?"Private":m.lookup(n),
                            s==null||s.isEmpty()?"Carrier voicemail":s,c.getLong(2),u,c.getInt(3)));
                }
                ok=true;
                if(list.isEmpty())result=pending>0?"Messages listed, but no audio is available.":"No voicemail audio available to Iris.";
                else result=list.size()==1?"1 recording listed in Android":"Android lists "+list.size()+" recordings";
            }catch(SecurityException e){result="Android denied access to device voicemail.";}
            catch(Exception e){result="The device voicemail provider is unavailable.";}
            final String outcome=result;final boolean success=ok;
            main.post(()->{
                if(!visible||seq!=generation||m.isDestroyed())return;
                checking=false;lastResult=outcome;update();
                if(success){
                    String key=m.selected==null?"":m.selected.key;
                    m.messages.removeIf(a->a.key.startsWith("v"));
                    for(Main.Message v:list)if(!m.prefs.getBoolean("hide"+v.key,false)){
                        m.messages.add(v);if(key.equals(v.key))m.selected=v;
                    }
                    m.messages.sort((a,b)->Long.compare(b.date,a.date));
                    displayChanges();
                }else clear();
                if(manual&&report==null)m.toast(outcome);
            });
        },"IrisDeviceInbox").start();
    }
}

