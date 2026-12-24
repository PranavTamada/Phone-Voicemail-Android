package app.iris.domain;

import java.time.*;

/** When Iris may answer unanswered calls by itself. Outside these times a call simply rings. */
public final class AnswerTimes {
    public static final int EVERY_DAY=127;
    /** The longest limit that the screen offers. */
    private static final long DAY=24*60*60000L;
    /** A limit in milliseconds since 1970, or 0 for none, and the moment it was chosen. */
    public final long since,until;
    public final boolean weekly;
    /** Bit 0 is Monday. */
    public final int days;
    /** Minutes of the day. Equal values mean the whole day. An end before the start is on the next day. */
    public final int start,end;
    private AnswerTimes(long since,long until,boolean weekly,int days,int start,int end){
        this.since=since;this.until=until;this.weekly=weekly;
        this.days=days&EVERY_DAY;this.start=Math.floorMod(start,1440);this.end=Math.floorMod(end,1440);
    }
    public static AnswerTimes always(){return new AnswerTimes(0,0,false,EVERY_DAY,0,0);}
    public static AnswerTimes limited(long since,long until){return new AnswerTimes(since,until,false,EVERY_DAY,0,0);}
    public static AnswerTimes weekly(int days,int start,int end){return new AnswerTimes(0,0,true,days,start,end);}
    public static AnswerTimes stored(long since,long until,boolean weekly,int days,int start,int end){
        return weekly?weekly(days,start,end):until==0?always():limited(since,until);
    }
    /** The next time the clock shows this minute of the day. */
    public static long next(int minute,ZonedDateTime now){
        ZonedDateTime at=now.toLocalDate().atTime(minute/60,minute%60).atZone(now.getZone());
        return (at.isAfter(now)?at:now.toLocalDate().plusDays(1).atTime(minute/60,minute%60).atZone(now.getZone())).toInstant().toEpochMilli();
    }
    /** A limit that has passed, or that a changed clock has made meaningless. */
    public boolean over(long now){return until!=0 && (now>=until || now<since || until-now>DAY);}
    public boolean active(ZonedDateTime now){
        if(!weekly)return !over(now.toInstant().toEpochMilli());
        int minute=now.getHour()*60+now.getMinute(),today=now.getDayOfWeek().getValue()-1,yesterday=(today+6)%7;
        if(start==end)return on(today);
        if(start<end)return on(today) && minute>=start && minute<end;
        return on(today) && minute>=start || on(yesterday) && minute<end;
    }
    private boolean on(int day){return (days&1<<day)!=0;}
}
