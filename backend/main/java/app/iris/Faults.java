package app.iris;

import android.content.*;
import android.os.Looper;

/**
 * Keeps a fault in voicemail, contacts, pictures or the library away from the call it happens in.
 * Only a fixed place name and the exception's class are kept. Neither says anything about a caller.
 */
final class Faults {
    interface Work {void run();}
    interface Question {boolean ask();}
    private static volatile Context app;
    private static boolean installed;
    static boolean guard(String where,Work work){
        try{work.run();return true;}
        catch(RuntimeException | LinkageError | OutOfMemoryError | StackOverflowError fault){note(where,fault);return false;}
    }
    static boolean ask(String where,boolean otherwise,Question question){
        try{return question.ask();}
        catch(RuntimeException | LinkageError | OutOfMemoryError | StackOverflowError fault){note(where,fault);return otherwise;}
    }
    /** A background thread that fails ends alone. Before this it took the phone app and the call screen with it. */
    static synchronized void install(Context context){
        if(app==null)app=context.getApplicationContext()==null?context:context.getApplicationContext();
        if(installed)return;
        installed=true;
        Thread.UncaughtExceptionHandler android=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,fault)->{
            if(thread!=Looper.getMainLooper().getThread()){
                note("background work",fault);
                return;
            }
            if(android!=null)android.uncaughtException(thread,fault);
        });
    }
    static void note(String where,Throwable fault){
        Context c=app;
        if(c==null)return;
        try{
            SharedPreferences p=c.getSharedPreferences("iris-faults",Context.MODE_PRIVATE);
            p.edit().putString("last",where+" · "+fault.getClass().getSimpleName()).putInt("count",p.getInt("count",0)+1).apply();
        }catch(RuntimeException unavailable){/* A note is never worth a second fault. */}
    }
    static String read(Context c){
        SharedPreferences p=c.getSharedPreferences("iris-faults",Context.MODE_PRIVATE);
        return p.getInt("count",0)==0?"None":p.getInt("count",0)+" · last in "+p.getString("last","");
    }
}
