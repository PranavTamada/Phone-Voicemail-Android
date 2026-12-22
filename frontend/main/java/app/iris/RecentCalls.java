package app.iris;

import java.util.*;
import org.json.*;

/** Filtering, grouping and per-entry actions for the Recents page. */
final class RecentCalls {
    static boolean missedOnly;
    static String search="";

    /** Keeps what the filter and search ask for, then folds repeats from the same number on one day. */
    static List<JSONObject> shown(Main m,List<JSONObject> events){
        List<JSONObject> out=new ArrayList<>();
        String wanted=search.toLowerCase(Locale.ROOT);
        for(JSONObject event:events){
            if(missedOnly && !"Missed".equals(event.optString("kind")))continue;
            String id=m.lookup(event.optString("id"));
            String text=id+" "+m.prefs.getString("name"+id,event.optString("caller",""));
            if(!wanted.isEmpty() && !text.toLowerCase(Locale.ROOT).contains(wanted))continue;
            JSONObject last=out.isEmpty()?null:out.get(out.size()-1);
            if(last!=null && same(m,last,event)){
                Rules.put(last,"count",last.optInt("count",1)+1);
                continue;
            }
            // A copy, so grouping never changes the stored history.
            out.add(copy(event));
        }
        return out;
    }
    private static boolean same(Main m,JSONObject a,JSONObject b){
        return !a.has("key") && !b.has("key") && a.optString("kind").equals(b.optString("kind"))
            && m.lookup(a.optString("id")).equals(m.lookup(b.optString("id")))
            && day(a.optLong("date"))==day(b.optLong("date"));
    }
    private static long day(long time){
        Calendar at=Calendar.getInstance();
        at.setTimeInMillis(time);
        return at.get(Calendar.YEAR)*1000L+at.get(Calendar.DAY_OF_YEAR);
    }
    private static JSONObject copy(JSONObject event){
        try{return new JSONObject(event.toString());}
        catch(JSONException impossible){return event;}
    }
    static void options(Main m,JSONObject event){
        String id=m.lookup(event.optString("id"));
        boolean callable=!PhoneBook.key(id).isEmpty();
        boolean card=m.ids().contains(id);
        List<String> labels=new ArrayList<>();
        if(callable){
            labels.add("Call details");
            labels.add("Text");
            if(!card)labels.add("Add to contacts");
            labels.add("Block number");
        }
        labels.add("Delete from Recents");
        String title=m.prefs.getString("name"+id,event.optString("caller",id));
        m.sheet().setTitle(title).setItems(labels.toArray(new String[0]),(d,i)->{
            switch(labels.get(i)){
                case "Call details":m.tab=1;m.detail=id;m.render();break;
                case "Text":m.message(id);break;
                case "Add to contacts":m.directory.create(id);break;
                case "Block number":m.directory.block(id);break;
                default:
                    delete(m,event);
                    m.render();
            }
        }).setNegativeButton("Close",null).show();
    }
    /** Removes a row and the repeats folded into it. Android's own call log is not touched. */
    static void delete(Main m,JSONObject row){
        try{
            JSONArray stored=new JSONArray(m.prefs.getString("events","[]")),kept=new JSONArray();
            int left=row.optInt("count",1);
            boolean found=false;
            for(int i=0;i<stored.length();i++){
                JSONObject event=stored.getJSONObject(i);
                if(event.optLong("date")==row.optLong("date"))found=true;
                if(found && left>0 && same(m,row,event))left--;
                else kept.put(event);
            }
            m.prefs.edit().putString("events",kept.toString()).apply();
        }catch(JSONException damaged){m.toast("Could not change history");}
    }
    static void find(Main m){
        m.field("Search recents",search,"A name or part of a number. Empty shows everything.",40,text->{
            search=text.trim();
            m.render();
        });
    }
}
