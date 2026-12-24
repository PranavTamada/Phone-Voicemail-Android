package app.iris;

import android.content.*;
import android.os.SystemClock;
import android.provider.Settings;

/** Remembers that the owner approved a session, so the watcher may restart it. Cleared by Stop and by a reboot. */
final class KeepOn {
    private static SharedPreferences store(Context c){return c.getSharedPreferences("iris-voicemail-session",Context.MODE_PRIVATE);}
    private static int boot(Context c){return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,0);}
    private static ResumeToken saved(Context c){
        SharedPreferences p=store(c);
        return new ResumeToken(p.getString("digest",""),p.getInt("boot",0),p.getLong("approved",Long.MAX_VALUE));
    }
    /** When voicemail last went off, in time since boot, or MAX_VALUE while it is on. */
    static long offSince(Context c){
        SharedPreferences p=store(c);
        long at=p.getLong("off",0);
        return at<=0 || at>SystemClock.elapsedRealtime()?Long.MAX_VALUE:at;
    }
    static String why(Context c){return store(c).getString("why","");}
    static void off(Context c,long at,String why){
        SharedPreferences.Editor edit=store(c).edit();
        if(at==0)edit.remove("off").remove("why");else edit.putLong("off",at).putString("why",why);
        edit.commit();
    }
    static void approve(Context c,String token){
        ResumeToken fresh=ResumeToken.approve(token,boot(c),SystemClock.elapsedRealtime());
        if(fresh==null){stop(c);return;}
        store(c).edit().putString("digest",fresh.digest).putInt("boot",fresh.boot).putLong("approved",fresh.approved).commit();
    }
    static boolean accepts(Context c,String token){return saved(c).accepts(token,boot(c),SystemClock.elapsedRealtime());}
    /** The owner wants voicemail on, whether or not a session is running right now. */
    static boolean wanted(Context c){return saved(c).current(boot(c),SystemClock.elapsedRealtime());}
    /** On disk before anything else happens, because the process may end right after. */
    static void stop(Context c){store(c).edit().clear().commit();}
}
