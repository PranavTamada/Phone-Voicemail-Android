package app.iris.core.audio.trial;

import app.iris.core.audio.*;
import app.iris.data.Vault;
import app.iris.domain.*;
import java.nio.file.Path;
import java.util.Arrays;
import javax.crypto.KeyGenerator;

/** Virtual output, virtual downlink and a real temporary encrypted catalog. */
public final class RunnerTest implements Runner.Evidence {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("lab check "+(checks+1));checks++;}
    private final String fault;
    private final Session.Access access=new Session.Access();
    private final Gate gate=RulesTest.ready();
    private Runner run;
    private boolean end;
    private final java.util.List<String> phases=new java.util.ArrayList<>();
    public void phase(String phase){
        phases.add(phase);
        if(fault.equals("takeGreeting") && phase.equals("greeting"))run.stop();
    }
    private final java.util.List<String> timings=new java.util.ArrayList<>();
    public void timing(String event){
        timings.add(event);
        // The owner saved, and the caller hangs up before the message is written.
        if(fault.equals("lateSave") && event.equals("Recording completed"))ending(200);
    }
    /** Android ends the call's audio first and says who hung up a moment later. */
    private long confirmed=-1;
    private void ending(long delay){confirmed=out.now()+delay;}
    private final Output out=new Output();
    private final Input in=new Input();
    private RunnerTest(String mode){
        fault=mode;
        access.authorized=access.muted=access.tx=access.rx=access.dialer=access.route=true;
        if(mode.equals("noRX") || mode.equals("greeting"))access.rx=false;
    }
    private int held;
    public AutoCloseable permission(boolean input){
        check(held==0 && input==out.closed);
        held=input?2:1;
        return ()->{
            check(held==(input?2:1));held=0;
            // The process that lends permissions died, so giving this one back fails and the session ends.
            if(input && fault.startsWith("lender")){
                access.authorized=access.tx=access.rx=false;
                if(fault.equals("lenderRemote"))end=true;
                if(fault.equals("lenderConflict"))access.otherCall=true;
                if(fault.equals("lenderStop"))run.stop();
                throw new IllegalStateException();
            }
        };
    }
    public Session.Access access(){return confirmed>=0 && !end()?null:access;}
    private boolean end(){return end || confirmed>=0 && !fault.equals("neverEnded") && out.now()>=confirmed;}
    public boolean live(){return !fault.equals("released");}
    public boolean secondCall(Object owner){return waiting && gate.owner==owner;}
    private boolean waiting;
    /** The owner took the call. Every other interruption keeps what the caller already said. */
    public boolean discard(){return fault.equals("takeRecording");}
    public boolean consent(){return !fault.equals("consent");}
    public boolean cleanRemoteEnd(Object owner){return end() && gate.owner==owner;}
    private class Output extends Rehearsal.SilentPort {
        boolean closed;
        Output(){super(()->true);}
        @Override public void guard()throws Trial.Stop{run.guard();}
        @Override public void close(boolean abort){super.close(abort);closed=true;}
    }
    private class Input implements Capture.Port {
        int reads,opens,closes;
        public long now(){return out.now();}
        public void sleep(int ms){out.sleep(ms);}
        boolean prepared;
        public void prepare(){check(out.closed && held==2 && phases.contains("opening"));prepared=true;}
        public void open(){check(prepared && out.closed && phases.equals(Arrays.asList("greeting","beep","opening")));opens++;}
        public int route(){
            if(fault.equals("unverified"))return 0;
            return reads>=14 && fault.equals("route")?4:3;
        }
        public int read(short[] b,int limit){
            reads++;
            if(fault.equals("stall"))return 0;
            if((fault.equals("long") && reads==90001) || (fault.equals("full") && reads==6001)){end=true;return 0;}
            if(fault.equals("badRead"))return limit+1;
            sleep(20);
            if(reads==14){
                switch(fault){
                    case "remote":end=true;break;
                    case "takeRecording":case "stop":run.stop();break;
                    case "lateRemote":case "neverEnded":ending(200);break;
                    case "tooLate":ending(5000);break;
                    case "manual":case "lateSave":run.saveRequested=true;break;
                    case "mute":access.muted=false;break;
                    case "second":waiting=true;break;
                    case "conflict":access.otherCall=true;break;
                    case "secondMute":waiting=true;access.muted=false;break;
                    case "expired":access.authorized=false;break;
                    case "endpoint":gate.block("endpoint");break;
                    case "clock":sleep(900);break;
                    case "unsafeRemote":end=true;access.otherCall=true;break;
                }
            }
            int level=fault.equals("noise")?55:fault.equals("full")||fault.equals("long")||reads<=12?200:reads<=20?145:0;
            Arrays.fill(b,0,Reply.FRAME,(short)level);
            return Reply.FRAME;
        }
        public void close(){closes++;}
    }
    private void exercise(Path base)throws Exception{
        Vault vault=new Vault(base.resolve(fault).toFile(),KeyGenerator.getInstance("AES").generateKey());
        Catalog c=vault.load();
        Catalog.Greeting g=new Catalog.Greeting();
        g.name="Synthetic";
        if(fault.equals("long")){
            try(app.iris.data.PcmFile.Writer writer=vault.create(24000)){
                short[] block=new short[24000];Arrays.fill(block,(short)500);
                for(int i=0;i<100;i++)writer.append(block,block.length);
                g.audio=writer.finish(writer.frames()).id;g.duration=100000;
            }
        }else{g.audio=vault.store(Wave.finish(new byte[32044],32044,16000));g.duration=1000;}
        g.disclosed=!fault.equals("greeting");
        c.greetings.put(g.id,g);
        if(fault.equals("long"))c.silenceSeconds=0;
        c.waitSeconds=3;
        vault.commit(c);
        run=new Runner(gate,gate.owner,gate.revision,this,new Session.Choice(g,"fixture"),
            fault.equals("deadline")?2000:fault.equals("long")?130000:90000);
        String failure="",id=null;
        try{id=run.execute(out,in,vault);}catch(Trial.Stop stop){failure=stop.getMessage();}
        check(held==0 && !gate.checking && gate.used && in.opens==in.closes && in.opens<=1);
        try{run.execute(out,in,vault);throw new AssertionError("replay");}
        catch(Trial.Stop expected){check("alreadyUsed".equals(expected.getMessage()));}
        Catalog saved=vault.load();
        int duration=0,part=0;
        switch(fault){
            case "normal":case "lender":case "lenderRemote":duration=900;check(run.frames==8400*16 && run.quietMs==8000);break;
            case "manual":case "lateSave":duration=280;break;
            // The block that was in flight when the second call arrived is not kept.
            case "second":duration=260;break;
            case "remote":case "lateRemote":duration=260;break;
            case "long":duration=1800000;check(run.frames==1800L*Reply.RATE && run.recordedMillis==duration);break;
            case "full":duration=120000;check(run.frames==120L*Reply.RATE);break;
            case "noise":check(failure.isEmpty() && run.frames==3*Reply.RATE);break;
            case "greeting":check(failure.isEmpty() && out.closed && in.opens==0);break;
            case "route":case "stop":case "endpoint":case "unsafeRemote":case "clock":case "expired":case "conflict":
            case "secondMute":case "mute":case "neverEnded":case "tooLate":part=260;break;
            case "lenderConflict":case "lenderStop":part=8400;break;
            case "unverified":check(failure.equals("rxUnverified"));break;
            case "badRead":check(failure.equals("rxReadError"));break;
            case "stall":check(failure.equals("rxStalled"));break;
            case "takeGreeting":check(failure.equals("stopped") && in.opens==0 && out.closed);break;
            case "takeRecording":check(failure.equals("stopped") && in.closes==1 && out.closed);break;
            case "deadline":check(failure.equals("expired"));break;
            case "consent":check(failure.equals("consentMissing"));break;
            case "released":check(failure.equals("sessionChanged"));break;
            default:check(failure.equals("accessLost"));
        }
        if(part>0){
            // The part before the interruption is saved once, marked, and the library is left clean.
            check(failure.isEmpty() && run.cut && id!=null && saved.messages.size()==1);
            Catalog.Message msg=saved.messages.get(id);
            check(msg.label.equals("Voicemail · Incomplete") && msg.contact.equals("fixture"));
            if(Math.abs(msg.duration-part)>0)throw new AssertionError(fault+" kept "+msg.duration);
            check(vault.verify(msg.audio));
            vault.recover();vault.recover();
            check(vault.load().messages.size()==1);
            String[] left=base.resolve(fault).toFile().list((d,n)->n.endsWith(".note") || n.endsWith(".work") || n.endsWith(".part"));
            check(left.length==0);
            return;
        }
        if(duration==0){check(id==null && saved.messages.isEmpty());return;}
        check(phases.equals(Arrays.asList("greeting","beep","opening","recording","saving")));
        check(timings.equals(Arrays.asList("Greeting completed","Beep completed","Recorder ready",
            "First authorized frame","First speech detected","Recording completed")));
        check(failure.isEmpty() && id!=null && saved.messages.size()==1);
        Catalog.Message msg=saved.messages.get(id);
        try(app.iris.data.PcmFile.Source src=vault.source(msg.audio)){
            byte[] first=new byte[2];
            check(msg.label.equals(fault.equals("second")?"Voicemail · Incomplete":"Voicemail"));
            check(msg.contact.equals("fixture") && msg.duration==duration && src.millis()==duration && src.verify());
            check(src.read(0,first,0,2)==2 && (first[0]&255)==200 && first[1]==0);
        }
    }
    public static void test(Path base)throws Exception{
        for(String fault:new String[]{"normal","manual","remote","full","long","noise","greeting","unsafeRemote","stop",
            "noRX","expired","consent","unverified","second","secondMute","conflict","mute","endpoint","deadline","route","badRead",
            "clock","stall","released","takeGreeting","takeRecording","lateRemote","lateSave","neverEnded","tooLate",
            "lender","lenderRemote","lenderConflict","lenderStop"})new RunnerTest(fault).exercise(base);
        System.out.println("PASS  "+checks+" developer runner assertions in 34 synthetic sessions");
    }
}
