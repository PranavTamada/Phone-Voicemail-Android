package app.iris;

/** Screens that only the Device build has. */
final class VoicemailScreens {
    static void settings(Main m){TestPanel.show(m);}
    static void paused(Main m){TestPanel.pause(m);}
    static void opened(Main m){
        UsbTrial running=UsbTrial.live;
        if(running!=null){
            // Only a session that still needs the owner interrupts them.
            if(running.session.stage==SessionPermit.Stage.APPROVAL || running.session.stage==SessionPermit.Stage.CHECKING)TestPanel.show(m);
        }else if(m.prefs.getBoolean("voicemailSessionUsed",false))SessionNotice.off(m);
    }
    /** Shown on the Voicemail page. Ready is claimed only after a live check. */
    static String state(Main m){
        return Voicemail.ready()?"Voicemail ready":"Voicemail off. Connect to the PC to start it.";
    }
}
