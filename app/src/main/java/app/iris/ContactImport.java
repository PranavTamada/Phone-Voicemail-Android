package app.iris;

import android.app.AlertDialog;
import android.content.SharedPreferences;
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
            .setMessage("Choose names and numbers from this phone, including synced Google contacts. Iris keeps a local copy. Existing Iris cards and your phone contacts stay unchanged.")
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
            ArrayList<String> names=new ArrayList<>(),numbers=new ArrayList<>();
            boolean any=false;
            try(Cursor c=m.getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME,Phone.NUMBER},null,null,Phone.DISPLAY_NAME+" COLLATE NOCASE ASC")){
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
                    names.add(name.isEmpty()?number:name);numbers.add(number);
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
                choose(names,numbers);
            });
        },"IrisContacts").start();
    }
    void choose(ArrayList<String> names,ArrayList<String> numbers){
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
                all.add(id);edit.putString("name"+id,names.get(i));count++;
            }
            edit.putStringSet("people",all).apply();
            dialog.dismiss();m.query="";m.contactLimit=60;m.load();m.render();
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
}
