package app.iris;

import android.app.*;
import android.content.*;
import java.util.*;
import org.json.*;

/** Optional reminders for missed and declined calls. A draft is prepared, never sent. */
final class MissedCalls {
    static final String ACTION="app.iris.REPLIES";
    static final String DATA="return_calls";
    static final int NOTICE=94;
    static JSONArray history(SharedPreferences p){
        try{return new JSONArray(p.getString(DATA,"[]"));}catch(Exception e){return new JSONArray();}
    }
    static void missed(Context ctx,String number,boolean declined,String savedName){
        SharedPreferences p=ctx.getSharedPreferences("iris",0);
        if(!p.getBoolean("replyEnabled",false))return;
        String n=Rules.number(number);
        if(n.isEmpty())return;
        JSONArray old=history(p),a=new JSONArray();
        JSONObject row=Rules.put(new JSONObject(),"n",n);
        Rules.put(row,"at",System.currentTimeMillis());Rules.put(row,"declined",declined);
        a.put(row);
        for(int i=0;i<old.length()&&a.length()<12;i++){
            JSONObject prev=old.optJSONObject(i);
            if(prev!=null&&!prev.optString("n").equals(n))a.put(prev);
        }
        p.edit().putString(DATA,a.toString()).putInt("replyRev",p.getInt("replyRev",0)+1).apply();
        // Missed calls already have their notification, with a Draft button. Do not post a second one.
        if(!declined)return;
        NotificationManager nm=ctx.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("replies","Voice note requests",NotificationManager.IMPORTANCE_DEFAULT));
        Intent intent=Screens.main(ctx).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi=PendingIntent.getActivity(ctx,NOTICE,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification b=new Notification.Builder(ctx,"replies").setSmallIcon(R.drawable.signal)
            .setContentTitle(savedName!=null?savedName:p.getString("name"+number,declined?"Call declined":"Missed call")).setContentText("Review a reply and ask for a voice note")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(pi).build();
        try{nm.notify(NOTICE,b);}catch(SecurityException ignored){}
    }
    static String draft(Rules r,String n){
        r.resolve();
        if(!r.people.has(n))return "Sorry I missed your call. Please reply here with a voice note.";
        String greeting=r.greeting(n).replaceAll("(?i)after (the )?(tone|beep)","here")
            .replaceAll("(?i)leave (a |your )?(brief )?message","send a voice note");
        if(!greeting.toLowerCase(Locale.ROOT).contains("voice note"))greeting+=" Please reply here with a voice note.";
        return greeting;
    }
}
