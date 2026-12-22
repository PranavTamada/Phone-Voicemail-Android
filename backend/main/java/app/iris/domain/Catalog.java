package app.iris.domain;

import java.time.*;
import java.util.*;

/** Mutable only inside a repository transaction. Publish a new instance after commit. */
public final class Catalog {
    public static String id() { return UUID.randomUUID().toString(); }
    public enum Priority {
        TEMPORARY("Temporary override"), TIMED_CONTACT("Scheduled contact"), CONTACT("Contact"),
        GROUP("Group"), SCHEDULE("Schedule or calendar"), DEFAULT("Default greeting");
        public final String label;
        Priority(String label) { this.label=label; }
    }
    public static final class Greeting {
        public String id=Catalog.id(), name="", audio="", legacy="";
        public long created=System.currentTimeMillis(), modified=created, duration;
        public boolean enabled=true, replies=true, disclosed;
        public boolean accepts() { return replies && disclosed; }
        public void replace(String file,long millis) {
            audio=file; duration=millis; modified=System.currentTimeMillis(); disclosed=false;
        }
    }
    public static final class Rule {
        public String id=Catalog.id(), greeting="", contact="", group="", sim="";
        public LocalDate first,last;
        public LocalTime start=LocalTime.MIDNIGHT,end=LocalTime.MIDNIGHT;
        public int days=127;
        public boolean busy;
        public long since,until;
        public final Set<LocalDate> exceptions=new TreeSet<>();
        public Priority priority() {
            if(until>0) return Priority.TEMPORARY;
            if(!contact.isEmpty()) return busy || first!=null || last!=null || !exceptions.isEmpty()
                || days!=127 || !start.equals(end) ? Priority.TIMED_CONTACT : Priority.CONTACT;
            return group.isEmpty()?Priority.SCHEDULE:Priority.GROUP;
        }
        public boolean active(ZonedDateTime at,boolean calendarBusy) {
            long now=at.toInstant().toEpochMilli();
            if(now<since || (until>0 && now>=until) || (busy && !calendarBusy)) return false;
            LocalDate anchor=at.toLocalDate();
            LocalTime time=at.toLocalTime();
            if(start.isBefore(end)) {
                if(time.isBefore(start) || !time.isBefore(end)) return false;
            } else if(start.isAfter(end)) {
                if(time.isBefore(end)) anchor=anchor.minusDays(1);
                else if(time.isBefore(start)) return false;
            }
            return (first==null || !anchor.isBefore(first)) && (last==null || !anchor.isAfter(last))
                && (days & (1<<(anchor.getDayOfWeek().getValue()-1)))!=0 && !exceptions.contains(anchor);
        }
    }
    public static final class Message {
        public String id=Catalog.id(), contact="", audio="", label="";
        public long date=System.currentTimeMillis(), duration, deleted;
        public int keepDays=-1;
        public boolean read,favorite,pinned,protect;
    }
    public String fallback="",unknownGreeting="";
    public final Map<String,Greeting> greetings=new LinkedHashMap<>();
    public final Map<String,Message> messages=new LinkedHashMap<>();
    public final Map<String,Set<String>> groups=new LinkedHashMap<>();
    public final List<Rule> rules=new ArrayList<>();
    public final List<Priority> order=new ArrayList<>(Arrays.asList(Priority.values()));
    public final Set<String> migrated=new HashSet<>();
    public int keepDays,binDays,timeout,waitSeconds=12;
    public int silenceSeconds=8;
    public boolean voicemailEnabled=true,recordReplies=true;
    public boolean full,declineToMail,unknown=true,spam=true,calendar;
    public List<Message> inbox(String contact,boolean trash) {
        List<Message> rows=new ArrayList<>();
        for(Message m:messages.values()) {
            // Old synthetic records remain encrypted for a non-destructive upgrade.
            if("Simulated reply".equals(m.label) || "Voice message · Test".equals(m.label))continue;
            if((m.deleted>0)!=trash) continue;
            if(contact==null || (!contact.isEmpty() && contact.equals(m.contact))) rows.add(m);
        }
        rows.sort(Comparator.comparing((Message m)->!m.pinned).thenComparing((Message m)->m.date,Comparator.reverseOrder()));
        return rows;
    }
    public boolean expire(long now) {
        boolean changed=false;
        Iterator<Message> it=messages.values().iterator();
        while(it.hasNext()) {
            Message m=it.next();
            if(m.protect) continue;
            int days=m.keepDays<0?keepDays:m.keepDays;
            if(m.deleted==0 && days>0 && now-m.date>=days*86400000L) {
                m.deleted=now; changed=true;
            } else if(m.deleted>0 && binDays>0 && now-m.deleted>=binDays*86400000L) {
                it.remove(); changed=true;
            }
        }
        return changed;
    }
    public Set<String> audio() {
        Set<String> ids=new TreeSet<>();
        for(Message m:messages.values()) ids.add(m.audio);
        for(Greeting g:greetings.values()) ids.add(g.audio);
        return ids;
    }
    public void removeGreeting(String id) {
        greetings.remove(id);
        rules.removeIf(r->id.equals(r.greeting));
        if(id.equals(fallback)) fallback="";
        if(id.equals(unknownGreeting)) unknownGreeting="";
    }
}
