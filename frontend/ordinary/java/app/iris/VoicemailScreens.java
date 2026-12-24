package app.iris;

/** The ordinary app has no voicemail session, so there is only an explanation to show. */
final class VoicemailScreens {
    static void paused(Main m){}
    static void settings(Main m){
        m.sheet().setTitle("Phone access").setMessage("Iris can manage calls and store greetings and messages. This version cannot answer for you. Your carrier controls unanswered calls.")
            .setPositiveButton("Done",null).show();
    }
    static void opened(Main m){}
    static final int PERMISSIONS=88;
    /** Ordinary Iris never answers, so it shows no voicemail card and asks for nothing extra. */
    static void card(Main m){}
    static void automatic(Main m){}
    static String automaticState(Main m){return "";}
    static String[] permissions(Main m){return new String[0];}
    static void answered(Main m){m.render();}
    static void setUp(Main m){m.open(0);}
    static String setupNote(){return "Iris never answers automatically.";}
}
