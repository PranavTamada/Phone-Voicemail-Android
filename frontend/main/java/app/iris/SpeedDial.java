package app.iris;

import android.net.Uri;
import java.util.*;

/** Hold a keypad digit from 2 to 9 to call the card assigned to it. 1 stays carrier voicemail. */
final class SpeedDial {
    static String number(Main m,int digit){return m.prefs.getString("speed"+digit,"");}
    static void press(Main m,int digit){
        String id=number(m,digit);
        if(id.isEmpty())choose(m,digit);
        else m.call(Uri.fromParts("tel",id,null));
    }
    static void choose(Main m,int digit){
        List<String> ids=new ArrayList<>(m.ids());
        ids.sort(Comparator.comparing((String id)->!m.prefs.getBoolean("fav"+id,false))
            .thenComparing(m::name,String.CASE_INSENSITIVE_ORDER));
        boolean assigned=!number(m,digit).isEmpty();
        if(ids.isEmpty() && !assigned){m.toast("Add a contact first, then hold "+digit+" again");return;}
        List<String> labels=new ArrayList<>();
        if(assigned)labels.add("Remove speed dial");
        for(String id:ids)labels.add(m.name(id)+"\n"+id);
        m.sheet().setTitle("Speed dial "+digit).setItems(labels.toArray(new String[0]),(d,i)->{
            if(assigned && i==0)m.prefs.edit().remove("speed"+digit).apply();
            else m.prefs.edit().putString("speed"+digit,ids.get(assigned?i-1:i)).apply();
        }).setNegativeButton("Cancel",null).show();
    }
    /** Every digit and what it calls, so an assignment can be changed. */
    static void list(Main m){
        String[] labels=new String[8];
        for(int i=0;i<labels.length;i++){
            String id=number(m,i+2);
            labels[i]=(i+2)+"  ·  "+(id.isEmpty()?"Not set":m.name(id));
        }
        m.sheet().setTitle("Speed dial").setItems(labels,(d,i)->choose(m,i+2)).setNegativeButton("Close",null).show();
    }
}
