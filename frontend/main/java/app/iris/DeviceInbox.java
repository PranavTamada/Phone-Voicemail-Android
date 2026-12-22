package app.iris;

import android.app.AlertDialog;
import android.widget.*;
import java.util.List;

/** The Device voicemail sheet. CarrierInbox reads the provider. */
final class DeviceInbox extends CarrierInbox {
    final Main m;
    boolean deferred;
    AlertDialog dialog;
    TextView report,checkButton;
    DeviceInbox(Main owner){super(owner);m=owner;}
    void checkNow(){
        if(!permitted()){
            m.sheet().setTitle("Voicemail access")
                .setMessage("Android requires its Add voicemail permission even to open this inbox. Iris only reads the entries. It never adds, edits or deletes carrier messages.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->m.requestPermissions(new String[]{ACCESS},41)).show();
        }else{observe();scan(true);}
    }
    @Override void clear(){
        if(m.messages.removeIf(a->a.key.startsWith("v"))){
            if(m.selected!=null&&m.selected.key.startsWith("v")){m.selected=null;m.stop();}
            if(m.tab==0||m.tab==4)m.render();
        }
    }
    @Override void update(){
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
        m.wrap(l,"This does not activate carrier voicemail, change call forwarding, or let Iris record a cellular call.",14,m.SUB);
        m.gap(l,12);
        checkButton=m.button(role?"Check now":"Set as phone app",()->{
            if(role)checkNow();else{dialog.dismiss();m.setup();}
        });
        m.styleButton(checkButton,m.ui.hue,true);m.put(l,checkButton,48);update();
        ScrollView sc=new ScrollView(m);sc.addView(l);
        dialog=m.sheet().setTitle("Device voicemail").setView(sc).setPositiveButton("Done",null).show();
        dialog.setOnDismissListener(d->{report=null;checkButton=null;if(m.tab==5)m.render();});
    }
    @Override void listed(List<InboxItem> rows){
        if(m.isDestroyed())return;
        String key=m.selected==null?"":m.selected.key;
        m.messages.removeIf(a->a.key.startsWith("v"));
        for(InboxItem row:rows){
            m.messages.add(row);
            if(key.equals(row.key))m.selected=row;
        }
        m.mail.inbox.sort();
        displayChanges();
    }
    @Override void answer(String outcome){
        if(report==null && !m.isDestroyed())m.toast(outcome);
    }
    // Never tear down active playback when a new carrier item arrives.
    void displayChanges(){
        if(m.isDestroyed()||m.isFinishing()||!visible)return;
        if(m.mail.playback.player!=null&&m.mail.playback.player.isPlaying()){
            if(!deferred){deferred=true;main.postDelayed(()->{deferred=false;displayChanges();},900);}
            return;
        }
        if(m.tab==0||m.tab==4||m.tab==5)m.render();
    }
}
