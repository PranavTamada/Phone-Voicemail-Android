package app.iris;

import android.content.SharedPreferences;
import app.iris.domain.AnswerTimes;
import java.time.ZonedDateTime;

/** The owner's choice of when Iris may answer by itself, kept beside the other call settings. */
final class AnswerPlan {
    static final String ON="autoAnswer";
    static AnswerTimes times(SharedPreferences p){
        return AnswerTimes.stored(p.getLong("autoAnswerSince",0),p.getLong("autoAnswerUntil",0),p.getBoolean("autoAnswerWeekly",false),
            p.getInt("autoAnswerDays",AnswerTimes.EVERY_DAY),p.getInt("autoAnswerStart",0),p.getInt("autoAnswerEnd",0));
    }
    static void save(SharedPreferences p,AnswerTimes t){
        p.edit().putLong("autoAnswerSince",t.since).putLong("autoAnswerUntil",t.until).putBoolean("autoAnswerWeekly",t.weekly)
            .putInt("autoAnswerDays",t.days).putInt("autoAnswerStart",t.start).putInt("autoAnswerEnd",t.end).apply();
    }
    /** The owner wants it at all. A time limit that has passed ends that. */
    static boolean wanted(SharedPreferences p){return p.getBoolean(ON,false) && !times(p).over(System.currentTimeMillis());}
    static boolean now(SharedPreferences p){return p.getBoolean(ON,false) && times(p).active(ZonedDateTime.now());}
    static void turn(SharedPreferences p,boolean on){
        if(on && times(p).over(System.currentTimeMillis()))save(p,AnswerTimes.always());
        p.edit().putBoolean(ON,on).apply();
    }
}
