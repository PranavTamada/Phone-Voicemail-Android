package app.iris;

/** The ordinary app has no voicemail session, so there is only an explanation to show. */
final class VoicemailScreens {
    static void paused(Main m){}
    static void opened(Main m){}
    static String state(Main m){return "";}
    static void settings(Main m){
        m.sheet().setTitle("Phone access").setMessage("Iris can manage calls and store greetings and messages. This version cannot answer for you. Your carrier controls unanswered calls.")
            .setPositiveButton("Done",null).show();
    }
}
