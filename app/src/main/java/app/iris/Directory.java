package app.iris;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.*;
import android.provider.ContactsContract.CommonDataKinds;
import android.provider.ContactsContract.CommonDataKinds.*;
import android.telecom.*;
import android.telephony.PhoneNumberUtils;
import android.widget.*;
import java.util.*;

final class Directory {
    final Main m;
    Directory(Main m){this.m=m;}
    static String key(String s){
        String n=PhoneNumberUtils.normalizeNumber(s==null?"":s);
        return n.length()<3||!s.matches("[+0-9 ()-]+")?"":ContactImport.identity(n);
    }
    static String lookupName(Context c,String number){
        Uri u=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
        try(Cursor rows=c.getContentResolver().query(u,new String[]{PhoneLookup.DISPLAY_NAME},null,null,null)){
            if(rows!=null&&rows.moveToFirst())return rows.getString(0);
        }catch(RuntimeException ignored){}
        return null;
    }
    void show(String title,String[] options,java.util.function.IntConsumer action){
        m.sheet().setTitle(title).setItems(options,(d,i)->action.accept(i)).setNegativeButton("Cancel",null).show();
    }
    void launch(Intent i){
        try{m.startActivityForResult(i,89);}catch(RuntimeException e){m.toast("No contacts editor available on this phone.");}
    }
    void create(String id){
        Intent i=new Intent(Intent.ACTION_INSERT,RawContacts.CONTENT_URI);
        if(id!=null)i.putExtra(Intents.Insert.NAME,m.name(id)).putExtra(Intents.Insert.PHONE,id);
        launch(i);
    }
    void add(){
        show("New contact",new String[]{"Save to phone or Google account","Iris-only card","Merge duplicate contacts"},i->{
            if(i==0)create(null);else if(i==1)m.edit(null);else duplicates();
        });
    }
    boolean permission(String p,int code){
        if(m.checkSelfPermission(p)==0)return true;
        m.requestPermissions(new String[]{p},code);return false;
    }
    void profile(String id){
        String linked=m.prefs.getString(ContactImport.link(id),null);
        if(linked==null){show("Phone contact",new String[]{"Link an existing contact","Save to phone or Google"},i->{
            if(i==0){m.detail=null;m.tab=1;m.render();m.importer.updateNames();}else create(id);
        });return;}
        if(!permission(android.Manifest.permission.READ_CONTACTS,82))return;
        new Thread(()->{
            List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();StringBuilder fields=new StringBuilder();
            boolean found=false;
            try(Cursor c=m.getContentResolver().query(Data.CONTENT_URI,new String[]{Data.MIMETYPE,Data.DATA1},
                Data.CONTACT_ID+"=?",new String[]{linked},null)){
                while(c!=null&&c.moveToNext()){
                    String type=c.getString(0),v=c.getString(1);if(v==null||v.trim().isEmpty())continue;
                    if(type.equals(CommonDataKinds.Phone.CONTENT_ITEM_TYPE)){
                        if(key(v).equals(key(id)))found=true;
                        labels.add("Call   "+v);actions.add(()->m.call(Uri.fromParts("tel",v,null)));
                        fields.append("TEL:").append(ShareCard.escape(v)).append("\r\n");
                    }else if(type.equals(Email.CONTENT_ITEM_TYPE)){
                        labels.add(v);actions.add(()->launch(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("mailto",v,null))));
                        fields.append("EMAIL:").append(ShareCard.escape(v)).append("\r\n");
                    }else if(type.equals(StructuredPostal.CONTENT_ITEM_TYPE)||type.equals(Note.CONTENT_ITEM_TYPE)||type.equals(Organization.CONTENT_ITEM_TYPE)||type.equals(Event.CONTENT_ITEM_TYPE)){
                        labels.add(v);actions.add(()->m.sheet().setMessage(v).setPositiveButton("Done",null).show());
                    }
                }
            }catch(Exception ignored){found=false;}
            boolean valid=found;
            m.runOnUiThread(()->{
                if(m.isDestroyed()||m.isFinishing())return;
                if(!valid){m.toast("Contact changed. Use Update names to relink it.");return;}
                Uri uri=Uri.withAppendedPath(Contacts.CONTENT_URI,linked);
                labels.add("Edit numbers, email and details");actions.add(()->launch(new Intent(Intent.ACTION_EDIT,uri).putExtra("finishActivityOnSaveCompleted",true)));
                labels.add("Open in system contacts");actions.add(()->launch(new Intent(Intent.ACTION_VIEW,uri)));
                labels.add("Share all numbers and emails");actions.add(()->ShareCard.show(m,id,fields.toString()));
                show(m.name(id),labels.toArray(new String[0]),i->actions.get(i).run());
            });
        },"IrisProfile").start();
    }
    void duplicates(){
        if(!permission(android.Manifest.permission.READ_CONTACTS,82))return;
        new Thread(()->{
            Map<String,Map<Long,String>> groups=new TreeMap<>();
            try(Cursor c=m.getContentResolver().query(CommonDataKinds.Phone.CONTENT_URI,new String[]{Data.CONTACT_ID,Data.RAW_CONTACT_ID,Contacts.DISPLAY_NAME,CommonDataKinds.Phone.NUMBER},null,null,null)){
                while(c!=null&&c.moveToNext()){
                    String n=key(c.getString(3));if(n.length()<7)continue;
                    groups.computeIfAbsent(n,k->new LinkedHashMap<>()).put(c.getLong(0),c.getLong(1)+"|"+c.getString(2));
                }
            }catch(Exception e){m.runOnUiThread(()->m.toast("Cannot read contacts"));return;}
            m.runOnUiThread(()->{
                if(m.isDestroyed()||m.isFinishing())return;
                List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
                for(String n:groups.keySet()){
                    List<String> matches=new ArrayList<>(groups.get(n).values());
                    for(int i=1;i<matches.size();i++){
                        String a=matches.get(0),b=matches.get(i);
                        String title=a.substring(a.indexOf('|')+1)+" + "+b.substring(b.indexOf('|')+1)+"\n"+n;
                        labels.add(title);actions.add(()->m.sheet().setTitle("Link phone contacts?").setMessage(title+"\n\nThis joins both profiles on this phone. The original records stay intact.")
                            .setNegativeButton("Cancel",null).setPositiveButton("Link",(d,k)->join(a,b,n)).show());
                    }
                }
                if(labels.isEmpty())m.toast("No separate phone contacts share a number.");
                else show("Review shared numbers",labels.toArray(new String[0]),k->actions.get(k).run());
            });
        },"IrisDuplicates").start();
    }
    void join(String a,String b,String n){
        if(!permission(android.Manifest.permission.WRITE_CONTACTS,82))return;
        new Thread(()->{
            boolean ok=false;
            try{
                ContentValues v=new ContentValues();v.put(AggregationExceptions.TYPE,AggregationExceptions.TYPE_KEEP_TOGETHER);
                v.put(AggregationExceptions.RAW_CONTACT_ID1,Long.parseLong(a.substring(0,a.indexOf('|'))));
                v.put(AggregationExceptions.RAW_CONTACT_ID2,Long.parseLong(b.substring(0,b.indexOf('|'))));
                ok=m.getContentResolver().update(AggregationExceptions.CONTENT_URI,v,null,null)>0;
            }catch(RuntimeException ignored){}
            String msg=ok?"Contact profiles linked":"Could not link these contacts";
            m.runOnUiThread(()->m.toast(msg));
        },"IrisLink").start();
    }
    void sim(Uri uri){
        boolean settings=uri==null;
        if(m.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)!=0){
            if(settings)permission(android.Manifest.permission.READ_PHONE_STATE,82);
            else place(uri,null);
            return;
        }
        TelecomManager manager=m.getSystemService(TelecomManager.class);
        List<PhoneAccountHandle> accounts=new ArrayList<>();List<String> names=new ArrayList<>();
        try{
            for(PhoneAccountHandle handle:manager.getCallCapablePhoneAccounts()){
                PhoneAccount a=manager.getPhoneAccount(handle);
                if(a!=null&&a.supportsUriScheme("tel")){accounts.add(handle);names.add(a.getLabel().toString());}
            }
        }catch(SecurityException ignored){}
        if(settings){m.toast(accounts.isEmpty()?"No calling accounts available":android.text.TextUtils.join(" · ",names));return;}
        if(accounts.size()<2||!m.prefs.getBoolean("chooseSim",true)){place(uri,null);return;}
        show("Call using",names.toArray(new String[0]),i->place(uri,accounts.get(i)));
    }
    void place(Uri uri,PhoneAccountHandle account){
        Bundle b=new Bundle();if(account!=null)b.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,account);
        try{m.getSystemService(TelecomManager.class).placeCall(uri,b);}catch(RuntimeException e){m.toast("Calling unavailable");}
    }
    void block(String id){
        if(!m.isDialer()){m.setup();return;}
        m.sheet().setTitle("Block "+m.name(id)+"?").setMessage("Block calls and messages from this number on this phone. Manage blocked numbers in Settings.")
            .setNegativeButton("Cancel",null).setPositiveButton("Block",(d,i)->{
                try{
                    ContentValues v=new ContentValues();
                    v.put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,id);
                    Uri result=m.getContentResolver().insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,v);
                    m.toast(result==null?"Unable to block":"Number blocked");
                }catch(RuntimeException e){m.toast("Blocking unavailable for this phone app");}
            }).show();
    }
    void reputation(String id){
        String n=key(id);
        if(n.isEmpty())return;
        boolean spam=m.prefs.getBoolean("spam:"+n,false),trust=m.prefs.getBoolean("trusted:"+n,false);
        int misses=m.prefs.getInt("short:"+n,0);
        m.item("Caller reputation",spam?"Marked as spam":trust?"Trusted":misses>=3?"Possible spam · short missed calls":"No local reports",()->show(m.name(id),
            new String[]{spam?"Remove spam mark":"Mark as spam",trust?"Remove trust":"Trust repeat calls","Block number"},i->{
                if(i==2){block(id);return;}
                m.prefs.edit().putBoolean("spam:"+n,i==0&&!spam).putBoolean("trusted:"+n,i==1&&!trust).remove("short:"+n).apply();m.render();
            }));
        m.item("Remind me to call",null,()->show("Call back",new String[]{"In 15 minutes","In one hour","Tomorrow","Cancel reminder"},i->CallbackReminder.plan(m,id,i)));
    }
}
