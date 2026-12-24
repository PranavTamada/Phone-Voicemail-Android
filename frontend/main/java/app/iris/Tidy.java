package app.iris;

import android.os.*;

/**
 * Gives memory back after a screen has closed. Pictures of a closed screen stay in memory until Java cleans up, and
 * an app without screens hardly ever does. Swiped out of the recents, Iris kept 200 MB that way. Phones close big
 * apps first.
 */
final class Tidy {
    static final long AFTER=5000,DURING_CALL=60000;
    static int runs;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final Runnable CLEAN=Tidy::clean;
    private Tidy(){}
    /** Several closed screens in a row need one cleaning. */
    static void later(){after(AFTER);}
    private static void after(long wait){MAIN.removeCallbacks(CLEAN);MAIN.postDelayed(CLEAN,wait);}
    private static void clean(){
        if(Calls.current!=null){after(DURING_CALL);return;}
        runs++;
        new Thread(()->Runtime.getRuntime().gc(),"IrisTidy").start();
    }
}
