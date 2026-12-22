package app.iris;

import android.widget.*;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;

final class InboxTools {
    final LocalMail mail;
    final Main m;
    String search="";
    InboxTools(LocalMail mail){this.mail=mail;m=mail.m;}
    float speed(){return m.prefs.getFloat("speed",1);}
    void speedMenu(){
        float[] speeds={.75f,1f,1.25f,1.5f,2f};
        mail.choose("Playback speed",Arrays.asList("0.75×","1×","1.25×","1.5×","2×"),i->{
            m.prefs.edit().putFloat("speed",speeds[i]).apply();m.render();
        });
    }
    void sort(){
        m.messages.sort(Comparator.comparing((Main.Message row)->row.local==null || !row.local.pinned)
            .thenComparing(row->row.date,Comparator.reverseOrder()));
    }
    boolean matches(Main.Message row){
        if(search.isEmpty())return true;
        String fields=m.name(row.id)+" "+row.id+" "+m.source(row)+" "+android.text.format.DateFormat.format("yyyy-MM-dd MMM d",row.date);
        return fields.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT));
    }
    void header(){
        if(!mail.ready){
            if(mail.failed)m.item("Private library unavailable","Tap to retry",mail::available);
            else m.wrap(m.page,"Opening private library…",14,m.SUB);
            return;
        }
        LinearLayout tools=m.box(true);
        m.add(tools,m.button("Greetings",mail.greetings::show),0,48,1);m.gap(tools,6);
        m.add(tools,m.button("Schedules",mail.rules::show),0,48,1);m.gap(tools,6);
        m.add(tools,m.tool("More","Search and manage voicemail",this::menu),48,48,0);
        m.put(m.page,tools,48);
        if(!search.isEmpty())m.put(m.page,m.button("Clear search · "+search,()->{search="";m.render();}),48);
        if(mail.held>m.prefs.getInt("heldSeen",0))m.item("Damaged message set aside","Your other messages are safe. Tap for details.",this::damaged);
        if(!mail.warning.isEmpty())m.item("Earlier recordings",mail.warning,mail.settings::legacy);
        if(mail.free<16*1024*1024)m.item("Storage running low","Review saved messages",mail.settings::storage);
    }
    void damaged(){
        int count=mail.held;
        m.sheet().setTitle("Damaged message set aside").setMessage("Saving was interrupted, and Iris could not verify "+
            (count==1?"one voicemail":count+" voicemails")+" afterwards. The encrypted files are kept on this phone but cannot be played. "+
            "They are not included in backups. Your other messages are not affected.")
            .setNegativeButton("Close",null).setPositiveButton("Hide notice",(d,i)->{
                m.prefs.edit().putInt("heldSeen",count).apply();m.render();
            }).show();
    }
    void menu(){
        mail.choose("Local voicemail",Arrays.asList("Search by name, number, date or label","Select messages","Recycle bin","Storage and privacy","What will they hear?","Import an Iris reply"),i->{
            if(i==0)m.field("Search",search,"Try a caller, a label or a date like YYYY-MM-DD.",80,v->{search=v;m.filter=0;m.render();});
            if(i==1)select();
            if(i==2)bin();
            if(i==3)mail.settings.storage();
            if(i==4)mail.rules.preview("");
            if(i==5)mail.settings.importReply();
        });
    }
    String title(Message msg){
        String id=msg.contact.isEmpty()?"Unknown":msg.contact;
        return m.name(id)+" · "+android.text.format.DateFormat.format("MMM d, h:mm a",msg.date)+" · "+m.time((msg.duration+999)/1000);
    }
    void flag(Main.Message row,boolean played,boolean value){
        mail.update(c->{
            Message msg=c.messages.get(row.local.id);
            if(played)msg.read=value;else msg.favorite=value;
        },!played,null,()->m.toast("Could not save message state"));
    }
    void edit(Message msg,Consumer<Message> op){
        mail.update(c->op.accept(c.messages.get(msg.id)),null);
    }
    void open(String key){
        search="";m.filter=0;
        for(Main.Message row:m.messages)if(row.key.equals(key)){
            m.selected=row;m.open(0);
            m.page.post(()->{
                android.view.View panel=m.page.findViewWithTag("player");
                if(panel!=null && m.page.getParent() instanceof ScrollView)((ScrollView)m.page.getParent()).smoothScrollTo(0,panel.getTop());
            });
            return;
        }
        m.toast("Message no longer available");
    }
    void options(Message row){
        if(row==null)return;
        m.stop();
        List<String> labels=new ArrayList<>(Arrays.asList("Play in inbox",row.read?"Mark unread":"Mark read",row.favorite?"Remove favorite":"Favorite",
            row.pinned?"Unpin":"Pin to top",row.protect?"Unprotect":"Protect from deletion","Retention · "+policy(row.keepDays),
            "Link or unlink contact","Export WAV","Move to recycle bin"));
        if(!row.contact.isEmpty()){labels.add("Contact profile");labels.add("Call back");labels.add("Callback reminder");}
        mail.choose(title(row),labels,i->{
            switch(i){
                case 0:open("l"+row.id);break;
                case 1:edit(row,msg->msg.read=!msg.read);break;
                case 2:edit(row,msg->msg.favorite=!msg.favorite);break;
                case 3:edit(row,msg->msg.pinned=!msg.pinned);break;
                case 4:edit(row,msg->msg.protect=!msg.protect);break;
                case 5:mail.number("Days · 0 forever, -1 global",row.keepDays,-1,36500,v->edit(row,msg->msg.keepDays=v));break;
                case 6:link(row);break;
                case 7:mail.settings.export(row);break;
                case 8:trash(Collections.singleton(row.id));break;
                case 9:m.tab=1;m.detail=row.contact;m.render();break;
                case 10:m.dial=row.contact;m.open(2);break;
                case 11:mail.choose("Remind me",Arrays.asList("In 15 minutes","In one hour","Tomorrow","Cancel reminder"),
                    n->CallbackReminder.plan(m,row.contact,n));break;
            }
        });
    }
    void link(Message row){
        List<String> ids=mail.contacts();ids.add(0,"");
        List<String> labels=new ArrayList<>();for(String id:ids)labels.add(mail.person(id));
        mail.choose("Link recording",labels,i->mail.update(c->c.messages.get(row.id).contact=ids.get(i),
            ()->m.fx.result("Link changed",()->edit(row,msg->msg.contact=row.contact))));
    }
    String policy(int days){return days<0?"Global":days==0?"Forever":days+" days";}
    void select(){
        List<Message> rows=mail.data.inbox(null,false);
        if(rows.isEmpty()){m.toast("No local messages");return;}
        String[] labels=new String[rows.size()];for(int i=0;i<rows.size();i++)labels[i]=title(rows.get(i));
        Set<String> selected=new HashSet<>();
        m.sheet().setTitle("Select local messages").setMultiChoiceItems(labels,null,(d,i,on)->{
            if(on)selected.add(rows.get(i).id);else selected.remove(rows.get(i).id);
        }).setPositiveButton("Move to bin",(d,i)->trash(selected)).setNeutralButton("Mark read",(d,i)->mail.update(c->{
            for(String id:selected)c.messages.get(id).read=true;
        },null)).setNegativeButton("Cancel",null).show();
    }
    void trash(Set<String> ids){
        Set<String> move=new HashSet<>();
        for(String id:ids){Message row=mail.data.messages.get(id);if(row!=null&&!row.protect)move.add(id);}
        if(move.isEmpty()){m.toast("Select unprotected messages first");return;}
        mail.confirm("Move "+move.size()+" to recycle bin?","Protected messages stay in your inbox. Bin retention · "+policy(mail.data.binDays),"Move",()->mail.update(c->{
            for(String id:move){Message row=c.messages.get(id);if(!row.protect)row.deleted=System.currentTimeMillis();}
        },()->m.fx.result("Moved to bin",()->restore(move))));
    }
    void restore(Set<String> ids){
        mail.update(c->{for(String id:ids){Message msg=c.messages.get(id);msg.deleted=0;msg.keepDays=0;}},()->m.toast("Restored · kept indefinitely"));
    }
    void bin(){
        List<Message> rows=mail.data.inbox(null,true);List<String> labels=new ArrayList<>();
        for(Message msg:rows)labels.add(title(msg));
        if(rows.isEmpty()){m.toast("Recycle bin is empty");return;}
        mail.choose("Recycle bin",labels,i->{
            Message row=rows.get(i);
            mail.choose(title(row),Arrays.asList("Restore and keep","Delete permanently"),op->{
                if(op==0)restore(Collections.singleton(row.id));
                else mail.confirm("Delete permanently?","Exported copies will remain.","Delete",()->mail.update(c->{
                    Message saved=c.messages.get(row.id);if(saved.deleted>0&&!saved.protect)c.messages.remove(row.id);
                },null));
            });
        });
    }
    void profile(String id){
        m.section("Voicemail");
        if(!mail.ready){m.item("Open private library",null,mail::available);return;}
        List<String> assigned=new ArrayList<>();
        for(Rule r:mail.data.rules)if(r.contact.equals(id))assigned.add(mail.data.greetings.get(r.greeting).name);
        m.item("Assigned greeting",assigned.isEmpty()?"Choose a greeting":String.join(" · ",assigned),
            ()->mail.greetings.choose(g->mail.rules.edit(g,null,id)));
        m.item("What will they hear?",null,()->mail.rules.preview(id));
        int count=0;
        for(Message msg:mail.data.inbox(id,false)){
            count++;m.item((msg.read?"":"Unread · ")+msg.label,title(msg),()->options(msg));
        }
        for(Main.Message row:m.messages)if(row.local==null && id.equals(row.id)){
            count++;m.item("Device voicemail",m.stamp(row),()->open(row.key));
        }
        if(count==0)m.wrap(m.page,"No messages from this contact yet.",14,m.SUB);
        m.section("Call history");
        int calls=0;
        try{
            JSONArray log=new JSONArray(m.prefs.getString("events","[]"));
            for(int i=0;i<log.length();i++){
                JSONObject event=log.getJSONObject(i);
                if(!Directory.key(id).equals(Directory.key(event.optString("id"))) || Directory.key(id).isEmpty())continue;
                calls++;m.wrap(m.page,event.optString("kind")+" · "+android.text.format.DateFormat.format("MMM d, h:mm a",event.optLong("date"))+" · "+m.time(event.optInt("sec")),15,m.INK);
            }
        }catch(JSONException ignored){}
        if(calls==0)m.wrap(m.page,"No calls in Iris history.",14,m.SUB);
        m.section("Contact tools");
    }
}
