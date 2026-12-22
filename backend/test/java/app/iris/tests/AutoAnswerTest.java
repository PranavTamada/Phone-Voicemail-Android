package app.iris.tests;

import app.iris.domain.AutoAnswer;
import app.iris.domain.Catalog;
import app.iris.domain.Session;
import static app.iris.domain.Session.Event.*;

/** The delay choices, and the state rules an automatic call relies on. */
public final class AutoAnswerTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("automatic voicemail "+count);count++;}
    static Session.Access access(){
        Session.Access a=new Session.Access();
        a.dialer=a.tx=a.rx=a.route=a.authorized=true;
        return a;
    }
    public static void main(String[] args){
        for(int value:new int[]{10,15,20,25})check(AutoAnswer.delay(value)==value);
        for(int value:new int[]{0,-1,5,11,30,Integer.MAX_VALUE})check(AutoAnswer.delay(value)==20);

        // The owner answers after voicemail did, while the muted route is still being checked.
        Catalog.Greeting g=new Catalog.Greeting();
        g.audio="fixture";g.disclosed=true;
        Session s=new Session();
        String token=s.ring("call",new Session.Choice(g,""));
        Session.Access a=access();a.ringing=true;
        check(s.send(token,"call",EVALUATE,a) && s.send(token,"call",READY,a));
        check(s.send(token,"call",SEND,a) && s.send(token,"call",CONNECT,a));
        a=access();a.muted=true;
        check(s.send(token,"call",ACTIVE,a) && s.state()==Session.State.VERIFYING_AUDIO);
        check(s.send(token,"call",TAKE_OVER,a) && s.state()==Session.State.TAKING_OVER);
        check(!s.send(token,"call",VERIFIED,a) && !s.send(token,"call",BEEPED,a));
        check(s.send(token,"call",EMPTY,a) && s.terminal());
        System.out.println("PASS  "+count+" automatic voicemail checks");
    }
}
