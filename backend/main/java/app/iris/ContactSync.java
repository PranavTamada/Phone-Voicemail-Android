package app.iris;

import android.content.*;
import android.database.*;
import android.os.*;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.Contacts;
import android.telephony.PhoneNumberUtils;
import java.util.*;

/** Keeps linked card names in step with the phone's contacts while a screen is open. */
abstract class ContactSync {
    /** One number from the phone's contacts that Iris does not have yet. */
    static final class Row {
        final String name,number,contact;
        Row(String name,String number,String contact){
            this.name=name;
            this.number=number;
            this.contact=contact;
        }
    }
    private final Context context;
    final Handler handler=new Handler(Looper.getMainLooper());
    boolean watching,scanning,again,manualPending,visible;
    private final Runnable refresh=()->scan(false);
    private final ContentObserver observer=new ContentObserver(handler){
        public void onChange(boolean self){schedule();}
    };
    ContactSync(Context context){this.context=context;}
    /** The phone's contacts were read. The book is null when they could not be read. */
    abstract void scanned(Set<String> ids,ContactNames book,boolean manual);

    private SharedPreferences prefs(){return context.getSharedPreferences("iris",0);}
    boolean allowed(){return context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0;}
    void schedule(){
        handler.removeCallbacks(refresh);
        if(visible&&watching)handler.postDelayed(refresh,450);
    }
    void start(){
        visible=true;
        if(!allowed())return;
        if(!watching){
            boolean linked=false;
            for(String id:PhoneBook.saved(prefs()))if(prefs().contains(PhoneBook.link(id))){linked=true;break;}
            if(!linked)return;
            try{
                context.getContentResolver().registerContentObserver(Contacts.CONTENT_URI,true,observer);
                watching=true;
            }catch(SecurityException ignored){return;}
        }
        schedule();
    }
    void stop(){
        visible=false;handler.removeCallbacks(refresh);
        if(watching){context.getContentResolver().unregisterContentObserver(observer);watching=false;}
    }
    void scan(boolean manual){
        if(!allowed())return;
        handler.removeCallbacks(refresh);
        if(scanning){again=true;manualPending|=manual;return;}
        Set<String> ids=PhoneBook.saved(prefs());
        if(!manual)ids.removeIf(id->!prefs().contains(PhoneBook.link(id)));
        if(ids.isEmpty())return;
        scanning=true;
        new Thread(()->{
            ContactNames result=null;
            try{result=PhoneBook.query(context,PhoneBook.known(ids),null);}catch(RuntimeException ignored){}
            ContactNames book=result;
            handler.post(()->{
                scanning=false;
                if(!visible)return;
                scanned(ids,allowed()?book:null,manual);
                if(again){boolean next=manualPending;again=manualPending=false;scan(next);}
            });
        },"IrisNameRefresh").start();
    }
    /**
     * Reads numbers that are not saved yet. Call it away from the main thread.
     * Returns null when the phone has no usable numbers at all.
     */
    static List<Row> unsaved(Context context,Set<String> cards){
        Set<String> existing=PhoneBook.known(cards);
        List<Row> rows=new ArrayList<>();
        boolean any=false;
        try(Cursor c=context.getContentResolver().query(Phone.CONTENT_URI,
            new String[]{Phone.DISPLAY_NAME,Phone.NUMBER,Phone.CONTACT_ID},null,null,Phone.DISPLAY_NAME+" COLLATE NOCASE ASC")){
            if(c==null)throw new IllegalStateException();
            while(c.moveToNext()){
                if(c.isNull(1))continue;
                String raw=c.getString(1);
                if(raw.contains(",")||raw.contains(";"))continue;
                String number=PhoneNumberUtils.normalizeNumber(raw);
                if(!number.matches("\\+?[0-9]{2,15}"))continue;
                any=true;
                if(!existing.add(PhoneBook.identity(number)))continue;
                String name=c.isNull(0)?"":c.getString(0).trim();
                rows.add(new Row(name.isEmpty()?number:name,number,c.getString(2)));
            }
        }
        return any?rows:null;
    }
}
