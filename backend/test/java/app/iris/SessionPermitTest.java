package app.iris;

import static app.iris.CallPermit.Stage.*;

/** Anonymous identities and a virtual clock. No Android access in the host suite. */
public final class SessionPermitTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("session policy "+count);count++;}
    static class Auth implements CallPermit.Platform {
        boolean tx,rx,deny,stuck,lost,dead;
        int opens,releases,pings;
        public void ping(){pings++;if(dead)throw new RuntimeException("fixture 987654");}
        public boolean available(boolean input){return !lost;}
        public boolean granted(boolean input){return input?rx:tx;}
        public void open(boolean input){
            if(tx||rx)throw new AssertionError("overlapping access");
            opens++;
            if(!deny){if(input)rx=true;else tx=true;}
        }
        public void close(){releases++;if(!stuck)tx=rx=false;}
    }
    static SessionPermit ready(Auth a){
        SessionPermit s=new SessionPermit(0);
        check(s.call(1,1,true)==null && !s.check(a,1) && a.opens==0);
        check(s.approve(2) && !s.approve(3));
        check(s.check(a,4) && s.stage==SessionPermit.Stage.READY && !s.check(a,5));
        check(a.releases==2 && !a.tx && !a.rx);
        return s;
    }
    /** One whole answered call: check, answer, play, listen, finish. */
    static void serve(SessionPermit s,Auth a,Object owner,long now,boolean reply)throws Exception{
        CallPermit p=s.call(now,1,reply);
        check(p!=null && p.bind(owner,now) && s.call(now,1,reply)==null);
        check(p.recheck(owner,now+10) && !a.tx && !a.rx);
        check(!p.recheck(owner,now+11));
        check(p.begin(owner,1,reply,now+20));
        try(AutoCloseable scope=p.scope(owner,false,now+30)){check(a.tx && !a.rx);}
        if(reply)try(AutoCloseable scope=p.scope(owner,true,now+40)){
            check(!a.tx && a.rx && p.progress(owner,now+50));
        }
        p.complete("Voicemail saved");
        check(p.completed && p.stage==DONE && !a.tx && !a.rx && !p.valid(owner,now+60));
    }
    public static void main(String[] args)throws Exception{
        Auth a=new Auth();
        SessionPermit session=ready(a);
        for(int i=0;i<20;i++){
            // Calls hours apart. The session has no expiry of its own once it is ready.
            serve(session,a,new Object(),1000+i*3600000L,i%3!=0);
            session.poll(2000+i*3600000L);
            check(session.stage==SessionPermit.Stage.READY);
        }
        check(session.calls==20 && !session.cleanupFailed);

        // A ringing call that is left alone releases nothing and frees the session for the next one.
        CallPermit left=session.call(100000000L,1,true);
        left.bind(new Object(),100000000L);
        session.poll(100000000L+60001);
        check(left.stage==DONE && session.stage==SessionPermit.Stage.READY);
        check(session.call(100070000L,2,false)!=null);
        session.end("Stopped from the PC");
        check(session.stage==SessionPermit.Stage.ENDED && session.current().stage==DONE);
        check(session.call(100080000L,1,true)==null && !session.approve(100080001L));

        a=new Auth();session=ready(a);
        Object owner=new Object();
        CallPermit p=session.call(10,2,true);
        check(p.bind(owner,11) && p.recheck(owner,12));
        check(!p.begin(new Object(),2,true,13) && !p.begin(owner,1,true,13) && !p.begin(owner,2,false,13));
        check(!p.begin(owner,2,true,3000));
        check(p.begin(owner,2,true,14) && !p.begin(owner,2,true,15));
        try(AutoCloseable scope=p.scope(owner,false,16)){
            check(p.valid(owner,17));
            try{p.scope(owner,true,18);throw new AssertionError();}catch(IllegalStateException expected){check(true);}
        }
        // The session ending mid-call takes the access with it.
        try(AutoCloseable scope=p.scope(owner,true,19)){
            check(a.rx);
            session.end("Android session connection was lost");
            check(!a.rx && !p.valid(owner,20));
        }

        // Access that cannot be given back ends the session.
        a=new Auth();session=ready(a);
        p=session.call(10,1,true);
        check(p.bind(owner,11) && p.recheck(owner,12) && p.begin(owner,1,true,13));
        p.scope(owner,false,14);
        a.stuck=true;
        p.end("Cancelled by owner");
        session.poll(15);
        check(p.cleanupFailed && session.cleanupFailed && session.stage==SessionPermit.Stage.ENDED);
        check(session.cleanup.equals("Release could not be verified") && session.call(16,1,true)==null);

        a=new Auth();a.deny=true;
        session=new SessionPermit(0);
        session.approve(1);
        check(!session.check(a,2) && session.stage==SessionPermit.Stage.ENDED);
        check(session.result.contains("MODIFY_PHONE_STATE"));

        session=new SessionPermit(0);
        session.poll(SessionPermit.APPROVAL_MS);
        check(session.stage==SessionPermit.Stage.ENDED && !session.approve(SessionPermit.APPROVAL_MS+1));

        // Android revoking the capability between calls refuses the next one.
        a=new Auth();session=ready(a);
        a.lost=true;
        p=session.call(10,1,true);
        check(p.bind(owner,11) && !p.valid(owner,12) && p.stage==DONE);
        session.poll(13);
        check(session.stage==SessionPermit.Stage.ENDED && session.call(14,1,true)==null);

        // A probe that Android refuses before an answer ends the session, not only that call.
        a=new Auth();session=ready(a);
        a.deny=true;
        p=session.call(10,1,true);
        check(p.bind(owner,11));
        try{p.recheck(owner,12);throw new AssertionError();}catch(IllegalStateException expected){check(true);}
        check(!p.begin(owner,1,true,13));
        session.poll(14);
        check(session.stage==SessionPermit.Stage.ENDED && session.result.contains("MODIFY_PHONE_STATE"));
        // The lending process dies between calls. The session notices without waiting for a caller.
        a=new Auth();session=ready(a);
        session.ping();check(a.pings==1 && session.stage==SessionPermit.Stage.READY);
        p=session.call(10,1,true);check(p.bind(owner,11));
        a.dead=true;
        session.ping();check(a.pings==1 && session.stage==SessionPermit.Stage.READY);
        p.end("Ordinary answer or decline selected");
        session.ping();
        check(session.stage==SessionPermit.Stage.ENDED && session.result.equals(SessionPermit.LENDER_GONE));

        // Declining and hanging up, many times over, never ends the session.
        a=new Auth();session=ready(a);
        for(int i=0;i<30;i++){
            p=session.call(100+i,1,true);
            check(p!=null && p.bind(owner,100+i) && p.recheck(owner,100+i));
            if(i%3==0)p.end("Ordinary answer or decline selected");
            else{
                check(p.begin(owner,1,true,100+i));
                AutoCloseable greeting=p.scope(owner,false,100+i);
                if(i%3==1)p.end("Call ended");
                else{greeting.close();p.scope(owner,true,100+i);p.end("Voicemail stopped");}
            }
            session.poll(100+i);session.ping();
            check(session.stage==SessionPermit.Stage.READY && !a.tx && !a.rx);
        }

        // A restart skips the approval only for an accepted token, and never skips the access check.
        a=new Auth();session=new SessionPermit(0);
        check(!session.resume(false) && session.stage==SessionPermit.Stage.APPROVAL && !session.check(a,1));
        check(session.resume(true) && session.stage==SessionPermit.Stage.CHECKING && !session.resume(true));
        check(session.call(2,1,true)==null && session.check(a,3) && a.opens==2);
        session.end("Stopped by owner");check(!session.resume(true));

        String token="0123456789abcdef0123456789abcdef";
        ResumeToken kept=ResumeToken.approve(token,7,5000);
        check(kept.accepts(token,7,5000) && kept.accepts(token,7,9000000) && !kept.digest.contains(token));
        check(!kept.accepts("1123456789abcdef0123456789abcdef",7,5001));
        check(!kept.accepts(null,7,5001) && !kept.accepts("",7,5001) && !kept.accepts(kept.digest,7,5001));
        // Another boot, a clock that went back, or a boot count Android will not tell.
        check(!kept.accepts(token,8,5001) && !kept.accepts(token,7,4999) && !kept.accepts(token,0,5001));
        check(ResumeToken.approve(token,0,1)==null && ResumeToken.approve("short",7,1)==null && ResumeToken.approve(null,7,1)==null);
        // What an empty or cleared store reads back as.
        ResumeToken none=new ResumeToken("",0,Long.MAX_VALUE);
        check(!none.current(0,5000) && !none.current(7,5000) && !none.accepts(token,7,5000));
        System.out.println("PASS  "+count+" voicemail session and call permit checks");
    }
}
