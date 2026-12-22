package app.iris;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.PhoneLookup;
import android.telephony.PhoneNumberUtils;
import java.util.*;

/** Number matching and read-only lookups in the phone's own contacts. */
final class PhoneBook {
    static String identity(String number){
        String indian=Rules.number(number);
        return indian.isEmpty()?number:indian;
    }
    /** Numbers of the saved Iris cards. */
    static Set<String> saved(SharedPreferences prefs){
        return new HashSet<>(prefs.getStringSet("people",Collections.emptySet()));
    }
    /** The saved card for a number, or the number itself when none or several match. */
    static String lookup(SharedPreferences prefs,String number){
        String candidate=null;
        for(String id:saved(prefs))if(id.equals(number)||PhoneNumberUtils.compare(id,number)){
            if(candidate!=null)return number;
            candidate=id;
        }
        return candidate==null?number:candidate;
    }
    static Set<String> known(Set<String> ids){
        Set<String> result=new HashSet<>();
        for(String id:ids)result.add(identity(id));
        return result;
    }
    static String key(String s){
        String n=PhoneNumberUtils.normalizeNumber(s==null?"":s);
        return n.length()<3||!s.matches("[+0-9 ()-]+")?"":identity(n);
    }
    static String lookupName(Context c,String number){
        Uri u=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
        try(Cursor rows=c.getContentResolver().query(u,new String[]{PhoneLookup.DISPLAY_NAME},null,null,null)){
            if(rows!=null&&rows.moveToFirst())return rows.getString(0);
        }catch(RuntimeException ignored){}
        return null;
    }
    /** The picture the phone's contacts hold for a number, or null. */
    static Uri photo(Context c,String number){
        if(key(number).isEmpty() || c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)!=0)return null;
        Uri u=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
        try(Cursor rows=c.getContentResolver().query(u,new String[]{PhoneLookup.PHOTO_URI},null,null,null)){
            if(rows!=null&&rows.moveToFirst()&&rows.getString(0)!=null)return Uri.parse(rows.getString(0));
        }catch(RuntimeException ignored){}
        return null;
    }
    static String link(String id){return "phoneLink:"+id;}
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
}
