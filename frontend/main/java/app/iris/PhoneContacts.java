package app.iris;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.*;
import android.widget.*;
import java.util.*;

/** The phone's own contacts, shown in place. No import, and the accounts stay in charge of them. */
final class PhoneContacts {
    static final int PERMISSION=83;
    private static final int PAGE=60;
    static Set<String> hidden(Main m){
        return new HashSet<>(m.prefs.getStringSet("hiddenAccounts",Collections.emptySet()));
    }
    static void open(Main m){
        if(!m.directory.permission(android.Manifest.permission.READ_CONTACTS,PERMISSION))return;
        Set<String> hidden=hidden(m);
        new Thread(()->{
            try{
                List<PhoneDirectory.Person> people=PhoneDirectory.read(m,hidden);
                m.runOnUiThread(()->{if(!m.isFinishing() && !m.isDestroyed())show(m,people);});
            }catch(RuntimeException unavailable){
                m.runOnUiThread(()->m.toast("Could not read the phone's contacts"));
            }
        },"IrisPhoneContacts").start();
    }
    static AlertDialog show(Main m,List<PhoneDirectory.Person> people){
        LinearLayout body=m.form(),rows=m.box(false);
        EditText search=new EditText(m);
        search.setHint("Search "+people.size()+" contacts");
        search.setSingleLine();
        search.setTextColor(m.INK);
        search.setHintTextColor(m.SUB);
        m.put(body,search,52);
        m.put(body,m.button("Choose accounts",()->accounts(m)),48);
        m.put(body,rows,-2);
        AlertDialog dialog=m.sheet().setTitle("Phone contacts").setView(m.scroll(body)).setNegativeButton("Close",null).show();
        int[] limit={PAGE};
        Runnable[] draw={null};
        draw[0]=()->{
            rows.removeAllViews();
            int found=0;
            for(PhoneDirectory.Person person:people){
                if(!PhoneDirectory.matches(person,search.getText().toString()))continue;
                if(found++>=limit[0])continue;
                m.put(rows,row(m,person),64);
            }
            if(found==0)m.wrap(rows,"No matching contacts",15,m.SUB);
            if(found>limit[0])m.put(rows,m.button("Show more",()->{limit[0]+=PAGE;draw[0].run();}),48);
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){limit[0]=PAGE;draw[0].run();}
        });
        draw[0].run();
        return dialog;
    }
    private static LinearLayout row(Main m,PhoneDirectory.Person person){
        LinearLayout row=m.box(true);
        ImageView photo=new ImageView(m);
        photo.setImageDrawable(m.getDrawable(R.drawable.signal));
        // ImageView.setImageURI would decode here and pass a provider's exception on to the app.
        if(!person.photo.isEmpty())m.portraits.open(person.photo,m.dp(40),photo::setImageBitmap);
        photo.setImportantForAccessibility(2);
        m.add(row,photo,40,40,0);
        m.gap(row,12);
        String number=person.numbers.isEmpty()?"":person.numbers.values().iterator().next();
        LinearLayout info=m.box(false);
        m.put(info,m.text(person.name.isEmpty()?number:person.name,16,m.INK,true),26);
        m.put(info,m.text(number,12,m.SUB,false),22);
        m.add(row,info,0,-2,1);
        m.click(row,()->details(m,person));
        return row;
    }
    static void details(Main m,PhoneDirectory.Person person){
        LinearLayout body=m.form();
        for(Map.Entry<String,String> number:person.numbers.entrySet()){
            String dial=number.getValue().replaceAll("[ ()-]","");
            String card=m.lookup(dial);
            String nickname=m.ids().contains(card)?"  ·  in Iris as "+m.name(card):"";
            m.wrap(body,number.getValue()+nickname,15,m.INK);
            LinearLayout actions=m.box(true);
            m.add(actions,m.button("Call",()->m.call(Uri.fromParts("tel",dial,null))),0,48,1);
            m.gap(actions,8);
            m.add(actions,m.button("Text",()->m.message(dial)),0,48,1);
            m.put(body,actions,48);
        }
        for(String email:person.emails)m.put(body,m.button(email,()->{
            try{m.startActivity(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("mailto",email,null)));}
            catch(Exception none){m.toast("No email app available");}
        }),48);
        if(!person.work.isEmpty())m.wrap(body,"Work · "+person.work,15,m.INK);
        if(!person.birthday.isEmpty())m.wrap(body,"Birthday · "+person.birthday,15,m.INK);
        if(!person.note.isEmpty())m.wrap(body,"Note · "+person.note,15,m.INK);
        m.wrap(body,"From "+String.join(", ",person.accounts),13,m.SUB);
        m.sheet().setTitle(person.name.isEmpty()?"Contact":person.name).setView(m.scroll(body)).setNegativeButton("Close",null).show();
    }
    private static void accounts(Main m){
        List<String> all;
        try{all=new ArrayList<>(PhoneDirectory.accounts(m));}
        catch(RuntimeException unavailable){m.toast("Could not read the phone's accounts");return;}
        Set<String> hidden=hidden(m);
        boolean[] shown=new boolean[all.size()];
        for(int i=0;i<shown.length;i++)shown[i]=!hidden.contains(all.get(i));
        m.sheet().setTitle("Accounts to show").setMultiChoiceItems(all.toArray(new String[0]),shown,(d,i,on)->shown[i]=on)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->{
                Set<String> hide=new HashSet<>();
                for(int k=0;k<shown.length;k++)if(!shown[k])hide.add(all.get(k));
                m.prefs.edit().putStringSet("hiddenAccounts",hide).apply();
                open(m);
            }).show();
    }
}
