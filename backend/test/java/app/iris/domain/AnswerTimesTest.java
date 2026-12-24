package app.iris.domain;

import java.time.*;

public final class AnswerTimesTest {
    static int checks;
    static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    static ZonedDateTime at(String text){return LocalDateTime.parse(text).atZone(ZoneId.of("Asia/Kolkata"));}
    static long ms(String text){return at(text).toInstant().toEpochMilli();}
    public static void main(String[] args){
        check(AnswerTimes.always().active(at("2026-12-24T03:00")),"always");
        AnswerTimes hour=AnswerTimes.limited(ms("2026-12-24T10:00"),ms("2026-12-24T11:00"));
        check(hour.active(at("2026-12-24T10:00")) && hour.active(at("2026-12-24T10:59")),"one hour");
        check(!hour.active(at("2026-12-24T11:00")),"the hour is over");
        check(!hour.active(at("2026-12-24T09:00")),"a clock set back does not make it longer");
        check(!AnswerTimes.limited(ms("2026-12-20T10:00"),ms("2026-12-28T10:00")).active(at("2026-12-24T10:00")),"no limit is longer than a day");
        // 24 December 2026 is a Thursday, bit 3.
        AnswerTimes work=AnswerTimes.weekly(0b0011111,9*60,17*60);
        check(work.active(at("2026-12-24T09:00")) && !work.active(at("2026-12-24T17:00")) && !work.active(at("2026-12-24T08:59")),"working hours");
        check(!work.active(at("2026-12-26T12:00")),"not on Saturday");
        AnswerTimes night=AnswerTimes.weekly(1<<3,22*60,7*60);
        check(night.active(at("2026-12-24T23:00")) && night.active(at("2026-12-25T06:59")),"a night belongs to the day it starts");
        check(!night.active(at("2026-12-24T06:00")) && !night.active(at("2026-12-25T07:00")) && !night.active(at("2026-12-25T23:00")),"only that night");
        AnswerTimes monday=AnswerTimes.weekly(1,22*60,7*60);
        check(monday.active(at("2026-12-29T01:00")) && AnswerTimes.weekly(1<<6,22*60,7*60).active(at("2026-12-28T01:00")),"over the end of the week");
        check(AnswerTimes.weekly(1<<3,0,0).active(at("2026-12-24T13:00")),"a whole day");
        check(!AnswerTimes.weekly(0,0,0).active(at("2026-12-24T13:00")),"no day at all");
        check(AnswerTimes.next(18*60,at("2026-12-24T10:00"))==ms("2026-12-24T18:00") &&
            AnswerTimes.next(9*60,at("2026-12-24T10:00"))==ms("2026-12-25T09:00") &&
            AnswerTimes.next(10*60,at("2026-12-24T10:00"))==ms("2026-12-25T10:00"),"the next time");
        AnswerTimes back=AnswerTimes.stored(hour.since,hour.until,false,9,1,2);
        check(back.until==hour.until && !back.weekly,"stored limit");
        check(AnswerTimes.stored(0,0,false,0,0,0).active(at("2026-12-24T03:00")),"older settings mean always");
        check(AnswerTimes.stored(1,2,true,8,1,2).weekly,"stored week");
        System.out.println("PASS  "+checks+" checks of when voicemail answers");
    }
}
