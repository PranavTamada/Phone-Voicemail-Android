package app.iris;

/** Screens that only the Device build has. */
final class VoicemailScreens {
    static void settings(Main m){TestPanel.show(m);}
    static void paused(Main m){TestPanel.pause(m);}
    static void opened(Main m){
        if(UsbTrial.live!=null)TestPanel.show(m);
    }
}
