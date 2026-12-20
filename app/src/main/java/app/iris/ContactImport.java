package app.iris;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.provider.ContactsContract.Contacts;

import android.os.Handler;
import android.os.Looper;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telephony.PhoneNumberUtils;
import android.widget.ListView;
import java.util.*;

final class ContactImport {
    final Main m;
    boolean busy;
    ContactImport(Main owner){m=owner;}

    void open(){
        if(busy)return;
        m.sheet().setTitle("Import phone contacts")
            .setMessage("Choose names and numbers from this phone, including synced Google contacts. Imported names follow phone updates. Edit a name in Iris to keep a local nickname. Existing cards and phone contacts stay unchanged.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose contacts",(d,i)->{
                if(m.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0)read();
                else m.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},72);
            }).show();
    }
    static String identity(String number){
        String indian=Rules.number(number);
        return indian.isEmpty()?number:indian;
    }
    static Set<String> known(Set<String> ids){
        Set<String> result=new HashSet<>();
        for(String id:ids)result.add(identity(id));
        return result;
    }
    void read(){
        if(busy)return;
        busy=true;android.view.View loader=m.page.findViewWithTag("importer");if(loader!=null)m.fx.loading(loader);
        Set<String> existing=known(m.ids());
        new Thread(()->{
            ArrayList<String> names=new ArrayList<>(),numbers=new ArrayList<>(),keys=new ArrayList<>();
            boolean any=false;
            try(Cursor c=m.getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME,Phone.NUMBER,Phone.CONTACT_ID},null,null,Phone.DISPLAY_NAME+" COLLATE NOCASE ASC")){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()){
                    if(c.isNull(1))continue;
                    String raw=c.getString(1);
                    if(raw.contains(",")||raw.contains(";"))continue;
                    String number=PhoneNumberUtils.normalizeNumber(raw);
                    if(!number.matches("\\+?[0-9]{2,15}"))continue;
                    any=true;
                    if(!existing.add(identity(number)))continue;
                    String name=c.isNull(0)?"":c.getString(0).trim();
                    names.add(name.isEmpty()?number:name);numbers.add(number);keys.add(c.getString(2));
                }
            }catch(Exception e){
                m.runOnUiThread(()->{busy=false;if(!m.isDestroyed())m.toast("Could not read contacts. Check Contacts permission in Settings.");});
                return;
            }
            final boolean found=any;
            m.runOnUiThread(()->{
                busy=false;
                if(m.isDestroyed()||m.isFinishing()||m.tab!=1)return;
                if(numbers.isEmpty()){m.toast(found?"All phone numbers are already in Iris.":"No phone numbers found. Check Google Contacts sync.");return;}
                choose(names,numbers,keys);
            });
        },"IrisContacts").start();
    }
    void choose(ArrayList<String> names,ArrayList<String> numbers,ArrayList<String> keys){
        int size=numbers.size();
        String[] labels=new String[size];
        for(int i=0;i<size;i++)labels[i]=names.get(i)+"\n"+numbers.get(i);
        AlertDialog dialog=m.sheet().setTitle("Choose contacts")
            .setMultiChoiceItems(labels,null,(d,i,on)->{update((AlertDialog)d,size);ListView lv=((AlertDialog)d).getListView();android.view.View item=lv.getChildAt(i-lv.getFirstVisiblePosition());if(item!=null)m.fx.sweep(item,m.ui.hue);})
            .setNeutralButton("Select all",null).setNegativeButton("Cancel",null)
            .setPositiveButton("Import",null).show();
        ListView list=dialog.getListView();
        dialog.getButton(-3).setOnClickListener(v->{
            boolean on=list.getCheckedItemCount()!=size;
            for(int i=0;i<size;i++)list.setItemChecked(i,on);
            update(dialog,size);
        });
        dialog.getButton(-1).setOnClickListener(v->{
            Set<String> all=m.ids(),seen=known(all);
            SharedPreferences.Editor edit=m.prefs.edit();
            int count=0;
            for(int i=0;i<size;i++)if(list.isItemChecked(i)){
                String id=numbers.get(i);
                if(!seen.add(identity(id)))continue;
                all.add(id);edit.putString("name"+id,names.get(i)).putString(link(id),keys.get(i));count++;
            }
            edit.putStringSet("people",all).apply();
            dialog.dismiss();start();m.query="";m.contactLimit=60;m.load();m.render();
            m.fx.result("Imported "+count+(count==1?" number":" numbers"),null);
        });
        update(dialog,size);
    }
    void update(AlertDialog dialog,int size){
        int n=dialog.getListView().getCheckedItemCount();
        dialog.setTitle(n==0?"Choose contacts":n+" selected");
        dialog.getButton(-3).setText(n==size?"Clear all":"Select all");
        dialog.getButton(-1).setEnabled(n>0);
    }

    static String link(String id){return "phoneLink:"+id;}
    static final int UPDATE=73;
    final Handler handler=new Handler(Looper.getMainLooper());
    boolean watching,scanning,again,manualPending,visible;
    final Runnable refresh=()->scan(false);
    final ContentObserver observer=new ContentObserver(handler){
        public void onChange(boolean self){schedule();}
    };
    boolean allowed(){return m.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0;}
    void schedule(){
        handler.removeCallbacks(refresh);
        if(visible&&watching)handler.postDelayed(refresh,450);
    }
    void start(){
        visible=true;
        if(!allowed())return;
        if(!watching){
            boolean linked=false;
            for(String id:m.ids())if(m.prefs.contains(link(id))){linked=true;break;}
            if(!linked)return;
            try{
                m.getContentResolver().registerContentObserver(Contacts.CONTENT_URI,true,observer);
                watching=true;
            }catch(SecurityException ignored){return;}
        }
        schedule();
    }
    void stop(){
        visible=false;handler.removeCallbacks(refresh);
        if(watching){m.getContentResolver().unregisterContentObserver(observer);watching=false;}
    }
    void updateNames(){
        if(allowed())scan(true);
        else m.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},UPDATE);
    }
    static ContactNames query(android.content.Context context,Set<String> wanted,String contactId){
        ContactNames book=new ContactNames();
        try(Cursor c=context.getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.NUMBER,Phone.CONTACT_ID,Phone.DISPLAY_NAME},contactId==null?null:Phone.CONTACT_ID+"=?",
                contactId==null?null:new String[]{contactId},null)){
            if(c==null)throw new IllegalStateException();
            while(c.moveToNext()){
                String raw=c.getString(0);
                if(raw==null||raw.contains(",")||raw.contains(";"))continue;
                String number=identity(PhoneNumberUtils.normalizeNumber(raw));
                if(wanted.contains(number))book.add(number,c.getString(1),c.getString(2));
            }
        }
        return book;
    }
    // A call can arrive after the phone book changed while the main screen was closed.
    static void refreshCaller(Calls service,SharedPreferences prefs,String id,String session){
        if(service.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)!=0)return;
        String linked=prefs.getString(link(id),null);
        if(linked==null)return;
        new Thread(()->{
            try{
                String number=identity(id);
                ContactNames.Entry row=query(service,Collections.singleton(number),linked).match(number,linked);
                if(row==null)return;
                new Handler(Looper.getMainLooper()).post(()->{
                    if(Calls.service!=service||!session.equals(Calls.session)||!id.equals(service.callerId)
                        ||service.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)!=0
                        ||!linked.equals(prefs.getString(link(id),null)))return;
                    prefs.edit().putString("name"+id,row.name).apply();
                    if(Calls.screen!=null)Calls.screen.renameCaller(id,row.name);
                    if(!row.name.equals(service.callerName)){
                        service.callerName=row.name;service.update(false);
                    }
                });
            }catch(RuntimeException ignored){ /* Keep cached caller name if the provider is unavailable. */ }
        },"IrisCallerName").start();
    }
    void scan(boolean manual){
        if(!allowed())return;
        handler.removeCallbacks(refresh);
        if(scanning){again=true;manualPending|=manual;return;}
        Set<String> ids=m.ids();
        if(!manual)ids.removeIf(id->!m.prefs.contains(link(id)));
        if(ids.isEmpty())return;
        scanning=true;
        new Thread(()->{
            ContactNames result=null;
            try{result=query(m,known(ids),null);}catch(RuntimeException ignored){}
            ContactNames book=result;
            handler.post(()->{
                scanning=false;
                if(m.isDestroyed()||m.isFinishing()||!visible)return;
                if(book!=null&&allowed())apply(ids,book,manual);
                else if(manual)m.toast("Could not read phone contacts. Check Contacts permission.");
                if(again){boolean next=manualPending;again=manualPending=false;scan(next);}
            });
        },"IrisNameRefresh").start();
    }
    void apply(Set<String> ids,ContactNames book,boolean manual){
        SharedPreferences.Editor edit=m.prefs.edit();
        List<String> candidates=new ArrayList<>();
        int count=0;
        for(String id:ids){
            String key=m.prefs.getString(link(id),null);
            ContactNames.Entry row=book.match(identity(id),key);
            if(key==null||row==null){
                if(manual&&book.match(identity(id),null)!=null)candidates.add(id);
                continue;
            }
            if(!row.name.equals(m.name(id))){edit.putString("name"+id,row.name);count++;}
        }
        if(count>0){edit.apply();redraw();}
        if(!manual||m.tab!=1)return;
        if(!candidates.isEmpty())review(candidates,book);
        else m.toast(count>0?"Updated "+count+(count==1?" name":" names"):"No name changes found for matching phone contacts.");
    }
    void redraw(){
        if(m.tab==1&&m.detail==null&&m.contactList!=null)m.drawContacts();
        else if(m.tab!=2&&m.tab!=5&&m.player==null)m.render();
    }
    void review(List<String> ids,ContactNames book){
        ids.sort(Comparator.comparing(m::name,String.CASE_INSENSITIVE_ORDER));
        int size=ids.size();
        String[] labels=new String[size],before=new String[size],prior=new String[size];
        boolean[] selected=new boolean[size];
        for(int i=0;i<size;i++){
            String id=ids.get(i),proposed=book.match(identity(id),null).name;
            prior[i]=m.prefs.getString(link(id),null);
            before[i]=m.name(id);selected[i]=prior[i]==null&&proposed.equals(before[i]);
            labels[i]=(selected[i]?proposed:before[i]+" → "+proposed)+"\n"+id;
        }
        AlertDialog dialog=m.sheet().setTitle("Link names for automatic updates")
            .setMultiChoiceItems(labels,selected,(d,i,on)->{
                AlertDialog a=(AlertDialog)d;
                a.getButton(-3).setText(a.getListView().getCheckedItemCount()==size?"Clear all":"Select all");
            }).setNeutralButton("Select all",null)
            .setNegativeButton("Cancel",null).setPositiveButton("Link & update",null).show();
        ListView list=dialog.getListView();
        dialog.getButton(-3).setText(list.getCheckedItemCount()==size?"Clear all":"Select all");
        dialog.getButton(-3).setOnClickListener(v->{
            boolean all=list.getCheckedItemCount()!=size;
            for(int i=0;i<size;i++)list.setItemChecked(i,all);
            dialog.getButton(-3).setText(all?"Clear all":"Select all");
        });
        dialog.getButton(-1).setOnClickListener(v->{
            if(!allowed()){dialog.dismiss();return;}
            int count=0;
            SharedPreferences.Editor edit=m.prefs.edit();
            for(int i=0;i<size;i++)if(list.isItemChecked(i)){
                String id=ids.get(i);
                if(!before[i].equals(m.name(id))||!Objects.equals(prior[i],m.prefs.getString(link(id),null)))continue;
                ContactNames.Entry row=book.match(identity(id),null);
                edit.putString(link(id),row.key).putString("name"+id,row.name);count++;
            }
            edit.apply();dialog.dismiss();start();redraw();
            m.toast("Linked "+count+(count==1?" name":" names"));
        });
    }
}
