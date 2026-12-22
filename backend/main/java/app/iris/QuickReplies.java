package app.iris;

import android.content.SharedPreferences;

/** The texts offered by "Decline with SMS". The owner can reword each one. */
final class QuickReplies {
    private static final String[] USUAL={
        "I can’t talk now. I’ll call you back.",
        "I’m in a meeting. Please text me.",
        "I’m driving. I’ll call later."};
    static String[] list(SharedPreferences prefs){
        String[] replies=USUAL.clone();
        for(int i=0;i<replies.length;i++){
            String own=prefs.getString("quickReply"+i,"").trim();
            if(!own.isEmpty())replies[i]=own;
        }
        return replies;
    }
    /** An empty text brings the usual one back. */
    static void set(SharedPreferences prefs,int slot,String text){
        prefs.edit().putString("quickReply"+slot,text.trim()).apply();
    }
}
