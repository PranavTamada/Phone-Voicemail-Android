package app.iris;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.telecom.*;
import android.widget.*;
import android.view.*;
import java.util.*;
import org.json.*;

final class Replies {
    final Main m;
    Replies(Main main){m=main;}
    void show(){
        m.getSystemService(NotificationManager.class).cancel(MissedCalls.NOTICE);
        LinearLayout l=m.box(false);m.pad(l,20,8);
        m.wrap(l,"Iris prepares a text draft after a missed call. Nothing is sent automatically.",15,m.INK);
        m.gap(l,10);
        Switch on=new Switch(m);on.setText("Missed call reminders");on.setTextSize(16);on.setTextColor(m.INK);
        on.setChecked(m.prefs.getBoolean("replyEnabled",false));m.put(l,on,48);
        m.wrap(l,"As default phone app, Iris keeps the last 12 missed or declined numbers on this phone. Switching off clears them.",13,m.SUB);
        m.gap(l,12);
        ScrollView sv=new ScrollView(m);sv.addView(l);
        AlertDialog d=m.sheet().setTitle("Missed call drafts").setView(sv).setPositiveButton("Done",null).show();
        on.setOnCheckedChangeListener((v,checked)->{
            SharedPreferences.Editor edit=m.prefs.edit().putBoolean("replyEnabled",checked);
            if(!checked)edit.remove(MissedCalls.DATA);
            edit.apply();d.dismiss();m.render();
            if(checked&&!m.isDialer())m.setup();else if(checked)m.toast("Reminders enabled for future missed calls");
        });
        JSONArray a=MissedCalls.history(m.prefs);
        for(int i=0;i<a.length();i++){
            JSONObject row=a.optJSONObject(i);if(row==null)continue;
            String n=row.optString("n");
            LinearLayout item=m.box(false);
            m.put(item,m.text(m.name(m.lookup(n)),17,m.INK,true),27);
            String note=(row.optBoolean("declined")?"Declined":"Missed")+"  ·  "+android.text.format.DateFormat.format("MMM d, h:mm a",row.optLong("at"));
            m.put(item,m.text(note,13,m.SUB,false),22);
            m.click(item,()->{d.dismiss();compose(n);});m.put(l,item,56);m.put(l,m.line(),1);
        }
        m.gap(l,12);
        m.put(l,m.button("Choose a contact",()->{
            d.dismiss();ArrayList<String> ids=new ArrayList<>(m.ids());ids.sort(Comparator.comparing(m::name));
            String[] names=new String[ids.size()];
            for(int i=0;i<names.length;i++)names[i]=m.name(ids.get(i))+"  ·  "+ids.get(i);
            m.sheet().setTitle("Request a voice note").setItems(names,(a1,i)->compose(Rules.number(ids.get(i)))).show();
        }),46);
        m.gap(l,10);
        m.wrap(l,"When a reply arrives, share the audio to Iris from the chat or import a saved audio file with +.",14,m.SUB);
    }
    void compose(String n){
        if(n.isEmpty()){m.toast("A full phone number is required");return;}
        Rules r=new Rules(m);
        String message=MissedCalls.draft(r,n);
        LinearLayout l=m.box(false);m.pad(l,20,10);
        m.wrap(l,n+"\n"+(r.people.has(n)?r.active+"  ·  "+r.people.optString(n):"Private reply · No status shared"),14,m.DARK);
        EditText field=new EditText(m);field.setText(message);field.setMaxLines(6);field.setTextSize(16);field.setTextColor(m.INK);
        m.input(l,field,"Reply","Enter a message");
        m.wrap(l,"Check the number and wording. You choose whether to copy or share this draft.",13,m.SUB);
        m.gap(l,14);
        m.put(l,m.button("Share draft",()->{
            String text=field.getText().toString().trim();if(text.isEmpty())return;
            m.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Choose the correct recipient"));
        }),46);
        ScrollView sv=new ScrollView(m);sv.addView(l);
        m.sheet().setTitle(m.name(m.lookup(n))).setView(sv).setNegativeButton("Close",null)
            .setPositiveButton("Copy",(d,i)->{m.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Iris reply",field.getText().toString()));}).show();
    }
}
