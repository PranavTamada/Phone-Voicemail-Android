package app.iris;

import static app.iris.CallPermit.Stage.*;

/** Anonymous identities and a virtual clock. No Android access in the host suite. */
public final class SessionPermitTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("session policy "+count);count++;}
    static class Auth implements CallPermit.Platform {
        boolean tx,rx,deny,stuck,lost;
        int opens,releases;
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
        System.out.println("PASS  "+count+" voicemail session and call permit checks");
    }
}
