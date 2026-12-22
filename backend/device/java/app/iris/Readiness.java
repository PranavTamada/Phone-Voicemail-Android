package app.iris;

import android.content.Context;
import android.media.AudioDeviceInfo;
import app.iris.core.audio.Wave;
import app.iris.core.audio.trial.AndroidTrial;
import app.iris.data.Vault;
import app.iris.domain.*;
import java.util.*;
import java.time.ZonedDateTime;

/** Read-only. No audio output, recorder, contact lookup or permission request. */
final class Readiness {
    String greeting="Unchecked",recording="Unchecked",failure="";
    long free=-1;
    static int candidates(DeviceChecks checks,int endpoint){
        int count=0;
        try{
            for(AudioDeviceInfo d:checks.audio.getAvailableCommunicationDevices())
                if(d.isSink() && AndroidTrial.matches(endpoint,d.getType()))count++;
            return count;
        }catch(RuntimeException unavailable){return -1;}
    }
    static boolean sound(Vault vault,Catalog.Greeting g){
        if(g==null || !g.enabled || g.audio.isEmpty())return false;
        try(app.iris.data.PcmFile.Source s=vault.source(g.audio)){
            return s.millis()==g.duration && g.duration>=100 &&
                g.duration<=app.iris.core.audio.PcmRates.GREETING_SECONDS*1000 && s.verify();
        }catch(Exception unavailable){return false;}
    }
    /** Checks the reply mode that the default greeting uses. */
    static Readiness inspect(Context app){
        Readiness result=new Readiness();
        try{
            result.free=app.getNoBackupFilesDir().getUsableSpace();
            Vault vault=MailStore.storage(app);
            Catalog c=vault.load();
            Resolver.Context who=new Resolver.Context();
            ZonedDateTime now=ZonedDateTime.now();
            if(c.calendar)try{CalendarBusy.query(app,who,now,1);}
            catch(RuntimeException unavailable){result.failure="Calendar rules could not be checked";return result;}
            boolean busy=false;
            for(long[] span:who.busy)if(span[0]<=now.toInstant().toEpochMilli() && span[1]>now.toInstant().toEpochMilli())busy=true;
            Catalog.Greeting usual=c.greetings.get(c.fallback);
            result.check(vault,c,now,busy,usual!=null && usual.accepts());
        }catch(Exception unavailable){result.failure="Encrypted library could not be opened";}
        return result;
    }
    void check(Vault vault,Catalog c,ZonedDateTime now,boolean busy,boolean replies){
        if(!c.voicemailEnabled){failure="Voicemail is off";return;}
        if(replies && !c.recordReplies){failure="Reply recording is off";return;}
        Catalog.Greeting neutral=c.greetings.get(c.fallback);
        boolean defaultOK=sound(vault,neutral);
        greeting=neutral==null?"Missing · choose Set as default":!defaultOK?"Disabled, damaged or silent":
            neutral.accepts()?"Available with reply":neutral.replies?"Disclosure pending":"Available · greeting only";
        Set<String> possible=new LinkedHashSet<>();
        if(defaultOK)possible.add(neutral.id);
        if(c.unknown && !c.unknownGreeting.isEmpty())possible.add(c.unknownGreeting);
        for(Catalog.Rule r:c.rules)if(r.active(now,busy))possible.add(r.greeting);
        boolean valid=false,undisclosed=false;
        for(String key:possible){
            Catalog.Greeting g=c.greetings.get(key);
            if(g==null || !g.enabled)continue;
            if(g.replies && !g.disclosed){undisclosed=true;continue;}
            if(g.accepts()==replies && (g==neutral?defaultOK:sound(vault,g))){valid=true;break;}
        }
        if(!valid)failure=undisclosed?"Review the greeting recording disclosure":
            possible.isEmpty()?"No current assignment or usable default. Choose Set as default.":
            "No audible greeting matches this recording mode";
        else if(replies && !vault.roomForReply())failure="Storage is too low for a reply.";
        recording=!replies?"Greeting only":valid?"Disclosure reviewed · "+(c.silenceSeconds==0?"until disconnect":"wait "+c.waitSeconds+" s · silence "+c.silenceSeconds+" s"):"No eligible reply greeting";
    }
}
