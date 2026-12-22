package app.iris.data;

import app.iris.domain.Catalog;
import static app.iris.domain.Catalog.*;
import java.time.*;
import java.util.*;
import java.io.*;

/** Versioned length-bounded binary records. Never deserialize Java objects from backups. */
public final class CatalogCodec {
    static final int VERSION=4;
    private static String date(LocalDate d){return d==null?"":d.toString();}
    private static LocalDate date(String s){return s.isEmpty()?null:LocalDate.parse(s);}
    private static int count(DataInputStream in) throws IOException {
        int n=in.readInt();if(n<0 || n>50000) throw new IOException();return n;
    }
    private static String id(DataInputStream in) throws IOException {
        String id=in.readUTF();
        if(!id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) throw new IOException();
        return id;
    }
    private static void strings(DataOutputStream out,Set<String> list) throws IOException {
        out.writeInt(list.size());for(String s:list) out.writeUTF(s);
    }
    private static Set<String> strings(DataInputStream in) throws IOException {
        Set<String> values=new TreeSet<>();
        for(int i=count(in);i>0;i--) values.add(in.readUTF());
        return values;
    }
    public static byte[] encode(Catalog c) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(VERSION);
        out.writeUTF(c.fallback);
        for(Priority p:c.order) out.writeUTF(p.name());
        out.writeInt(c.keepDays);out.writeInt(c.binDays);out.writeInt(c.timeout);out.writeInt(c.waitSeconds);
        out.writeBoolean(c.full);out.writeBoolean(c.declineToMail);out.writeBoolean(c.unknown);
        out.writeBoolean(c.spam);out.writeBoolean(c.calendar);
        out.writeInt(c.greetings.size());
        for(Greeting g:c.greetings.values()) {
            out.writeUTF(g.id);out.writeUTF(g.name);out.writeUTF(g.audio);out.writeUTF(g.legacy);
            out.writeLong(g.created);out.writeLong(g.modified);out.writeLong(g.duration);
            out.writeBoolean(g.enabled);out.writeBoolean(g.replies);out.writeBoolean(g.disclosed);
        }
        out.writeInt(c.groups.size());
        for(Map.Entry<String,Set<String>> g:c.groups.entrySet()) {out.writeUTF(g.getKey());strings(out,g.getValue());}
        out.writeInt(c.rules.size());
        for(Rule r:c.rules) {
            out.writeUTF(r.id);out.writeUTF(r.greeting);out.writeUTF(r.contact);out.writeUTF(r.group);out.writeUTF(r.sim);
            out.writeUTF(date(r.first));out.writeUTF(date(r.last));out.writeUTF(r.start.toString());out.writeUTF(r.end.toString());
            out.writeInt(r.days);out.writeBoolean(r.busy);out.writeLong(r.since);out.writeLong(r.until);
            out.writeInt(r.exceptions.size());for(LocalDate d:r.exceptions) out.writeUTF(d.toString());
        }
        out.writeInt(c.messages.size());
        for(Message m:c.messages.values()) {
            out.writeUTF(m.id);out.writeUTF(m.contact);out.writeUTF(m.audio);out.writeUTF(m.label);
            out.writeLong(m.date);out.writeLong(m.duration);out.writeLong(m.deleted);out.writeInt(m.keepDays);
            out.writeBoolean(m.read);out.writeBoolean(m.favorite);out.writeBoolean(m.pinned);out.writeBoolean(m.protect);
        }
        strings(out,c.migrated);out.writeUTF(c.unknownGreeting);
        out.writeInt(c.silenceSeconds);out.writeBoolean(c.voicemailEnabled);out.writeBoolean(c.recordReplies);
        return bytes.toByteArray();
    }
    public static Catalog decode(byte[] bytes) throws IOException {
        Catalog c=new Catalog();
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version=in.readInt();
            if(version<1 || version>VERSION) throw new IOException();
            c.fallback=in.readUTF();c.order.clear();
            for(Priority ignored:Priority.values()) {
                Priority p=Priority.valueOf(in.readUTF());if(c.order.contains(p)) throw new IOException();c.order.add(p);
            }
            c.keepDays=count(in);c.binDays=count(in);c.timeout=count(in);c.waitSeconds=count(in);
            if(c.waitSeconds<1 || c.waitSeconds>60) throw new IOException();
            c.full=in.readBoolean();c.declineToMail=in.readBoolean();c.unknown=in.readBoolean();
            c.spam=in.readBoolean();c.calendar=in.readBoolean();
            for(int i=count(in);i>0;i--) {
                Greeting g=new Greeting();
                g.id=id(in);g.name=in.readUTF();g.audio=id(in);g.legacy=in.readUTF();
                g.created=in.readLong();g.modified=in.readLong();g.duration=in.readLong();
                g.enabled=in.readBoolean();g.replies=in.readBoolean();g.disclosed=in.readBoolean();
                if(g.name.trim().isEmpty() || c.greetings.put(g.id,g)!=null) throw new IOException();
            }
            if(!c.fallback.isEmpty() && !c.greetings.containsKey(c.fallback)) throw new IOException();
            for(int i=count(in);i>0;i--) c.groups.put(in.readUTF(),strings(in));
            Set<String> rules=new HashSet<>();
            for(int i=count(in);i>0;i--) {
                Rule r=new Rule();r.id=id(in);r.greeting=id(in);r.contact=in.readUTF();r.group=in.readUTF();r.sim=in.readUTF();
                r.first=date(in.readUTF());r.last=date(in.readUTF());r.start=LocalTime.parse(in.readUTF());r.end=LocalTime.parse(in.readUTF());
                r.days=in.readInt();r.busy=in.readBoolean();r.since=in.readLong();r.until=in.readLong();
                for(int j=count(in);j>0;j--) r.exceptions.add(LocalDate.parse(in.readUTF()));
                if(r.days<1 || r.days>127 || !rules.add(r.id) || !c.greetings.containsKey(r.greeting)) throw new IOException();
                c.rules.add(r);
            }
            for(int i=count(in);i>0;i--) {
                Message m=new Message();
                m.id=id(in);m.contact=in.readUTF();m.audio=id(in);m.label=in.readUTF();
                m.date=in.readLong();m.duration=in.readLong();m.deleted=in.readLong();m.keepDays=in.readInt();
                m.read=in.readBoolean();m.favorite=in.readBoolean();m.pinned=in.readBoolean();m.protect=in.readBoolean();
                if(m.keepDays< -1 || c.messages.put(m.id,m)!=null) throw new IOException();
            }
            if(version>=2) c.migrated.addAll(strings(in));
            if(version>=3){
                c.unknownGreeting=in.readUTF();
                if(!c.unknownGreeting.isEmpty() && !c.greetings.containsKey(c.unknownGreeting))throw new IOException();
            }
            if(version>=4){
                c.silenceSeconds=in.readInt();if(c.silenceSeconds<0)throw new IOException();
                c.voicemailEnabled=in.readBoolean();c.recordReplies=in.readBoolean();
            }
            if(in.read()!=-1) throw new IOException();
            return c;
        } catch(RuntimeException e){throw new IOException("Invalid catalog",e);}
    }
}
