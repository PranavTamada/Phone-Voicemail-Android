package app.iris;

import android.content.*;
import android.net.Uri;
import android.provider.BlockedNumberContract;
import android.telecom.*;
import android.telephony.*;
import app.iris.core.audio.Wave;
import app.iris.data.Vault;
import app.iris.domain.*;
import java.time.ZonedDateTime;
import java.util.*;

/** Immutable input captured from one ringing Telecom call on the main thread. */
final class CallPlan {
    static final class Unavailable extends Exception {
        Unavailable(String reason){super(reason);}
    }
    private static final int EXCLUDED=Call.Details.PROPERTY_CONFERENCE|Call.Details.PROPERTY_GENERIC_CONFERENCE|
        Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE|Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL|
        Call.Details.PROPERTY_IS_EXTERNAL_CALL|Call.Details.PROPERTY_RTT|Call.Details.PROPERTY_IS_ADHOC_CONFERENCE|
        Call.Details.PROPERTY_SELF_MANAGED|Call.Details.PROPERTY_VOIP_AUDIO_MODE|Call.Details.PROPERTY_IS_TRANSACTIONAL;
    final Call call;
    final PhoneAccountHandle account;
    final String session,number,sim,route,contact;
    final int endpoint;
    final boolean suspected;
    CallPlan(Calls service,Call c){
        call=c;session=Calls.session;
        account=c.getDetails().getAccountHandle();
        sim=Rules.hash(account.getComponentName().flattenToString()+"/"+account.getId());
        number=Calls.number(c);
        contact=service.callerId==null?"":service.callerId;
        suspected=service.warning!=null;
        endpoint=DeviceChecks.endpoint(service.outputs);
        route=DeviceChecks.output(service.outputs);
    }
    static boolean eligible(Call c){
        if(c==null || !Calls.top(c) || Calls.group(c) || !c.getConferenceableCalls().isEmpty())return false;
        Call.Details d=c.getDetails();
        Uri handle=d.getHandle();
        return d.getCallDirection()==Call.Details.DIRECTION_INCOMING &&
            d.getAccountHandle()!=null && d.getAccountHandle().getId()!=null &&
            d.getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED &&
            handle!=null && "tel".equals(handle.getScheme()) && Calls.number(c).matches("[+]?[0-9]{2,18}") &&
            d.getVideoState()==VideoProfile.STATE_AUDIO_ONLY && (d.getCallProperties()&EXCLUDED)==0 &&
            d.getCallerNumberVerificationStatus()!=Connection.VERIFICATION_STATUS_FAILED;
    }
    boolean sameCaller(Calls service){
        return Calls.service==service && service.active.size()==1 && service.active.contains(call)
            && Calls.current==call && session.equals(Calls.session) && eligible(call)
            && sameIdentity(service);
    }
    /** The same call with the same verified identity, even while another call is waiting. */
    boolean stillConnected(Calls service){
        return Calls.service==service && service.active.contains(call) && eligible(call) && sameIdentity(service)
            && endpoint!=0 && endpoint==DeviceChecks.endpoint(service.outputs) && route.equals(DeviceChecks.output(service.outputs));
    }
    private boolean sameIdentity(Calls service){
        return account.equals(call.getDetails().getAccountHandle()) && number.equals(Calls.number(call))
            && (Calls.current!=call || Objects.equals(contact,service.callerId==null?"":service.callerId));
    }
    boolean current(Calls service){
        return sameCaller(service) && endpoint!=0 && endpoint==DeviceChecks.endpoint(service.outputs) && route.equals(DeviceChecks.output(service.outputs));
    }
    Session.Choice resolve(Context context,Vault vault,DeviceChecks checks,boolean validate)throws Exception{
        TelecomManager tm=context.getSystemService(TelecomManager.class);
        PhoneAccount phone=tm.getPhoneAccount(account);
        if(phone==null || !phone.isEnabled() || !phone.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)
            || !tm.getCallCapablePhoneAccounts().contains(account))throw new Unavailable("The SIM could not be verified.");
        if(context.getSystemService(TelephonyManager.class).isEmergencyNumber(number) ||
            !BlockedNumberContract.canCurrentUserBlockNumbers(context) ||
            BlockedNumberContract.isBlocked(context,number))throw new Unavailable("This call is not eligible.");
        SharedPreferences prefs=context.getSharedPreferences("iris",0);
        Catalog library=vault.load();
        Resolver.Context who=new Resolver.Context();
        who.contact=contact;who.sim=sim;
        who.spam=suspected||prefs.getBoolean("spam:"+PhoneBook.key(number),false);
        String canonical=PhoneBook.identity(number);
        String match="";
        for(String id:prefs.getStringSet("people",Collections.emptySet())){
            if(!canonical.equals(PhoneBook.identity(id)))continue;
            if(!match.isEmpty())throw new Unavailable("More than one contact matches this number.");
            match=id;
        }
        if(!match.equals(contact))throw new Unavailable("Contact changed. Answer or decline normally.");
        ZonedDateTime now=ZonedDateTime.now();
        if(library.calendar)CalendarBusy.query(context,who,now,1);
        List<Resolver.Match> matches=Resolver.resolve(library,who,now);
        if(who.spam && !library.spam)throw new Unavailable("Suspected spam is excluded by settings");
        if(matches.isEmpty())throw new Unavailable(who.contact.isEmpty() && !library.unknown?
            "Unsaved caller voicemail is disabled":"No matching assignment. Set a default greeting.");
        Catalog.Greeting g=matches.get(0).greeting;
        String reason=matches.get(0).reason;
        if(!library.voicemailEnabled)throw new Unavailable("Voicemail is off");
        if(!Readiness.sound(vault,g)){
            g=library.greetings.get(library.fallback);
            reason="Default greeting · assignment audio unavailable";
            if(!Readiness.sound(vault,g))throw new Unavailable("Greeting audio missing or authentication failed");
        }
        if(g.accepts() && !library.recordReplies)throw new Unavailable("Reply recording is off");
        if(g.replies && !g.disclosed)throw new Unavailable("Confirm the recording notice or select greeting only.");
        Providers.Choice provider=Providers.choose(g.accepts(),true,validate,checks);
        if(provider.provider!=checks)throw new Unavailable(provider.reason);
        if(g.accepts() && !vault.roomForReply())throw new Unavailable("Storage is too low for a reply.");
        return new Session.Choice(g,contact.isEmpty()?number:contact,reason);
    }
}
