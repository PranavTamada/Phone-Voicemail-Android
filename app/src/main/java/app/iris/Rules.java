package app.iris;

import android.content.*;
import org.json.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.io.*;
import java.security.*;

final class Rules {
    static final String SAFE="The recipient is unavailable. Please leave a message.";
    static final String[] GROUPS={"Family","Friends","Recruiters","Other"};
    static final String[] NAMES={"Sleeping","Working out","Studying","In a meeting","Driving","Gaming","Unavailable","Personal time","Available"};
    static final String[] TEXT={
        "Hey, {name} is sleeping right now. Leave a message after the tone, and he'll get back to you when he wakes up.",
        "{name} is at the gym. He'll get back to you after his workout.",
        "{name} is studying right now. Please leave a message.",
        "{name} is currently in a meeting. Leave a brief message after the tone.",
        "{name} is driving and cannot safely answer your call. Please leave a message.",
        "{name} is currently gaming. Leave a message.",
        "{name} can't take your call right now. He'll get back to you shortly.",
        "{name} is taking some personal time. Please leave a message.",
        "You've reached {name}. Sorry I missed you. Please leave a message."};
    static JSONObject put(JSONObject o,String k,Object v){
        try{return o.put(k,v);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    JSONObject cfg,statuses,people,schedule;
    SharedPreferences prefs;
    static final ZoneId Z=ZoneId.of("Asia/Kolkata");
    static String hm(int h,int m){return String.format(Locale.US,"%02d:%02d",h,m);}
    final Context context;
    Rules(Context c){
        context=c;
        prefs=c.getSharedPreferences("iris",0);
        try{cfg=new JSONObject(prefs.getString("config","{}"));}catch(Exception e){cfg=new JSONObject();}
        if(!cfg.has("statuses")){
            statuses=new JSONObject();schedule=new JSONObject();
            for(int i=0;i<NAMES.length;i++)put(statuses,NAMES[i],put(new JSONObject(),"text",TEXT[i]));
            JSONObject sleep=statuses.optJSONObject("Sleeping");
            put(sleep,"Family","I'm sleeping. Call again if it's urgent.");
            put(sleep,"Friends","{name} is asleep. Drop a message.");
            put(sleep,"Recruiters","{name} is currently unavailable. Please leave your name and the purpose of your call.");
            put(schedule,"06:00","Working out");put(schedule,"08:00","Available");put(schedule,"10:00","Studying");
            put(schedule,"18:00","Personal time");put(schedule,"23:00","Sleeping");
            put(statuses,"Working",put(new JSONObject(),"text","{name} is working. Please leave a message."));put(statuses,"Do not disturb",put(new JSONObject(),"text",SAFE));put(cfg,"owner","Pranav");put(cfg,"zone","Asia/Kolkata");put(cfg,"manual","");put(cfg,"until",0);
            put(cfg,"enabled",false);put(cfg,"voice","en");put(cfg,"statuses",statuses);put(cfg,"people",new JSONObject());put(cfg,"schedule",schedule);
            save();
        }
        statuses=cfg.optJSONObject("statuses");schedule=cfg.optJSONObject("schedule");people=cfg.optJSONObject("people");
    }
    void save(){prefs.edit().putString("config",cfg.toString()).putBoolean("dirty",true).apply();}
    static ArrayList<String> keys(JSONObject o){
        ArrayList<String> a=new ArrayList<>();Iterator<String> it=o.keys();while(it.hasNext())a.add(it.next());Collections.sort(a);return a;
    }
    static String number(String s){
        String n=s.replaceAll("[ ()-]","");
        if(n.matches("(0|91)?[6-9][0-9]{9}"))n="+91"+n.substring(n.length()-10);
        return n.matches("\\+[1-9][0-9]{7,14}")?n:"";
    }
    static String hash(String s){
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
            StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(Locale.US,"%02x",v&255));return b.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    boolean manual(){return !cfg.optString("manual").isEmpty()&&(cfg.optLong("until")==0||cfg.optLong("until")>System.currentTimeMillis());}
    String active="Available",end="later";
    void resolve(){
        active="Available";end="later";
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("h:mm a",Locale.US);
        if(manual()){
            active=cfg.optString("manual");
            if(cfg.optLong("until")>0)end=Instant.ofEpochMilli(cfg.optLong("until")).atZone(Z).format(fmt);
        }else if(prefs.getBoolean("autoCar",false)&&statuses.has("Driving")&&context.getSystemService(android.app.UiModeManager.class).getCurrentModeType()==android.content.res.Configuration.UI_MODE_TYPE_CAR){
            active="Driving";
        }else if(prefs.getBoolean("autoDnd",false)&&statuses.has("Do not disturb")&&context.getSystemService(android.app.NotificationManager.class).getCurrentInterruptionFilter()>1){
            active="Do not disturb";
        }else if(cfg.optBoolean("enabled")&&schedule.length()>0){
            TreeSet<String> times=new TreeSet<>(keys(schedule));LocalTime t=LocalTime.now(Z);String now=hm(t.getHour(),t.getMinute());
            String last=times.floor(now),next=times.higher(now);
            active=schedule.optString(last==null?times.last():last);
            end=LocalTime.parse(next==null?times.first():next).format(fmt);
        }
    }
    String greeting(String key){
        JSONObject r=statuses.optJSONObject(active);
        String t=key.equals("Unknown")?SAFE:r.optString(key,r.optString(people.optString(key),r.optString("text")));
        return t.replace("{name}",cfg.optString("owner")).replace("{status}",active).replace("{until}",end);
    }
}
