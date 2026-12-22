package app.iris.domain;

import app.iris.core.audio.Reply;
import static app.iris.domain.Session.Event.*;
import static app.iris.domain.Session.State.*;

/** No platform calls, speaker, microphone or real endpoint. Each step needs the current call token. */
public final class Simulation {
    public final Session session=new Session();
    public final Session.Access access=new Session.Access();
    public final String id=Catalog.id(),token;
    private final int wait;
    private final boolean full;
    private BufferedReply sink;
    private byte[] result;
    public Simulation(Catalog c,Catalog.Greeting greeting,String contact) {
        wait=c.waitSeconds;full=c.full;
        access.dialer=access.tx=access.rx=access.route=access.authorized=access.ringing=true;
        access.deadline=c.timeout>0;
        token=session.ring(id,new Session.Choice(greeting,contact));
        step(EVALUATE);step(READY);
    }
    public synchronized boolean step(Session.Event e) {
        if(!session.send(token,id,e,access)) return false;
        switch(session.state()) {
            case ANSWERING: access.ringing=false;access.muted=true;break;
            case RECORDING_REPLY: if(sink==null) sink=new BufferedReply(wait,full);break;
            case TAKING_OVER:
                if(sink!=null) result=sink.finish(Reply.Stop.TAKEOVER);
                sink=null;
                step(result==null?EMPTY:RELEASED);break;
            case SAVING_REPLY:
                if(sink!=null) result=sink.finish(e==REMOTE?Reply.Stop.REMOTE:Reply.Stop.SAVE);
                sink=null;
                if(result==null) step(END);
                break;
            case FAILED: case CANCELLED: case COMPLETED:
                if(sink!=null)sink.finish(Reply.Stop.CANCEL);
                if(result!=null)java.util.Arrays.fill(result,(byte)0);
                sink=null;result=null;access.muted=false;break;
            default:break;
        }
        return true;
    }
    public synchronized void feed(short[] block) {
        if(sink==null || (session.state()!=RECORDING_REPLY && session.state()!=MONITORING)) return;
        if(!access.available(true) || !access.muted || (session.state()==MONITORING && !access.privateOutput)){
            step(UNSAFE);return;
        }
        sink.feed(block,block.length);
        if(sink.reason()!=Reply.Stop.RUNNING) step(sink.speech()?SAVE:EMPTY);
    }
    public static short[] tone(int frame) {
        short[] data=new short[Reply.FRAME];
        double level=2400+15000*Math.pow(Math.sin(0.21*frame+0.4),2);
        for(int i=0;i<data.length;i++)data[i]=(short)(level*Math.sin(2*Math.PI*i*(frame/15%2==0?450:650)/Reply.RATE));
        return data;
    }
    public synchronized byte[] take() {
        if(session.state()!=SAVING_REPLY) return null;
        byte[] data=result;result=null;return data;
    }
}
