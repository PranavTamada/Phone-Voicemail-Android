package app.iris;

import static app.iris.TrialPermit.Stage.*;

/** Anonymous identities and a virtual clock. No Android access in the host suite. */
public final class TrialPermitTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("USB policy "+count);count++;}
    static class Auth implements TrialPermit.Platform {
        boolean tx,rx,deny,stuck,lost;
        public boolean available(boolean input){return !lost;}
        int releases;
        public boolean granted(boolean input){return input?rx:tx;}
        public void open(boolean input){
            if(tx||rx)throw new AssertionError("overlapping access");
            if(!deny){if(input)rx=true;else tx=true;}
        }
        public void close(){releases++;if(!stuck)tx=rx=false;}
    }
    static TrialPermit ready(Auth a,boolean reply)throws Exception{
        TrialPermit p=new TrialPermit(0,2,reply);
        check(!p.unplug(200,true));check(p.approve(210));check(!p.approve(211));
        check(!p.unplug(300,true));check(!p.unplug(3100,true));
        check(p.unplug(3310,true));
        p.verify(a,3311);
        return p;
    }
    public static void main(String[] args)throws Exception{
        Object owner=new Object();
        Auth failing=new Auth();
        TrialPermit expired=ready(failing,true);
        expired.poll(expired.until+1,true);
        check(expired.stage==DONE && !expired.bind(owner,expired.until+2));
        check(!expired.valid(owner,0)); // A clock reset cannot revive an expired session.
        TrialPermit release=ready(failing,true);
        check(release.bind(owner,4000) && release.recheck(owner,4020) && release.begin(owner,2,true,4030));
        release.scope(owner,false,4040);
        failing.stuck=true;
        release.end("Cancelled by owner");
        check(release.cleanupFailed && release.stage==DONE && !release.completed);
        check(release.cleanup.equals("Release could not be verified") && !release.valid(owner,4050));
        Auth a=new Auth();
        TrialPermit p=ready(a,true);
        check(p.stage==ARMED && a.releases==2 && !a.tx&&!a.rx);
        check(p.bind(owner,3400));check(!p.begin(owner,2,true,3450));
        check(p.recheck(owner,3460) && !a.tx && !a.rx);
        check(!p.begin(new Object(),2,true,3500));
        check(!p.begin(owner,1,true,3500));check(p.begin(owner,2,true,3500));
        check(!p.begin(owner,2,true,3501));
        try(AutoCloseable scope=p.scope(owner,false,3502)){
            check(a.tx&&!a.rx && p.valid(owner,3503));
            try{p.scope(owner,true,3504);throw new AssertionError();}catch(IllegalStateException expected){check(true);}
        }
        check(!a.tx && !a.rx);
        try(AutoCloseable scope=p.scope(owner,true,3600)){
            check(!a.tx && a.rx);
            p.end("cancelled");
        }
        check(!a.tx&&!a.rx && p.stage==DONE && !p.bind(owner,3601));
        a=new Auth();a.deny=true;
        try{ready(a,true);throw new AssertionError();}catch(IllegalStateException expected){check(a.releases==1);}
        a=new Auth();a.stuck=true;
        try{ready(a,true);throw new AssertionError();}catch(IllegalStateException expected){check(a.releases>=1);}
        a=new Auth();p=ready(a,false);
        check(a.releases==1 && p.bind(owner,4000) && p.recheck(owner,4001) && !p.begin(owner,2,true,4001));
        check(p.begin(owner,2,false,4002));
        try{p.scope(owner,true,4100);throw new AssertionError();}catch(IllegalStateException expected){check(true);}
        check(!p.valid(owner,1000000));
        a=new Auth();p=ready(a,true);check(p.bind(owner,3800));check(!p.bind(new Object(),3900)&&p.stage==DONE);
        p=ready(new Auth(),true);check(!p.bind(owner,400000)&&p.stage==DONE);
        p=ready(new Auth(),true);p.poll(5000,false);check(p.stage==DONE);
        check(!p.completed);
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,true,4100));
        try(AutoCloseable tx=p.scope(owner,false,4200)){
            a.tx=false;check(!p.valid(owner,4201));
        }
        p.complete("late completion");check(!p.completed && p.stage==DONE);
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,true,4100));
        try(AutoCloseable tx=p.scope(owner,false,4200)){}
        try(AutoCloseable rx=p.scope(owner,true,4300)){}
        p.complete("saved");check(p.completed && p.stage==DONE && !a.tx && !a.rx);
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,true,4100));
        try(AutoCloseable tx=p.scope(owner,false,4200)){}
        p.complete("missing reply");check(!p.completed && p.stage==DONE);
        a=new Auth();a.tx=true;p=ready(a,false);check(a.releases==0 && a.tx);
        check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,false,4100));
        try(AutoCloseable tx=p.scope(owner,false,4200)){}
        p.complete("greeting");check(p.completed && a.tx && a.releases==0);
        a=new Auth();p=ready(a,false);
        check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,false,4100));
        p.greeting(owner,4100,100000);check(p.until==134100);
        try(AutoCloseable tx=p.scope(owner,false,4200)){
            check(!p.progress(owner,4500));check(p.valid(owner,104100));
        }
        p.complete("long greeting");check(p.completed && !a.tx);
        a=new Auth();p=ready(a,true);
        check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,true,4100));
        try(AutoCloseable tx=p.scope(owner,false,4200)){}
        try(AutoCloseable rx=p.scope(owner,true,4300)){
            for(long now=5000;now<=1865000;now+=10000)check(p.progress(owner,now));
            check(!p.progress(new Object(),1865100));check(p.until==1895000);
            p.poll(1895000,true);check(!a.rx && p.stage==DONE);
        }
        a=new Auth();p=ready(a,false);
        check(p.bind(owner,4000)&&p.recheck(owner,4050)&&p.begin(owner,2,false,4100));
        p.limit(owner,5000);p.limit(owner,8000);
        try(AutoCloseable tx=p.scope(owner,false,4200)){
            p.poll(5000,true);check(!a.tx && !p.completed && p.stage==DONE);
        }
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000));
        a.deny=true;
        try{p.recheck(owner,4050);throw new AssertionError();}catch(IllegalStateException expected){
            check(p.stage==DONE && !p.begin(owner,2,true,4100) && !a.tx&&!a.rx);
        }
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000));
        check(!p.recheck(new Object(),4100) && p.recheck(owner,4200));
        check(!p.begin(owner,2,true,6500));
        a=new Auth();
        p=new TrialPermit(0,2,true,true);
        java.util.List<String> events=new java.util.ArrayList<>();
        p.observe(events::add);
        check(p.approve(100));check(!p.unplug(200,true)&&p.unplug(3200,true));
        p.verify(a,3210);
        check(p.stage==DONE && p.diagnosticPassed && !p.completed && !p.bind(owner,3300));
        check(a.releases==2 && !a.tx && !a.rx);
        check(events.toString().contains("No-call checks passed"));
        p=ready(new Auth(),true);p.poll(5000,false);
        check(p.stage==DONE && !p.valid(owner,5001) && !p.bind(owner,5001));
        check(!p.result.isEmpty() && p.verifiedTX && p.verifiedRX);
        p=ready(new Auth(),true);p.poll(184000,true);
        check(p.result.contains("incoming") && p.stage==DONE);
        p=ready(new Auth(),true);check(p.bind(owner,4000));p.poll(65000,true);
        check(p.result.contains("ring") && !p.valid(owner,65001));
        a=new Auth();p=ready(a,true);check(p.bind(owner,3900)&&p.recheck(owner,4000));
        check(p.begin(owner,2,true,4100));a.deny=true;
        try{p.scope(owner,false,4200);throw new AssertionError();}catch(IllegalStateException expected){
            check(!p.completed && !p.valid(owner,4201) && p.result.contains("MODIFY_PHONE_STATE"));
        }
        a=new Auth();p=ready(a,true);check(p.bind(owner,3900));
        a.lost=true;check(!p.valid(owner,4000) && p.stage==DONE && p.verifiedTX && p.verifiedRX);
        a=new Auth();p=ready(a,true);check(p.bind(owner,4000)&&p.recheck(owner,4100)&&p.begin(owner,2,true,4200));
        try(AutoCloseable tx=p.scope(owner,false,4300)){}
        try(AutoCloseable rx=p.scope(owner,true,4400)){
            for(long tick=5000;tick<1900000;tick+=10000)check(p.progress(owner,tick));
            check(!p.progress(new Object(),1900000));p.poll(1940000,true);
            check(p.stage==DONE && !a.rx);
        }
        System.out.println("PASS  "+count+" instrumentation lifecycle checks");
    }
}
