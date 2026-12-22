package app.iris;

import android.content.*;
import android.telecom.Call;
import org.json.*;

/** The local list of recent calls. It never leaves the phone. */
final class CallHistory {
    static void log(Context c,Call call,String savedName){
        SharedPreferences prefs=c.getSharedPreferences("iris",0);
        Call.Details d=call.getDetails();String n=Calls.number(call);
        String kind=d.getCallDirection()==Call.Details.DIRECTION_OUTGOING?"Outgoing":d.getConnectTimeMillis()>0?"Incoming":"Missed";
        JSONArray a=new JSONArray(),existing;
        try{existing=new JSONArray(prefs.getString("events","[]"));}catch(Exception e){existing=new JSONArray();}
        long now=System.currentTimeMillis();JSONObject obj=new JSONObject();
        if(savedName!=null)Rules.put(obj,"caller",savedName);
        Rules.put(obj,"id",n);Rules.put(obj,"kind",kind);Rules.put(obj,"date",now);
        Rules.put(obj,"sec",d.getConnectTimeMillis()>0?(now-d.getConnectTimeMillis())/1000:0);
        a.put(obj);for(int i=0;i<existing.length()&&i<149;i++)a.put(existing.opt(i));
        prefs.edit().putString("events",a.toString()).putLong("lastEvent",now).apply();
    }
}
