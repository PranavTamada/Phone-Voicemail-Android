package app.iris.domain;

import java.time.*;
import java.time.zone.ZoneOffsetTransition;
import java.util.*;
import static app.iris.domain.Catalog.*;

public final class Resolver {
    public static final class Context {
        public String contact="",sim="";
        public boolean blocked,spam;
        public Set<String> broken=Collections.emptySet();
        public final List<long[]> busy=new ArrayList<>();
        boolean busy(long instant) {
            for(long[] event:busy) if(instant>=event[0] && instant<event[1]) return true;
            return false;
        }
    }
    public static final class Match {
        public final Greeting greeting;
        public final String reason,id;
        Match(Greeting g,String reason,String id){greeting=g;this.reason=reason;this.id=id;}
    }
    public static List<Match> resolve(Catalog c,Context who,ZonedDateTime now) {
        List<Match> result=new ArrayList<>();
        if(who.blocked || (who.spam && !c.spam) || (who.contact.isEmpty() && !c.unknown)) return result;
        boolean busy=c.calendar && who.busy(now.toInstant().toEpochMilli());
        for(Priority p:c.order) {
            if(p==Priority.DEFAULT) {
                if(who.contact.isEmpty()){
                    Greeting unsaved=c.greetings.get(c.unknownGreeting);
                    if(usable(unsaved,who) && !unsaved.id.equals(c.fallback))
                        result.add(new Match(unsaved,"Unsaved caller","unknown"));
                }
                Greeting g=c.greetings.get(c.fallback);
                if(usable(g,who)) result.add(new Match(g,p.label,"default"));
                continue;
            }
            // Hidden IDs and ambiguous or deleted contacts can only hear the default or unsaved-caller greeting.
            if(who.contact.isEmpty()) continue;
            int position=0;
            for(Rule r:c.rules) {
                position++;
                if(r.priority()!=p || (!r.contact.isEmpty() && !r.contact.equals(who.contact))) continue;
                if(!r.group.isEmpty() && !c.groups.getOrDefault(r.group,Collections.emptySet()).contains(who.contact)) continue;
                if(!r.sim.isEmpty() && !r.sim.equals(who.sim)) continue;
                Greeting g=c.greetings.get(r.greeting);
                if(!r.active(now,busy))continue;
                if(result.isEmpty() && g!=null && g.enabled && who.broken.contains(g.audio)){
                    Greeting neutral=c.greetings.get(c.fallback);
                    if(usable(neutral,who))result.add(new Match(neutral,"Default greeting · assignment audio unavailable","default"));
                    return result;
                }
                if(usable(g,who))result.add(new Match(g,p.label+" · rule "+position,r.id));
            }
        }
        return result;
    }
    static boolean usable(Greeting g,Context who) {
        return g!=null && g.enabled && !g.audio.isEmpty() && !who.broken.contains(g.audio);
    }
    private static String winner(Catalog c,Context who,ZonedDateTime at) {
        List<Match> list=resolve(c,who,at);
        return list.isEmpty()?"":list.get(0).id;
    }
    /** Enumerate wall-clock boundaries, both offsets in a fold, and the jump itself. */
    public static ZonedDateTime next(Catalog c,Context who,ZonedDateTime at,int horizonDays) {
        ZoneId zone=at.getZone();
        Instant start=at.toInstant(),limit=at.plusDays(horizonDays).toInstant();
        String current=winner(c,who,at);
        TreeSet<Instant> edges=new TreeSet<>();
        for(Rule r:c.rules) {
            if(r.since>0) edges.add(Instant.ofEpochMilli(r.since));
            if(r.until>0) edges.add(Instant.ofEpochMilli(r.until));
        }
        for(long[] event:who.busy) for(long ms:event) edges.add(Instant.ofEpochMilli(ms));
        ZoneOffsetTransition jump=zone.getRules().nextTransition(start);
        while(jump!=null && jump.getInstant().isBefore(limit)) {
            edges.add(jump.getInstant());
            jump=zone.getRules().nextTransition(jump.getInstant());
        }
        Set<LocalTime> times=new HashSet<>();
        times.add(LocalTime.MIDNIGHT);
        for(Rule r:c.rules){times.add(r.start);times.add(r.end);}
        for(int i=0;i<=horizonDays;i++) {
            LocalDate date=at.toLocalDate().plusDays(i);
            for(LocalTime t:times) {
                LocalDateTime wall=date.atTime(t);
                for(ZoneOffset offset:zone.getRules().getValidOffsets(wall)) edges.add(wall.toInstant(offset));
            }
            Instant tomorrow=date.plusDays(1).atStartOfDay(zone).toInstant();
            while(!edges.isEmpty() && edges.first().isBefore(tomorrow)) {
                Instant edge=edges.pollFirst();
                if(!edge.isAfter(start) || edge.isAfter(limit)) continue;
                ZonedDateTime candidate=edge.atZone(zone);
                if(!current.equals(winner(c,who,candidate))) return candidate;
            }
        }
        return null;
    }
}
