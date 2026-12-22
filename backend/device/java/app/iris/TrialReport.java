package app.iris;

import android.content.*;
import android.os.SystemClock;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

/** A fixed vocabulary and UTC times. Never an input to session or permission decisions. */
final class TrialReport {
    enum Step { IDLE, RINGING, VALIDATING, ANSWERING_FOR_VOICEMAIL, SECURING_AUDIO_ROUTE,
        PLAYING_GREETING, PLAYING_BEEP, RECORDING_REPLY, FINALIZING, COMPLETED, TAKEOVER,
        CANCELLED, FAILED, DISCONNECTED }
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS",Locale.ROOT).withZone(ZoneOffset.UTC);
    private final Context context;
    private final UsbTrial test;
    private final ArrayDeque<String> rows=new ArrayDeque<>();
    private String lastStage="APPROVAL";
    private static final java.util.List<String> STAGES=Arrays.asList("APPROVAL","UNPLUG","CHECKING","READY","ARMED","BOUND","RUNNING","DONE","ENDED");
    volatile Step step=Step.IDLE;
    volatile String lastFailure="";
    private long beep=-1;
    static String now(){return CLOCK.format(Instant.now())+" UTC";}
    static SharedPreferences store(Context c){return c.getSharedPreferences("iris-device-report",Context.MODE_PRIVATE);}
    // Recheck the vocabulary of older reports before sharing anything on the phone-only screen.
    static String failure(String line){
        if(line.isEmpty())return "None recorded";
        String[] parts=line.split(" · ",3);
        if(parts.length==3 && parts[0].matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}[.][0-9]{3} UTC")){
            String[] phases=parts[1].split("/",-1);
            try{
                if(phases.length==2){
                    if(!STAGES.contains(phases[0]))return "Stage unavailable";
                    Step.valueOf(phases[1]);
                }
                else if(!parts[1].equals("RINGING"))return "Stage unavailable";
                return parts[0]+" · "+parts[1]+" · "+SafeReasons.filter(parts[2]);
            }catch(IllegalArgumentException unknown){return "Stage unavailable";}
        }
        return "Previous event withheld for privacy";
    }
    static void describe(Context c,Capabilities snapshot,UsbTrial test){
        SharedPreferences saved=store(c);
        String last=saved.getString("failure","");
        if(test!=null && test.report!=null && !test.report.lastFailure.isEmpty())last=test.report.lastFailure;
        snapshot.trialFailure=failure(last);
        if(test!=null){
            SessionPermit session=test.session;
            snapshot.cleanup=session.stage==SessionPermit.Stage.ENDED?SafeReasons.filter(session.cleanup):
                "Session unfinished · "+SafeReasons.filter(session.cleanup);
            return;
        }
        String history=saved.getString("history","");
        int marker=history.lastIndexOf("\nCleanup · ");
        if(history.isEmpty())snapshot.cleanup="No test report";
        else if(!saved.getBoolean("ended",false) || marker<0)
            snapshot.cleanup="Unverified · prior session has no final report";
        else snapshot.cleanup=SafeReasons.filter(history.substring(marker+"\nCleanup · ".length()));
    }
    static void noSession(Context c,String reason){
        String line=now()+" · RINGING · "+SafeReasons.filter(reason);
        Context app=c.getApplicationContext();
        IO.execute(()->store(app).edit().putString("failure",line).apply());
    }
    TrialReport(Context c,UsbTrial owner){context=c.getApplicationContext();test=owner;}
    synchronized void step(Step next){
        step=next;append(next.name(),false);
    }
    synchronized void event(String text){
        String value=SafeReasons.filter(text);
        CallPermit call=test.permit();
        boolean ended=test.session.stage==SessionPermit.Stage.ENDED || call!=null && call.stage==CallPermit.Stage.DONE && !call.completed;
        boolean chosen=text.equals("Takeover complete") || text.equals("Ordinary answer or decline selected") ||
            text.equals("Stopped from the PC") || text.equals("Stopped by owner") || text.startsWith("Greeting probe") || text.startsWith("Reply probe");
        boolean failed=ended && !chosen;
        append(value,failed);
    }
    synchronized void mark(String timing){
        long at=SystemClock.elapsedRealtime();
        if("Beep completed".equals(timing))beep=at;
        if("First authorized frame".equals(timing) && beep>=0)
            append("First authorized frame · handoff "+(at-beep)+" ms",false);
        else append(SafeReasons.filter(timing),false);
    }
    private void append(String message,boolean failed){
        CallPermit call=test.permit();
        String stage=call!=null && call.stage!=CallPermit.Stage.DONE?call.stage.name():test.session.stage.name();
        if(!stage.equals("ENDED"))lastStage=stage;
        String line=now()+" · "+lastStage+"/"+step+" · "+message;
        if(failed)lastFailure=line;
        rows.add(line);
        while(rows.size()>35)rows.removeFirst();
        // Serialize disk writes independently of the audio queue. No session data is restored.
        // Between calls nothing is held, so the report is complete whenever no call permit is open.
        boolean ended=test.session.stage==SessionPermit.Stage.ENDED || call==null || call.stage==CallPermit.Stage.DONE;
        String history=lines()+(ended?"\nCleanup · "+test.session.cleanup:""),failure=lastFailure;
        IO.execute(()->{
            SharedPreferences.Editor e=store(context).edit().putString("history",history).putBoolean("ended",ended);
            if(!failure.isEmpty())e.putString("failure",failure);
            e.apply();
        });
    }
    synchronized String lines(){return String.join("\n",rows);}
}
