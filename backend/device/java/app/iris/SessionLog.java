package app.iris;

import android.app.*;
import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The last few stops, reasons and restarts. Fixed wording and times only: no caller, code or token. */
final class SessionLog {
    static final int ROWS=40;
    private static SharedPreferences store(Context c){return c.getSharedPreferences("iris-voicemail-log",Context.MODE_PRIVATE);}
    static String read(Context c){
        String rows=store(c).getString("rows","");
        return rows.isEmpty()?"No stops or restarts recorded":rows;
    }
    static void add(Context c,String what){add(c,System.currentTimeMillis(),what);}
    private static synchronized void add(Context c,long when,String what){
        ArrayDeque<String> rows=new ArrayDeque<>();
        String saved=store(c).getString("rows","");
        if(!saved.isEmpty())rows.addAll(Arrays.asList(saved.split("\n")));
        rows.add(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(when))+" · "+what);
        while(rows.size()>ROWS)rows.removeFirst();
        // The process may be stopped a moment later, so this is written now.
        store(c).edit().putString("rows",String.join("\n",rows)).commit();
    }
    /** Copies Android's own record of how earlier Iris processes ended. Each one is written once. */
    static synchronized String exits(Context c){
        String latest="";
        try{
            List<ApplicationExitInfo> found=new ArrayList<>(c.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(null,0,8));
            found.sort(Comparator.comparingLong(ApplicationExitInfo::getTimestamp));
            long seen=store(c).getLong("exit",0),last=seen;
            for(ApplicationExitInfo exit:found){
                if(exit.getTimestamp()<=seen)continue;
                last=Math.max(last,exit.getTimestamp());
                // The first look records only the newest exit, not a history from before this version.
                if(seen==0 && exit!=found.get(found.size()-1))continue;
                String why=reason(exit.getReason(),exit.getDescription());
                if(!why.isEmpty())add(c,exit.getTimestamp(),"Iris ended · "+why+" · importance "+exit.getImportance());
                latest=why;
            }
            if(last>seen)store(c).edit().putLong("exit",last).commit();
        }catch(RuntimeException unavailable){/* The log is a help, never a condition. */}
        return latest;
    }
    /** The same reason as a sentence for the owner. */
    static String sentence(String why){
        if(why.equals("closed itself") || why.equals("crashed"))return "Iris "+why;
        if(why.equals("session closed"))return "The voicemail session was closed";
        if(why.equals("low memory"))return "The phone ran low on memory";
        if(why.startsWith("too much"))return "The phone closed Iris for "+why;
        if(why.startsWith("Android reason"))return "Android closed Iris (r"+why.substring(9)+")";
        return "Iris was "+why;
    }
    /** The description is matched, never copied. Empty for the stop that every restart causes. */
    static String reason(int code,String description){
        String text=description==null?"":description;
        if(text.contains("start instr"))return "";
        switch(code){
            case ApplicationExitInfo.REASON_USER_REQUESTED:
                return text.contains("remove task")?"swiped away":text.contains("finished inst")?"session closed":"force stopped";
            case ApplicationExitInfo.REASON_OTHER:return text.startsWith("o-kill")?"killed by the phone (o-kill)":"killed by the phone";
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "crashed";
            case ApplicationExitInfo.REASON_ANR:return "not responding";
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "low memory";
            case ApplicationExitInfo.REASON_SIGNALED:return "killed by a signal";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "too much battery or memory use";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE:return "closed because a permission changed";
            case ApplicationExitInfo.REASON_EXIT_SELF:return "closed itself";
            default:return "Android reason "+code;
        }
    }
}
