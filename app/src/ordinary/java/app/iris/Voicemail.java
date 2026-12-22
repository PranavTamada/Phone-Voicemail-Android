package app.iris;

import android.telecom.Call;

/** Distribution builds never claim an incoming call for local voicemail. */
final class Voicemail extends MailControl {
    Voicemail(Calls calls){super(calls);}
    String label(Call call){return "Send to voicemail · Unavailable";}
    void request(Phone phone,Call call,boolean explicitTap){
        PhoneChecks.failed(phone,app.iris.domain.Setup.Failure.AUTHORIZATION);
        phone.sheet().setTitle("Local voicemail unavailable")
            .setMessage(app.iris.domain.Providers.choose(true,false,false).reason+" The call will keep ringing.")
            .setPositiveButton("Back to call",null).show();
    }
    static void inspect(android.content.Context context,Capabilities snapshot){}
    static void paused(Main m){}
    static void opened(Main m){}
    static boolean testing(){return false;}
    static boolean device(){return false;}
    static void settings(Main m){
        m.sheet().setTitle("Phone access").setMessage("Iris can manage calls and store greetings and messages. This version cannot answer for you. Your carrier controls unanswered calls.")
            .setPositiveButton("Done",null).show();
    }
}
