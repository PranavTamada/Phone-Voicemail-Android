package app.iris.tests;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.crypto.*;
import app.iris.data.*;
import app.iris.core.audio.*;
import app.iris.domain.*;
import app.iris.domain.Catalog.*;
import app.iris.core.audio.trial.*;
import static app.iris.domain.Session.Event.*;
import static app.iris.domain.Session.State.*;

public final class Offline {
    static int checks;
    static void check(boolean yes){checks++;if(!yes)throw new AssertionError("Check "+checks);}
    interface Work {void run() throws Exception;}
    static void fails(Work task) throws Exception {
        try{task.run();throw new AssertionError("Expected rejection");}catch(Exception expected){checks++;}
    }
    static Greeting add(Catalog c,String name){
        Greeting g=new Greeting();g.name=name;g.audio=Catalog.id();g.disclosed=true;c.greetings.put(g.id,g);return g;
    }
    static Rule rule(Catalog c,Greeting g,String range){
        Rule r=new Rule();r.greeting=g.id;r.start=LocalTime.parse(range.substring(0,5));r.end=LocalTime.parse(range.substring(6));
        c.rules.add(r);return r;
    }
    static String win(Catalog c,Resolver.Context who,ZonedDateTime t){
        List<Resolver.Match> list=Resolver.resolve(c,who,t);return list.isEmpty()?"":list.get(0).greeting.name;
    }
    static void schedules(){
        Catalog c=new Catalog();Greeting base=add(c,"neutral");c.fallback=base.id;
        Resolver.Context who=new Resolver.Context();who.contact="fixture";
        ZonedDateTime t=ZonedDateTime.parse("2026-05-01T22:00:00+02:00[Europe/Paris]");
        Rule night=rule(c,add(c,"night"),"22:00-06:00");
        night.days=16;night.first=night.last=t.toLocalDate();
        check(win(c,who,t.minusNanos(1)).equals("neutral"));
        check(win(c,who,t).equals("night"));check(win(c,who,t.plusHours(7)).equals("night"));
        check(win(c,who,t.plusHours(8)).equals("neutral"));
        check(Resolver.next(c,who,t,7).equals(t.plusHours(8)));
        check(win(c,who,t.plusDays(7)).equals("neutral"));
        night.exceptions.add(t.toLocalDate());check(win(c,who,t.plusHours(4)).equals("neutral"));night.exceptions.clear();
        night.sim="sim1";check(win(c,who,t).equals("neutral"));who.sim="sim1";
        check(win(c,who,t).equals("night"));
        Rule group=rule(c,add(c,"group"),"00:00-00:00");group.group="club";
        c.groups.put("club",Collections.singleton(who.contact));check(win(c,who,t).equals("group"));
        Rule person=rule(c,add(c,"person"),"00:00-00:00");person.contact=who.contact;
        check(win(c,who,t).equals("person"));
        Rule timed=rule(c,add(c,"timed"),"21:00-23:00");timed.contact=who.contact;
        check(win(c,who,t).equals("timed"));
        Rule override=rule(c,add(c,"override"),"00:00-00:00");override.since=t.toInstant().toEpochMilli();override.until=override.since+1000;
        check(win(c,who,t).equals("override"));check(win(c,who,t.plusSeconds(1)).equals("timed"));
        check(Resolver.resolve(c,who,t).size()==6);
        check(Resolver.next(c,who,t,1).equals(t.plusSeconds(1)));
        Collections.swap(c.order,0,2);check(win(c,who,t).equals("person"));
        who.blocked=true;check(win(c,who,t).isEmpty());who.blocked=false;
        who.contact="";check(win(c,who,t).equals("neutral"));c.unknown=false;check(win(c,who,t).isEmpty());
        Greeting unsaved=add(c,"unknown");c.unknownGreeting=unsaved.id;
        check(win(c,who,t).isEmpty());c.unknown=true;
        check(win(c,who,t).equals("unknown"));
        // A caller without a card never hears a contact, group or schedule greeting.
        for(Resolver.Match match:Resolver.resolve(c,who,t))check(match.id.equals("default") || match.id.equals("unknown"));
        unsaved.enabled=false;check(win(c,who,t).equals("neutral"));
        unsaved.enabled=true;who.contact="fixture";check(win(c,who,t).equals("person"));
        c.removeGreeting(unsaved.id);check(c.unknownGreeting.isEmpty());
        who.contact="different";who.broken=Collections.singleton(night.greeting);who.spam=true;c.spam=false;check(win(c,who,t).isEmpty());
        c.spam=true;who.broken=Collections.singleton(c.greetings.get(night.greeting).audio);
        check(win(c,who,t.plusMinutes(1)).equals("neutral"));
        base.enabled=false;check(win(c,who,t.plusMinutes(1)).isEmpty());
        c=new Catalog();Rule one=rule(c,add(c,"early"),"01:30-02:30");
        Rule two=rule(c,add(c,"other"),"01:30-02:30");
        ZonedDateTime fold=ZonedDateTime.parse("2026-11-01T01:45:00-04:00[America/New_York]");
        check(win(c,who,fold).equals("early"));Collections.reverse(c.rules);check(win(c,who,fold).equals("other"));
        check(Resolver.next(c,who,fold,1).equals(fold.plusMinutes(15)));
        check(win(c,who,fold.withLaterOffsetAtOverlap()).equals("other"));
        ZonedDateTime gap=ZonedDateTime.parse("2026-03-08T01:55:00-05:00[America/New_York]");
        check(Resolver.next(c,who,gap,1).equals(gap.plusMinutes(5)));
        check(win(c,who,gap.withZoneSameInstant(ZoneOffset.UTC)).isEmpty());
        two.busy=true;c.calendar=true;check(win(c,who,fold).equals("early"));
        who.busy.add(new long[]{fold.toInstant().toEpochMilli(),fold.plusSeconds(3).toInstant().toEpochMilli()});
        check(win(c,who,fold).equals("other"));check(win(c,who,fold.plusSeconds(3)).equals("early"));
    }
    static Simulation start(Catalog c,Greeting g){
        Simulation sim=new Simulation(c,g,"fixture");
        check(sim.step(SEND));check(sim.step(CONNECT));check(sim.step(ACTIVE));check(sim.step(VERIFIED));
        return sim;
    }
    static void calls(){
        Catalog c=new Catalog();Greeting g=add(c,"frozen");
        Simulation s=new Simulation(c,g,"fixture");check(!s.step(TIMEOUT));
        check(!s.session.send("stale",s.id,SEND,s.access));check(!s.session.send(s.token,"other",SEND,s.access));
        check(s.step(ANSWER));check(!s.step(SEND));check(s.session.state()==CANCELLED);
        s=new Simulation(c,g,"fixture");check(s.step(REJECT));check(!s.step(ANSWER));check(!s.step(CONNECT));
        c.timeout=10;s=new Simulation(c,g,"fixture");s.access.ringing=false;s.step(TIMEOUT);check(s.session.state()==CANCELLED);
        s=new Simulation(c,g,"fixture");s.step(TIMEOUT);s.step(ANSWER);check(!s.step(CONNECT));
        s=new Simulation(c,g,"fixture");check(s.session.ring(s.id,s.session.choice())==null);check(s.session.state()==WAITING_FOR_TIMEOUT);
        check(s.session.ring("second",s.session.choice())==null);check(s.session.state()==FAILED);
        for(int i=0;i<14;i++){
            s=new Simulation(c,g,"fixture");Session.Access a=s.access;
            switch(i){
                case 0:a.authorized=false;break;case 1:a.tx=false;break;case 2:a.rx=false;break;
                case 3:a.route=false;break;case 4:a.otherCall=true;break;case 5:a.conference=true;break;
                case 6:a.micBusy=true;break;case 7:a.lowStorage=true;break;case 8:a.emergency=true;break;
                case 9:a.blocked=true;break;case 10:a.dialer=false;break;case 11:a.voip=true;break;
                case 12:a.micBusy=true;break;case 13:a.lowBattery=true;break;
            }
            s.step(SEND);check(s.session.state()==FAILED);check(!s.step(CONNECT));
        }
        g.disclosed=false;s=start(c,g);s.step(GREETED);check(s.session.state()==COMPLETED);check(!s.step(BEEPED));
        g.disclosed=true;s=start(c,g);s.step(REMOTE);check(s.session.state()==CANCELLED);
        s=start(c,g);s.access.muted=false;s.step(GREETED);check(s.session.state()==FAILED);
        s=start(c,g);s.step(GREETED);s.step(BEEPED);check(!s.step(LISTEN));s.access.privateOutput=true;check(s.step(LISTEN));
        s.access.privateOutput=false;s.feed(Simulation.tone(1));check(s.session.state()==FAILED);check(s.take()==null);
        s=start(c,g);s.step(GREETED);s.step(BEEPED);s.step(REMOTE);check(s.take()==null);
        for(Session.Event event:new Session.Event[]{TAKE_OVER,REMOTE,SAVE}){
            s=start(c,g);s.step(GREETED);s.step(BEEPED);for(int i=0;i<20;i++)s.feed(Simulation.tone(i));
            s.step(event);s.feed(Simulation.tone(1));check(s.take().length==44+20*640);
            check(s.take()==null);s.step(STORED);check(s.session.state()==COMPLETED);
        }
        check(new Session().state()==IDLE);
    }
    static void pcm() throws Exception {
        short[] silence=new short[320];BufferedReply r=new BufferedReply(12,false);
        r.feed(Simulation.tone(0),320);
        for(int i=0;i<599;i++)r.feed(silence,320);
        check(r.reason()==Reply.Stop.EMPTY);check(r.finish(Reply.Stop.SAVE)==null);
        r=new BufferedReply(12,false);
        for(int i=0;i<12;i++)r.feed(Simulation.tone(i),320);
        check(r.speech());
        for(int i=0;i<399;i++)r.feed(silence,320);
        check(r.reason()==Reply.Stop.RUNNING);r.feed(silence,320);check(r.reason()==Reply.Stop.SILENCE);
        byte[] wav=r.finish(Reply.Stop.SAVE);check(r.samples()==8240*16);check(Wave.millis(wav)==740);check(r.finish(Reply.Stop.SAVE)==null);
        check(Wave.millis(Wave.trim(wav,20,240))==220);
        check(Wave.levels(wav,72)[0]>0);
        wav[40]++;fails(()->Wave.rate(wav));
        r=new BufferedReply(3,true);for(int i=0;i<850;i++)r.feed(silence,320);
        for(int i=0;i<12;i++)r.feed(Simulation.tone(i),320);
        for(int i=0;i<1600;i++)r.feed(new short[641],641);
        check(r.reason()==Reply.Stop.RUNNING);check(r.samples()>960000);
        check(Wave.millis(r.finish(Reply.Stop.SAVE))>60000);
        r=new BufferedReply(12,false);for(int i=0;i<3001;i++)r.feed(Simulation.tone(i),320);
        check(r.reason()==Reply.Stop.RUNNING);check(r.samples()>960000);
    }
    static void physicalEligibility(){
        Session.Access a=new Session.Access();
        a.authorized=a.dialer=a.ringing=a.tx=a.route=true;
        check(Pickup.canClaim(a,false,true,true,true,true));
        check(!Pickup.canClaim(a,true,true,true,true,true));
        a.rx=true;
        check(!Pickup.canClaim(a,true,true,true,true,false));
        check(!Pickup.canClaim(a,true,true,true,false,true));
        check(!Pickup.canClaim(a,true,true,false,true,true));
        check(!Pickup.canClaim(a,true,false,true,true,true));
        a.otherCall=true;check(!Pickup.canClaim(a,true,true,true,true,true));
        a.otherCall=false;a.micBusy=true;check(!Pickup.canClaim(a,true,true,true,true,true));
        a.micBusy=false;a.ringing=false;check(!Pickup.canClaim(a,true,true,true,true,true));
        Catalog old=new Catalog();Message sample=new Message();sample.label="Simulated reply";
        old.messages.put(sample.id,sample);check(old.inbox(null,false).isEmpty() && old.messages.size()==1);
    }
    static void sampleIntegrity()throws Exception{
        BufferedReply r=new BufferedReply(12,false);
        short[] block=new short[800];
        for(int i=0;i<block.length;i++)block[i]=(short)(i*73-32768);
        for(int i=0;i<1200;i++){
            if(r.feed(block,0)!=0 || r.feed(block,800)!=800)throw new AssertionError("short read");
        }
        check(r.samples()==960000 && r.peak()==32768 && r.rms()>0 && r.nonzero()>0);
        check(r.reason()==Reply.Stop.RUNNING);
        byte[] saved=r.finish(Reply.Stop.SAVE);
        check(saved.length==1920044 && Wave.rate(saved)==16000);
        java.nio.ShortBuffer words=java.nio.ByteBuffer.wrap(saved,44,saved.length-44)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        for(int i=0;i<r.samples();i++)if(words.get()!=block[i%800])throw new AssertionError("changed PCM");
        r=new BufferedReply(12,false);
        for(int i=0;i<5;i++)r.feed(block,800);
        check(r.speech() && r.finish(Reply.Stop.CANCEL)==null && r.feed(block,800)==0);
        check(r.finish(Reply.Stop.SAVE)==null);
    }
    static SecretKey key() throws Exception {KeyGenerator kg=KeyGenerator.getInstance("AES");kg.init(256);return kg.generateKey();}
    static char[] pass(){return "synthetic test phrase".toCharArray();}
    static void demo(Path root) throws Exception {
        SecretKey key=key();File dir=root.resolve("library").toFile();Vault v=new Vault(dir,key);Catalog c=v.load();
        byte[] clip=Wave.finish(new byte[44+32000],32044,16000);
        Greeting g=add(c,"example");g.audio=v.store(clip);g.duration=Wave.millis(clip);
        Rule r=rule(c,g,"09:00-11:00");r.contact="fixture";v.commit(c);
        Resolver.Context who=new Resolver.Context();who.contact=r.contact;
        Resolver.Match m=Resolver.resolve(v.load(),who,ZonedDateTime.parse("2026-05-02T09:00:00Z")).get(0);
        Simulation s=start(c,m.greeting);m.greeting.audio="changed";check(s.session.choice().audio.equals(g.audio));
        check(Arrays.equals(v.audio(s.session.choice().audio),clip));
        Rehearsal report=Rehearsal.run(v.audio(s.session.choice().audio),true,()->true);
        check(report.durationMs==1000 && report.verified==25 && report.beepMs==250);
        check(report.initial==8192 && report.capacity==12288);
        check(Rehearsal.run(clip.clone(),false,()->true).beepMs==0);
        fails(()->Rehearsal.run(clip.clone(),true,()->false));
        s.feed(Simulation.tone(9));s.step(GREETED);s.feed(Simulation.tone(9));s.step(BEEPED);
        for(int i=0;i<75;i++)s.feed(Simulation.tone(i));s.step(SAVE);
        Message msg=new Message();msg.id=s.token;msg.contact=s.session.choice().contact;
        byte[] reply=s.take();msg.audio=v.store(reply);msg.duration=Wave.millis(reply);check(msg.duration==1500);
        c.messages.put(msg.id,msg);v.commit(c);s.step(STORED);check(s.session.state()==COMPLETED);
        Catalog reopened=new Vault(dir,key).load();
        check(reopened.inbox(null,false).get(0)==reopened.inbox("fixture",false).get(0));
        check(reopened.inbox("",false).isEmpty());check(reopened.inbox("other",false).isEmpty());
        check(Wave.levels(v.audio(msg.audio),72)[3]>0);
        ByteArrayOutputStream out=new ByteArrayOutputStream();v.export(msg.audio,out);check(Arrays.equals(reply,out.toByteArray()));
        byte[] disk=Files.readAllBytes(dir.toPath().resolve(msg.audio+".iris"));check(!Arrays.equals(reply,disk));
        fails(()->new Vault(dir,key()).load());
        Files.write(dir.toPath().resolve("pending-1.part"),new byte[]{1});v.clean(c);check(!Files.exists(dir.toPath().resolve("pending-1.part")));
        ByteArrayOutputStream backup=new ByteArrayOutputStream();v.backup(backup,pass());
        byte[] archive=backup.toByteArray();Vault restored=new Vault(root.resolve("restored").toFile(),key());
        fails(()->restored.restore(new ByteArrayInputStream(archive),"wrong test phrase".toCharArray()));
        fails(()->restored.restore(new ByteArrayInputStream(Arrays.copyOf(archive,archive.length-2)),pass()));
        check(restored.load().messages.isEmpty());
        restored.restore(new ByteArrayInputStream(archive),pass());check(Arrays.equals(restored.levels(msg.audio,72),Wave.levels(reply,72)) || restored.verify(msg.audio));
        ByteArrayOutputStream exported=new ByteArrayOutputStream();restored.export(msg.audio,exported);check(Arrays.equals(exported.toByteArray(),reply));
        fails(()->restored.restore(new ByteArrayInputStream(archive),pass()));
        byte[] current=CatalogCodec.encode(c);
        fails(()->CatalogCodec.decode(Arrays.copyOf(current,current.length-1)));
        byte[] v3=Arrays.copyOf(current,current.length-6);v3[3]=3;
        check(CatalogCodec.decode(v3).silenceSeconds==8);
        byte[] old=Arrays.copyOf(v3,v3.length-2);old[3]=2;
        // Upgrade an encrypted v2 index with an interrupted replacement next to it.
        try(DataOutputStream catalog=new DataOutputStream(Files.newOutputStream(dir.toPath().resolve("catalog.iris")))){
            app.iris.core.security.Sealed.write(catalog,key,"iris/1/catalog",old);
        }
        Files.write(dir.toPath().resolve("pending-interrupted.part"),new byte[]{1});
        Catalog legacy=v.load();check(legacy.unknownGreeting.isEmpty() && legacy.messages.containsKey(msg.id));
        check(Arrays.equals(v.audio(legacy.messages.get(msg.id).audio),reply));
        legacy.unknownGreeting=g.id;v.commit(legacy);
        check(v.load().unknownGreeting.equals(g.id) && v.load().messages.containsKey(msg.id));
        old[3]=1;
        check(CatalogCodec.decode(Arrays.copyOf(old,old.length-4)).messages.containsKey(msg.id));
        old[3]=99;fails(()->CatalogCodec.decode(old));
        disk[disk.length-1]^=1;Files.write(dir.toPath().resolve(msg.audio+".iris"),disk);fails(()->v.audio(msg.audio));
        check(!c.expire(msg.date+9999999999L));c.keepDays=1;msg.protect=true;check(!c.expire(msg.date+86400000));
        msg.protect=false;check(c.expire(msg.date+86400000));check(c.inbox(null,true).size()==1);
        c.binDays=1;check(c.expire(msg.date+2*86400000));v.commit(c);check(v.load().messages.isEmpty());
        check(!Files.exists(dir.toPath().resolve(msg.audio+".iris")));check(v.audio(g.audio).length==clip.length);
        System.out.println("PASS  create / schedule / simulate / beep / PCM / save / reopen / contact / decode / export / delete");
    }
    public static void main(String[] args)throws Exception {
        schedules();calls();pcm();sampleIntegrity();physicalEligibility();
        TrialTest.main(args);RulesTest.main(args);
        Path root=Files.createTempDirectory("iris-test");
        try{demo(root);RunnerTest.test(root);}finally{
            try(java.util.stream.Stream<Path> files=Files.walk(root)){
                for(Path path:files.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(path);
            }
        }
        System.out.println("PASS  "+checks+" host assertions");
    }
}
