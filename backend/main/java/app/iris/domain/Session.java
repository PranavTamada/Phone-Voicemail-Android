package app.iris.domain;

import java.util.*;
import static app.iris.domain.Session.State.*;

/** A single call owner. Invalid, stale and repeated events have no side effects. */
public final class Session {
    public enum State {
        IDLE, RINGING, EVALUATING_RULES, WAITING_FOR_TIMEOUT, PREPARING_VOICEMAIL,
        ANSWERING, VERIFYING_AUDIO, PLAYING_GREETING, PLAYING_BEEP, RECORDING_REPLY,
        MONITORING, TAKING_OVER, SAVING_REPLY, COMPLETED, CANCELLED, FAILED
    }
    public enum Event {
        EVALUATE, READY, SEND, TIMEOUT, CONNECT, ACTIVE, VERIFIED, GREETED, BEEPED,
        LISTEN, STOP_LISTENING, TAKE_OVER, RELEASED, SAVE, REMOTE, STORED, ANSWER,
        REJECT, END, UNSAFE, EMPTY
    }
    public static final class Access {
        public boolean dialer,tx,rx,route,authorized,muted,privateOutput,ringing,deadline;
        public boolean blocked,emergency,voip,conference,otherCall,micBusy,lowBattery,lowStorage;
        public boolean available(boolean replies) {
            return dialer && tx && route && authorized && (!replies || rx)
                && !blocked && !emergency && !voip && !conference && !otherCall
                && !micBusy && !lowBattery && !lowStorage;
        }
    }
    public static final class Choice {
        public final String greetingId,audio,contact,name,reason;
        public final boolean replies;
        public final long durationMs;
        public Choice(Catalog.Greeting g,String contact){this(g,contact,"");}
        public Choice(Catalog.Greeting g,String contact,String reason) {
            this.reason=reason;
            if(!g.enabled || g.audio.isEmpty()) throw new IllegalArgumentException();
            this.contact=contact; greetingId=g.id; audio=g.audio; name=g.name; replies=g.accepts();durationMs=g.duration;
        }
    }
    private State state=IDLE;
    private String token="",call="";
    private Choice frozen;
    private boolean takeover;
    public synchronized State state(){return state;}
    public synchronized Choice choice(){return frozen;}
    public synchronized boolean terminal(){return state==COMPLETED || state==CANCELLED || state==FAILED;}
    public synchronized String ring(String id,Choice choice) {
        if(id==null || id.isEmpty() || id.equals(call) || choice==null) return null;
        if(state!=IDLE && !terminal()){state=FAILED;return null;}
        call=id;frozen=choice;takeover=false;
        token=UUID.randomUUID().toString();state=RINGING;return token;
    }
    public synchronized boolean send(String key,String id,Event e,Access a) {
        if(!token.equals(key) || !call.equals(id) || state==IDLE || terminal()) return false;
        State next=transition(e,a);
        if(next==null) return false;
        state=next;return true;
    }
    private State transition(Event e,Access a) {
        if(e==Event.UNSAFE) return FAILED;
        if(e==Event.END) return CANCELLED;
        if(e==Event.ANSWER || e==Event.REJECT)
            return state.ordinal()<=ANSWERING.ordinal()?CANCELLED:null;
        if(state==SAVING_REPLY) return e==Event.STORED?COMPLETED:null;
        if(e==Event.REMOTE && state!=RECORDING_REPLY && state!=MONITORING) return CANCELLED;
        if(!a.available(frozen.replies)) return FAILED;
        if(state.ordinal()>=VERIFYING_AUDIO.ordinal() && !a.muted) return FAILED;
        if(state==MONITORING && !a.privateOutput) return FAILED;
        switch(state) {
            case RINGING: return e==Event.EVALUATE?EVALUATING_RULES:null;
            case EVALUATING_RULES: return e==Event.READY?WAITING_FOR_TIMEOUT:null;
            case WAITING_FOR_TIMEOUT:
                if(e==Event.TIMEOUT && !a.deadline) return null;
                if(e==Event.SEND || e==Event.TIMEOUT) return a.ringing?PREPARING_VOICEMAIL:CANCELLED;
                break;
            case PREPARING_VOICEMAIL: if(e==Event.CONNECT) return a.ringing?ANSWERING:CANCELLED; break;
            case ANSWERING: if(e==Event.ACTIVE) return !a.ringing?VERIFYING_AUDIO:FAILED; break;
            case VERIFYING_AUDIO:
                if(e==Event.VERIFIED) return PLAYING_GREETING;
                // The owner may answer while the muted route is still being checked.
                if(e==Event.TAKE_OVER) return TAKING_OVER;
                break;
            case PLAYING_GREETING:
                if(e==Event.GREETED) return frozen.replies?PLAYING_BEEP:COMPLETED;
                if(e==Event.TAKE_OVER) return TAKING_OVER;
                break;
            case PLAYING_BEEP:
                if(e==Event.BEEPED) return RECORDING_REPLY;
                if(e==Event.TAKE_OVER) return TAKING_OVER;
                break;
            case RECORDING_REPLY: case MONITORING:
                if(e==Event.EMPTY) return CANCELLED;
                if(e==Event.LISTEN && a.privateOutput && state==RECORDING_REPLY) return MONITORING;
                if(e==Event.STOP_LISTENING && state==MONITORING) return RECORDING_REPLY;
                if(e==Event.TAKE_OVER){takeover=true;return TAKING_OVER;}
                if(e==Event.SAVE || e==Event.REMOTE) return SAVING_REPLY;
                break;
            case TAKING_OVER:
                if(e==Event.RELEASED) return takeover?SAVING_REPLY:COMPLETED;
                if(e==Event.EMPTY) return COMPLETED;
                break;
            default: break;
        }
        return null;
    }
}
