package app.iris;

import android.telecom.Call;

/** Distribution builds never claim an incoming call for local voicemail. */
final class Voicemail extends MailControl {
    Voicemail(Calls calls){super(calls);}
    String label(Call call){return "";}
    void request(CallScreen screen,Call call,boolean explicitTap){
        LocalFailures.save(calls,app.iris.domain.Setup.Failure.AUTHORIZATION);
        screen.explain("Local voicemail unavailable",
            app.iris.domain.Providers.choose(true,false,false).reason+" The call will keep ringing.");
    }
    static void inspect(android.content.Context context,Capabilities snapshot){}
    static boolean testing(){return false;}
    static boolean device(){return false;}
    static boolean ready(){return false;}
}
