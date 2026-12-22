package app.iris;

import android.app.*;
import android.widget.*;
import android.telecom.*;
import android.Manifest;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;

final class RuleEditor {
    final LocalMail mail;
    final Main m;
    RuleEditor(LocalMail mail){this.mail=mail;m=mail.m;}
    String audience(Rule r){
        return !r.contact.isEmpty()?m.name(r.contact):!r.group.isEmpty()?r.group:"Known callers";
    }
    void show(){
        if(!mail.available())return;
        Catalog c=mail.data;
        List<String> list=new ArrayList<>(Arrays.asList("＋  New assignment","Change priorities","Contact groups","What will they hear?"));
        int n=0;
        for(Rule r:c.rules){
            String when=r.until>0?"Until "+Instant.ofEpochMilli(r.until).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0):
                r.start.equals(r.end)?"All day":r.start+" – "+r.end;
            list.add(++n+"   "+c.greetings.get(r.greeting).name+" · "+audience(r)+"\n"+when+(r.busy?" · Busy":"")+(!r.sim.isEmpty()?" · One SIM":""));
        }
        mail.choose("Schedules and assignments",list,i->{
            if(i==0)mail.greetings.choose(g->edit(g,null,""));
            else if(i==1)priority();
            else if(i==2)groups();
            else if(i==3)preview("");
            else {
                Rule r=c.rules.get(i-4);
                List<String> ops=new ArrayList<>(Arrays.asList("Move to first","Remove"));
                if(r.until==0)ops.add("Edit assignment");
                mail.choose(audience(r),ops,j->{
                    if(j==2){edit(c.greetings.get(r.greeting),r,r.contact);return;}
                    mail.update(copy->{copy.rules.removeIf(x->x.id.equals(r.id));if(j==0)copy.rules.add(0,r);},this::show);
                });
            }
        });
    }
    void priority(){
        List<Priority> order=mail.data.order;List<String> labels=new ArrayList<>();
        for(Priority p:order)labels.add((labels.size()+1)+"   "+p.label);
        mail.choose("Move to highest priority",labels,i->mail.update(c->{
            Priority category=order.get(i);c.order.remove(category);c.order.add(0,category);
        },this::priority));
    }
    void groups(){
        List<String> names=new ArrayList<>(mail.data.groups.keySet());names.add(0,"＋  New group");
        mail.choose("Contact groups",names,i->{
            if(i==0)m.field("Group name","","A person can belong to several groups.",48,n->{
                if(mail.data.groups.containsKey(n))m.toast("Group already exists");else members(n);
            });
            else members(names.get(i));
        });
    }
    void members(String name){
        List<String> ids=mail.contacts();
        if(ids.isEmpty()){m.toast("Add a person in Contacts first");return;}
        String[] people=new String[ids.size()];boolean[] checked=new boolean[ids.size()];
        for(int i=0;i<ids.size();i++){
            people[i]=mail.person(ids.get(i));checked[i]=mail.data.groups.getOrDefault(name,Collections.emptySet()).contains(ids.get(i));
        }
        AlertDialog.Builder sheet=m.sheet().setTitle(name).setMultiChoiceItems(people,checked,(d,i,v)->checked[i]=v)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,k)->mail.update(c->{
                Set<String> group=new HashSet<>();for(int i=0;i<ids.size();i++)if(checked[i])group.add(ids.get(i));
                c.groups.put(name,group);
            },this::show));
        if(mail.data.groups.containsKey(name))sheet.setNeutralButton("Delete",(d,i)->mail.confirm("Delete group?",
            "Removes assignments to this group. Contacts are kept.","Delete",()->mail.update(c->{
                c.groups.remove(name);c.rules.removeIf(r->name.equals(r.group));
            },this::show)));
        sheet.show();
    }
    EditText input(LinearLayout panel,String label,Object value,String example){
        EditText field=new EditText(m);field.setSingleLine();if(value!=null)field.setText(value.toString());
        m.input(panel,field,label,example);return field;
    }
    LocalDate date(EditText e){String s=e.getText().toString().trim();return s.isEmpty()?null:LocalDate.parse(s);}
    LocalTime time(EditText e){return LocalTime.parse(e.getText().toString().trim());}
    void account(Consumer<String> set,TextView button){
        List<String> ids=new ArrayList<>(Collections.singletonList(""));
        List<String> labels=new ArrayList<>(Collections.singletonList("Any SIM"));
        boolean granted=m.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==0;
        if(granted)try{
            TelecomManager tm=m.getSystemService(TelecomManager.class);
            for(PhoneAccountHandle h:tm.getCallCapablePhoneAccounts()){
                PhoneAccount p=tm.getPhoneAccount(h);
                if(p!=null && p.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)){
                    ids.add(Rules.hash(h.getComponentName().flattenToString()+"/"+h.getId()));labels.add(String.valueOf(p.getLabel()));
                }
            }
        }catch(SecurityException ignored){}
        if(!granted)labels.add("Allow access to SIM labels");
        mail.choose("Calling account",labels,i->{
            if(i>=ids.size()){m.directory.permission(Manifest.permission.READ_PHONE_STATE,82);return;}
            set.accept(ids.get(i));button.setText(labels.get(i));
        });
    }
    TextView sim(LinearLayout form,String value,Consumer<String> set){
        TextView button=m.button(value.isEmpty()?"Any SIM":"Selected SIM",()->{});
        m.click(button,()->account(set,button));m.put(form,button,48);return button;
    }
    void edit(Greeting g,Rule old,String contact){
        Rule r=new Rule();r.contact=contact;
        if(old!=null){r.id=old.id;r.group=old.group;r.sim=old.sim;r.days=old.days;r.start=old.start;r.end=old.end;
            r.first=old.first;r.last=old.last;r.busy=old.busy;r.exceptions.addAll(old.exceptions);}
        r.greeting=g.id;
        LinearLayout f=m.form();
        TextView target=m.button(audience(r),()->{});
        m.click(target,()->{
            List<String> ids=mail.contacts(),groups=new ArrayList<>(mail.data.groups.keySet());
            List<String> labels=new ArrayList<>();labels.add("All known callers");
            for(String group:groups)labels.add("Group · "+group);
            for(String id:ids)labels.add(mail.person(id));
            mail.choose("Who will hear it?",labels,i->{
                r.group=i>0 && i<=groups.size()?groups.get(i-1):"";
                r.contact=i>groups.size()?ids.get(i-1-groups.size()):"";target.setText(audience(r));
            });
        });
        m.put(f,target,48);sim(f,r.sim,v->r.sim=v);
        m.wrap(f,"Local time · equal times mean all day. Overnight windows start on the selected day.",14,m.SUB);
        EditText start=input(f,"Start",r.start,"HH:mm"),end=input(f,"End",r.end,"HH:mm");
        String[] days={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
        TextView weekdays=m.button("",()->{});
        Runnable label=()->{
            List<String> names=new ArrayList<>();for(int i=0;i<7;i++)if((r.days&(1<<i))!=0)names.add(days[i].substring(0,3));
            weekdays.setText(r.days==127?"Every day":names.isEmpty()?"Choose weekdays":String.join(" · ",names));
        };
        label.run();m.click(weekdays,()->{
            boolean[] checked=new boolean[7];for(int i=0;i<7;i++)checked[i]=(r.days&(1<<i))!=0;
            m.sheet().setTitle("Repeat on").setMultiChoiceItems(days,checked,(d,i,v)->checked[i]=v)
                .setPositiveButton("Done",(d,k)->{r.days=0;for(int i=0;i<7;i++)if(checked[i])r.days|=1<<i;label.run();}).show();
        });m.put(f,weekdays,48);
        EditText from=input(f,"First date · optional",r.first,"YYYY-MM-DD");
        EditText to=input(f,"Last date · repeat first for one day",r.last,"YYYY-MM-DD");
        EditText skip=input(f,"Except dates",android.text.TextUtils.join(", ",r.exceptions),"Comma-separated dates");
        CheckBox busy=new CheckBox(m);busy.setText("Only while calendar is busy");busy.setTextColor(m.INK);busy.setChecked(r.busy);m.put(f,busy,-2);
        AlertDialog d=m.sheet().setTitle("Assign "+g.name).setView(m.scroll(f)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).show();
        d.getButton(-1).setOnClickListener(v->{
            try{
                r.start=time(start);r.end=time(end);r.first=date(from);r.last=date(to);r.busy=busy.isChecked();
                if(r.days==0 || (r.last!=null && r.first!=null && r.last.isBefore(r.first)))throw new IllegalArgumentException();
                r.exceptions.clear();for(String s:skip.getText().toString().split(","))if(!s.trim().isEmpty())r.exceptions.add(LocalDate.parse(s.trim()));
                if(r.busy && !mail.data.calendar)m.toast("Enable calendar access in Voicemail controls for this rule.");
            }catch(RuntimeException bad){m.toast("Check dates, weekdays and 24-hour times");return;}
            d.dismiss();mail.update(c->{
                if(old==null)c.rules.add(r);
                else for(int i=0;i<c.rules.size();i++)if(r.id.equals(c.rules.get(i).id))c.rules.set(i,r);
            },this::show);
        });
    }
    void preview(String contact){if(mail.available())new MatchPreview(mail).show(contact);}
}
