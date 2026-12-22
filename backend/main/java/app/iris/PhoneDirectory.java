package app.iris;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Event;
import android.provider.ContactsContract.CommonDataKinds.Note;
import android.provider.ContactsContract.CommonDataKinds.Organization;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import java.util.*;

/** Reads the contacts already on the phone, from every synced account. Nothing is copied or stored. */
final class PhoneDirectory {
    static final class Person {
        String name="",photo="",work="",birthday="",note="";
        /** Keyed by identity so one number written two ways is listed once. */
        final Map<String,String> numbers=new LinkedHashMap<>();
        final Set<String> emails=new LinkedHashSet<>();
        final Set<String> accounts=new LinkedHashSet<>();
    }
    /** What an account is called on screen. Contacts kept only on the phone have no name or type. */
    static String account(String name,String type){
        if(name==null || name.isEmpty())return "This phone";
        if("com.google".equals(type))return "Google · "+name;
        return name;
    }
    private static Map<String,String> owners(Context context){
        Map<String,String> owners=new HashMap<>();
        try(Cursor c=context.getContentResolver().query(RawContacts.CONTENT_URI,
                new String[]{RawContacts._ID,RawContacts.ACCOUNT_NAME,RawContacts.ACCOUNT_TYPE},RawContacts.DELETED+"=0",null,null)){
            if(c==null)throw new IllegalStateException();
            while(c.moveToNext())owners.put(c.getString(0),account(c.getString(1),c.getString(2)));
        }
        return owners;
    }
    static Set<String> accounts(Context context){
        return new TreeSet<>(owners(context).values());
    }
    /** Sorted by name. Details from hidden accounts are left out. Call away from the main thread. */
    static List<Person> read(Context context,Set<String> hidden){
        Map<String,String> owners=owners(context);
        Map<String,Person> people=new LinkedHashMap<>();
        String[] columns={Data.CONTACT_ID,Data.RAW_CONTACT_ID,Data.MIMETYPE,Data.DISPLAY_NAME,
            Data.PHOTO_THUMBNAIL_URI,Data.DATA1,Data.DATA2,Data.DATA4};
        try(Cursor c=context.getContentResolver().query(Data.CONTENT_URI,columns,null,null,null)){
            if(c==null)throw new IllegalStateException();
            while(c.moveToNext()){
                String owner=owners.get(c.getString(1));
                if(owner==null || hidden.contains(owner))continue;
                Person person=people.get(c.getString(0));
                if(person==null){
                    person=new Person();
                    people.put(c.getString(0),person);
                }
                person.accounts.add(owner);
                add(person,c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7));
            }
        }
        List<Person> sorted=new ArrayList<>(people.values());
        sorted.removeIf(person->person.name.isEmpty() && person.numbers.isEmpty() && person.emails.isEmpty());
        sorted.sort(Comparator.comparing((Person person)->person.name,String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }
    private static void add(Person person,String kind,String name,String photo,String value,String type,String extra){
        if(name!=null)person.name=name;
        if(photo!=null)person.photo=photo;
        if(value==null || value.trim().isEmpty())return;
        if(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(kind))person.numbers.put(PhoneBook.identity(value.replaceAll("[ ()-]","")),value);
        else if(Email.CONTENT_ITEM_TYPE.equals(kind))person.emails.add(value);
        else if(Organization.CONTENT_ITEM_TYPE.equals(kind))person.work=extra==null || extra.isEmpty()?value:extra+", "+value;
        else if(Note.CONTENT_ITEM_TYPE.equals(kind))person.note=value;
        else if(Event.CONTENT_ITEM_TYPE.equals(kind) && String.valueOf(Event.TYPE_BIRTHDAY).equals(type))person.birthday=value;
    }
    /** Matches a name, or digits of a number however it was typed. */
    static boolean matches(Person person,String query){
        String wanted=query.trim().toLowerCase(Locale.ROOT);
        if(wanted.isEmpty() || person.name.toLowerCase(Locale.ROOT).contains(wanted))return true;
        String digits=wanted.replaceAll("[ ()+-]","");
        if(!digits.matches("[0-9]+"))return false;
        for(String number:person.numbers.values())if(number.replaceAll("[^0-9]","").contains(digits))return true;
        return false;
    }
}
