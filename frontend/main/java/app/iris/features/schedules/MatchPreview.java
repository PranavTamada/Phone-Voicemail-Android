package app.iris;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.provider.*;
import android.widget.*;
import app.iris.domain.*;
import java.time.*;
import java.util.*;

final class MatchPreview {
    boolean calendarUnavailable;
    final LocalMail mail;
    final Main m;
    final Resolver.Context context=new Resolver.Context();
    MatchPreview(LocalMail mail){this.mail=mail;m=mail.m;}
    void show(String contact){
        context.contact=contact;
        LinearLayout panel=m.form();
        TextView caller=m.button(mail.person(contact),()->{});
        m.click(caller,()->{
            List<String> ids=mail.contacts();ids.add(0,"");
            List<String> labels=new ArrayList<>();for(String id:ids)labels.add(mail.person(id));
            mail.choose("Caller",labels,i->{context.contact=ids.get(i);caller.setText(labels.get(i));});
        });
        m.put(panel,caller,48);mail.rules.sim(panel,"",v->context.sim=v);
        LocalDateTime now=LocalDateTime.now();
        EditText date=mail.rules.input(panel,"Date",now.toLocalDate(),"YYYY-MM-DD");
        EditText time=mail.rules.input(panel,"Time",now.toLocalTime().withNano(0),"HH:mm");
        m.wrap(panel,"Assignments use "+ZoneId.systemDefault().getId()+" time.",14,m.SUB);
        AlertDialog d=m.sheet().setTitle("What will they hear?").setView(m.scroll(panel))
            .setNegativeButton("Cancel",null).setPositiveButton("Preview",null).show();
        d.getButton(-1).setOnClickListener(v->{
            try{
                LocalDateTime local=mail.rules.date(date).atTime(mail.rules.time(time));
                ZoneId zone=ZoneId.systemDefault();List<ZoneOffset> offsets=zone.getRules().getValidOffsets(local);
                if(offsets.isEmpty()){m.toast("That local time is skipped. Choose another time.");return;}
                d.dismiss();
                if(offsets.size()>1)mail.choose("Repeated hour",Arrays.asList(offsets.get(0).toString(),offsets.get(1).toString()),
                    i->resolve(ZonedDateTime.ofLocal(local,zone,offsets.get(i))));
                else resolve(local.atZone(zone));
            }catch(RuntimeException ex){m.toast("Enter a date and a 24-hour time");}
        });
    }
    void resolve(ZonedDateTime when){
        Catalog c=mail.data;
        m.toast("Checking assignments…");
        mail.run(()->{
            String id=context.contact;
            if(!id.isEmpty()){
                context.spam|=m.prefs.getBoolean("spam:"+PhoneBook.key(id),false);
                if(m.isDialer() && BlockedNumberContract.canCurrentUserBlockNumbers(m))
                    context.blocked|=BlockedNumberContract.isBlocked(m,id);
                if(!m.ids().contains(id))context.contact="";
            }
            if(c.calendar)try{CalendarBusy.query(m,context,when,367);}catch(RuntimeException denied){
                calendarUnavailable=true;context.busy.clear();
            }
            context.broken=new HashSet<>();
            for(Catalog.Greeting g:c.greetings.values())try{if(!mail.vault.verify(g.audio))context.broken.add(g.audio);}catch(Exception bad){context.broken.add(g.audio);}
            return Resolver.next(c,context,when,366);
        },next->{
            if(!mail.resumed || !mail.lock.open)return;
            if(mail.data!=c){m.toast("Assignments changed. Preview again.");return;}
            List<Resolver.Match> matches=Resolver.resolve(c,context,when);
            if(matches.isEmpty()){
                String issue=context.blocked?"Blocked caller · no voicemail":calendarUnavailable?"Calendar unavailable. Check permissions.":
                    context.broken.isEmpty()?"No eligible greeting. Check assignments or set a default greeting.":"Recording damaged or missing.";
                m.sheet().setTitle("No match").setMessage(issue+(next==null?"":"\nNext change · "+next.toLocalDateTime()))
                    .setNegativeButton("Close",null).setPositiveButton("Greetings",(d,i)->mail.greetings.show()).show();
                return;
            }
            Resolver.Match winner=matches.get(0);
            StringBuilder note=new StringBuilder(winner.reason).append("\n").append(mail.person(context.contact));
            note.append("\n").append(winner.greeting.accepts()?"Recording notice confirmed":winner.greeting.replies?"Review disclosure before sending":"Greeting only · replies disabled");
            if(calendarUnavailable)note.append("\nCalendar unavailable · busy rules skipped");
            if(!context.broken.isEmpty())note.append("\nMissing or damaged audio skipped");
            if(matches.size()>1)note.append("\n\nOther matching rules in priority order");
            for(int i=1;i<matches.size();i++){
                Resolver.Match other=matches.get(i);
                note.append("\n").append(other.reason).append(" · ").append(other.greeting.name);
            }
            note.append("\n\nNext change · ").append(next==null?"None within 366 days":next.toLocalDateTime().toString().replace('T',' '));
            m.sheet().setTitle(winner.greeting.name).setMessage(note.toString())
                .setNeutralButton("Listen",(d,i)->mail.playback.preview(winner.greeting.audio))
                .setPositiveButton("Done",null).show();
        },()->m.toast("Could not check caller or calendar. Review permissions."));
    }
}
