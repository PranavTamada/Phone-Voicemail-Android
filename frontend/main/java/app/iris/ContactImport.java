package app.iris;

import android.app.AlertDialog;
import android.content.SharedPreferences;

import android.widget.ListView;
import java.util.*;

/** The import and name-link sheets. ContactSync reads the phone. */
final class ContactImport extends ContactSync {
    final Main m;
    boolean busy;
    /** The open list and its numbers, kept so that rotation can bring the same choice back. */
    private AlertDialog sheet;
    private List<String> offered;
    private Set<String> picked;
    ContactImport(Main owner){super(owner);m=owner;}

    void save(android.os.Bundle state){
        if(!busy&&(sheet==null||!sheet.isShowing()))return;
        ArrayList<String> marked=new ArrayList<>();
        if(sheet!=null&&sheet.isShowing()){
            for(int i=0;i<offered.size();i++)if(sheet.getListView().isItemChecked(i))marked.add(offered.get(i));
        }else if(picked!=null)marked.addAll(picked);
        state.putStringArrayList("importing",marked);
    }
    void restore(android.os.Bundle state){
        ArrayList<String> marked=state==null?null:state.getStringArrayList("importing");
        // With App lock on, nothing private may appear before the owner unlocks.
        if(marked==null||!allowed()||m.mail.lock.enabled())return;
        picked=new HashSet<>(marked);read();
    }
    void close(){if(sheet!=null)sheet.dismiss();sheet=null;}

    void open(){
        if(busy)return;
        picked=null;
        m.sheet().setTitle("Import phone contacts")
            .setMessage("Choose names and numbers from this phone, including synced Google contacts. Imported names follow phone updates. Edit a name in Iris to keep a local nickname. Existing cards and phone contacts stay unchanged.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose contacts",(d,i)->{
                if(m.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0)read();
                else m.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},72);
            }).show();
    }
    void read(){
        if(busy)return;
        busy=true;android.view.View loader=m.page.findViewWithTag("importer");if(loader!=null)m.fx.loading(loader);
        Set<String> cards=m.ids();
        new Thread(()->{
            List<ContactSync.Row> found;
            try{found=ContactSync.unsaved(m,cards);}
            catch(Exception e){
                m.runOnUiThread(()->{busy=false;if(!m.isDestroyed())m.toast("Could not read contacts. Check Contacts permission in Settings.");});
                return;
            }
            List<ContactSync.Row> rows=found;
            m.runOnUiThread(()->{
                busy=false;
                if(m.isDestroyed()||m.isFinishing()||m.tab!=1)return;
                if(m.mail.lock.enabled()&&!m.mail.lock.open)return;
                if(rows==null){m.toast("No phone numbers found. Check Google Contacts sync.");return;}
                if(rows.isEmpty()){m.toast("All phone numbers are already in Iris.");return;}
                ArrayList<String> names=new ArrayList<>(),numbers=new ArrayList<>(),keys=new ArrayList<>();
                for(ContactSync.Row row:rows){
                    names.add(row.name);
                    numbers.add(row.number);
                    keys.add(row.contact);
                }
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
        sheet=dialog;offered=numbers;
        if(picked!=null)for(int i=0;i<size;i++)if(picked.contains(numbers.get(i)))list.setItemChecked(i,true);
        dialog.getButton(-3).setOnClickListener(v->{
            boolean on=list.getCheckedItemCount()!=size;
            for(int i=0;i<size;i++)list.setItemChecked(i,on);
            update(dialog,size);
        });
        dialog.getButton(-1).setOnClickListener(v->{
            Set<String> all=m.ids(),seen=PhoneBook.known(all);
            SharedPreferences.Editor edit=m.prefs.edit();
            int count=0;
            for(int i=0;i<size;i++)if(list.isItemChecked(i)){
                String id=numbers.get(i);
                if(!seen.add(PhoneBook.identity(id)))continue;
                all.add(id);edit.putString("name"+id,names.get(i)).putString(PhoneBook.link(id),keys.get(i));count++;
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

    static final int UPDATE=73;
    void updateNames(){
        if(allowed())scan(true);
        else m.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},UPDATE);
    }
    @Override void scanned(Set<String> ids,ContactNames book,boolean manual){
        if(m.isDestroyed()||m.isFinishing())return;
        if(book!=null)apply(ids,book,manual);
        else if(manual)m.toast("Could not read phone contacts. Check Contacts permission.");
    }
    void apply(Set<String> ids,ContactNames book,boolean manual){
        SharedPreferences.Editor edit=m.prefs.edit();
        List<String> candidates=new ArrayList<>();
        int count=0;
        for(String id:ids){
            String key=m.prefs.getString(PhoneBook.link(id),null);
            ContactNames.Entry row=book.match(PhoneBook.identity(id),key);
            if(key==null||row==null){
                if(manual&&book.match(PhoneBook.identity(id),null)!=null)candidates.add(id);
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
        else if(m.tab!=2&&m.tab!=5&&m.mail.playback.player==null)m.render();
    }
    void review(List<String> ids,ContactNames book){
        ids.sort(Comparator.comparing(m::name,String.CASE_INSENSITIVE_ORDER));
        int size=ids.size();
        String[] labels=new String[size],before=new String[size],prior=new String[size];
        boolean[] selected=new boolean[size];
        for(int i=0;i<size;i++){
            String id=ids.get(i),proposed=book.match(PhoneBook.identity(id),null).name;
            prior[i]=m.prefs.getString(PhoneBook.link(id),null);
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
                if(!before[i].equals(m.name(id))||!Objects.equals(prior[i],m.prefs.getString(PhoneBook.link(id),null)))continue;
                ContactNames.Entry row=book.match(PhoneBook.identity(id),null);
                edit.putString(PhoneBook.link(id),row.key).putString("name"+id,row.name);count++;
            }
            edit.apply();dialog.dismiss();start();redraw();
            m.toast("Linked "+count+(count==1?" name":" names"));
        });
    }
}
