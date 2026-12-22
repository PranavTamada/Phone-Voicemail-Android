package app.iris.core.audio.trial;

import java.io.*;
import java.nio.*;
import java.util.*;
import app.iris.core.audio.Wave;

public class TrialTest {
    static int count;
    static void expect(boolean b) {if(!b) throw new AssertionError();}
    static void pass(String label){System.out.println("OK  "+label);count++;}
    static class Fake implements Trial.Port {
        long time;
        int polls,starves,zeros;
        int opened,closed,written,head,when,spoken,starts,silence;
        boolean playing,aborted;
        int limit,adjustments;
        String problem;
        Fake(String f){problem=f;}
        boolean fault(String x){return problem.equals(x);}
        public long now(){return time;}
        public void sleep(int ms){
            if(ms==10){
                polls++;
                if(fault("gaps88"))ms=(polls==115||polls==315||polls==515)?88:(polls%3==0?16:17);
                if(fault("gaps150"))ms=(polls%125==0)?150:17;
                if(fault("isolated200"))ms=(polls==150||polls==400||polls==700)?200:17;
                if(fault("earlyCluster") && polls>=100 && polls<=103)ms=200;
                if(fault("cluster200") && polls>=500 && polls<=503)ms=200;
                if(fault("slowCadence"))ms=27;
            }
            time+=ms;
            if(fault("lag")&&time>3700)time+=300;
            if(!fault("stuck")&&(!fault("lateStuck")||time<4000)){
                if(head+ms*48>written)starves++;
                head=Math.min(written,head+ms*48);
            }
        }
        public void guard()throws Exception{
            boolean after=time>=4000;
            Trial.check(!after||!fault("lostFocus"),!after||!fault("power"),
                    after&&fault("hangup")?0:2,!after||!fault("unmute"),
                    after&&fault("speaker")?2:1,after&&fault("stop"));
        }
        public int target(){return fault("noDevice")?-1:14;}
        public int minimum(){return fault("badMin")?-2:4104;}
        public void open(int size){expect(size==24576);opened++;limit=size/2;}
        public int frames(){if(fault("badSize"))return 15000;
            if(fault("newSize")&&opened==1)return Math.min(limit,9216);
            if(fault("small"))return 4096;
            return limit;}
        public int resize(int ask){
            adjustments++;
            if(fault("unsupported"))return -3;
            if(fault("round"))ask=Math.min(12288,((ask+959)/960)*960);
            limit=ask;return frames();
        }
        public boolean prefer(){return !fault("rejected");}
        public int write(short[] b,int off,int len){
            if(playing && fault("badPrefill"))return -6;
            if(playing && fault("failedWrite") && time>3500)return -6;
            if(!playing && fault("denied"))return -4;
            if(!playing && fault("short"))return 500;
            int n=Math.min(Math.max(0,frames()-(written-head)),len);
            if(when>25){
                expect(playing && when>=25 && len<=frames() && spoken+len<=clip.total && off+len<=b.length);
                if(fault("partial"))n=Math.min(n,600);
                if(fault("zeroWrite")&&polls%9==0){n=0;zeros++;}
                if(fault("tooLarge"))return len+1;
                for(int i=0;i<n;i++){
                    int sample=spoken+i-Trial.LEAD;
                    if(b[off+i]!=expected(sample))throw new AssertionError("skipped or repeated sample "+sample);
                }
                spoken+=n;
            }else{
                expect(when<=25 && Arrays.equals(b,new short[len]));silence+=n;
            }
            written+=n;return n;
        }
        public void play(){expect(starts==0 && closed==0 && opened==1 && written==frames());starts++;playing=true;}
        public boolean playing(){return playing && !fault("paused");}
        public int routeType(){when++;return fault("wrongType")||fault("reroute")&&time>=4000?2:18;}
        public int routeId(){return fault("wrongID")?33:14;}
        public int head(){return fault("reset")&&time>3600?0:head;}
        public int underruns(){
            if(fault("earlyCluster"))return Math.max(0,Math.min(4,polls-99));
            if(fault("cluster200"))return Math.max(0,Math.min(4,polls-499));
            if(fault("unstable")&&time>=4000)return 1+(int)(time-4000)/50;
            if(fault("jumpThree")&&time>=4000)return 3;
            if(fault("underReset"))return time>=4000?0:1;
            return starves;
        }
        public void close(boolean abort){aborted=abort;closed++;playing=false;}
    }
    static Clip clip;
    static short[] reference;
    static short expected(int n){
        if(n<0 || n>=(reference==null?clip.voice:reference.length))return 0;
        return reference==null?(short)(n*131+1234):reference[n];
    }
    static void run(String issue,String reason)throws Exception{
        Fake f=new Fake(issue);Trial test=new Trial(f);
        String result="ok";
        try{test.play(clip);}catch(Trial.Stop ex){result=ex.getMessage();}
        if(!reason.equals(result))throw new AssertionError(issue+" yielded "+result);
        expect(f.opened<=1 && f.opened==f.closed && !f.playing);
        if(reason.equals("ok")){
            expect(test.matched==25 && test.queued==clip.total && f.spoken==clip.total);
            expect(f.silence==test.pre && f.head>=test.pre+clip.drain);
            expect(test.log.get("voicePlayedMs").equals(clip.voiceMs()));
            if(f.fault("unsupported"))expect(test.log.get("resizeUnsupported").equals(true));
            if(f.fault("gaps150"))expect((int)test.log.get("bufferGrows")>0);
            if(f.fault("round"))expect(test.log.get("initialFrames").equals(8640));
            if(f.fault("gaps88")||f.fault("gaps150")||f.fault("slowCadence")){
                expect(f.starves==0 && test.log.get("emptyPolls").equals(0));
                if(f.fault("gaps88")){
                    expect((int)test.log.get("bufferGrows")==0);
                    expect(test.maxGap==88 && (int)test.log.get("maxRefillFrames")==4224);
                }
            }
            if(f.fault("isolated200")){
                expect(f.starves==1 && test.log.get("underPolls").equals(1));
                expect((int)test.log.get("peakFrames")==12288 && (int)test.log.get("bufferShrinks")==2);
                expect((int)test.log.get("finalFrames")==8192);
            }
            if(f.fault("jumpThree"))expect(test.log.get("underDelta").equals(3) && test.log.get("underPolls").equals(1));
            if(f.fault("zeroWrite"))expect(f.zeros>0 && test.log.get("zeroWrites").equals(f.zeros));
            expect(f.starts==1 && !f.aborted && "greetingPlayed".equals(test.phase));
        }else {
            if(f.starts>0)expect(f.aborted);
            if(reason.equals("unstableBuffer"))expect(test.log.get("underPolls").equals(4) && (int)test.log.get("underDelta")>=4);
            if(f.time<3000)expect(f.spoken<=Trial.LEAD);
            if(f.when<25)expect(f.spoken==0);
            if(f.fault("earlyCluster"))expect(f.spoken>0 && test.log.get("voicePlayedMs").equals(0));
            if(issue.equals("denied"))expect(f.starts==0 && test.log.get("txWrite").equals(-4));
        }
        try{test.play(clip);throw new AssertionError();}catch(Trial.Stop e){expect("alreadyUsed".equals(e.getMessage()));}
        pass(issue+" -> "+reason+" with replay prevented");
    }
    public static void main(String[] a)throws Exception{
        // Deterministic synthetic ramp. No APK or private greeting required.
        int frames=32*Trial.HZ;
        byte[] wav=Wave.finish(new byte[44+frames*2],44+frames*2,Trial.HZ);
        ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<frames;i++)b.putShort(44+2*i,(short)(i*131+1234));
        clip=new Clip(wav,false);
        expect(clip.voiceMs()==32000 && clip.total==Trial.LEAD+frames+Trial.TAIL);
        pass("synthetic audio and zero padding");
        try{new Clip(Arrays.copyOf(wav,128),true);throw new AssertionError();}
        catch(IOException expected){pass("short clip refused");}
        run("normal","ok");run("partial","ok");
        run("noDevice","noUniqueTX");run("badMin","badBuffer");run("badPrefill","routePrefill");
        run("newSize","ok");run("badSize","badBuffer");run("small","ok");run("rejected","preferenceFailed");run("denied","shortPrefill");
        run("short","shortPrefill");run("paused","playStopped");run("wrongType","routeChanged");run("wrongID","routeChanged");
        run("stuck","noProgress");run("lateStuck","noProgress");run("lostFocus","leftScreen");
        run("hangup","callChanged");run("power","powerChanged");run("unmute","micOpened");
        run("speaker","earpieceChanged");run("stop","stopped");run("lag","stalled");
        run("failedWrite","writeFailed");run("unstable","unstableBuffer");
        run("reset","counterReset");run("reroute","routeChanged");
        run("gaps88","ok");run("gaps150","ok");run("slowCadence","ok");
        run("isolated200","ok");run("earlyCluster","unstableBuffer");run("cluster200","unstableBuffer");
        run("jumpThree","ok");run("underReset","underrunCounterReset");
        run("zeroWrite","ok");run("tooLarge","writeFailed");
        expect(Trial.speechMs(450368,28672,clip.voice)==6285 && Trial.speechMs(100,100,clip.voice)==0);
        pass("playback accounting");
        run("round","ok");run("unsupported","ok");
        clip.close();
        byte[] shortClip=Wave.finish(new byte[44+32000],44+32000,16000);
        for(int i=0;i<16000;i++)shortClip[45+2*i]=1;
        clip=new Clip(shortClip,true);
        reference=new short[Trial.HZ+Clip.BEEP];
        Arrays.fill(reference,0,Trial.HZ,(short)256);
        for(int i=0;i<Clip.BEEP;i++)reference[Trial.HZ+i]=Clip.beep(i);
        expect(clip.voice==Trial.HZ && clip.total==Trial.LEAD+reference.length);
        run("normal","ok");run("partial","ok");run("zeroWrite","ok");
        run("denied","shortPrefill");run("unmute","micOpened");
        clip.close();
        expect(Arrays.equals(shortClip,new byte[shortClip.length]));
        System.out.println(count+" engine checks passed with simulated Android hardware");
    }
}
