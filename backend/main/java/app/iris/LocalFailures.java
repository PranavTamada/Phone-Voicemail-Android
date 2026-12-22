package app.iris;

import android.content.*;
import app.iris.domain.Setup.Failure;
import java.time.Instant;

/** Remembers the last local check that failed. Fixed codes only. */
final class LocalFailures {
    static void save(Context context,Failure failure){
        Context app=context.getApplicationContext();
        long when=System.currentTimeMillis();
        MailStore.IO.execute(()->app.getSharedPreferences("iris-local-check",0).edit()
            .putString("stage",failure.name()).putLong("utc",when).apply());
    }
    static String last(Context context){
        SharedPreferences p=context.getSharedPreferences("iris-local-check",0);
        Failure last=Failure.restore(p.getString("stage",""));
        return last==Failure.NONE?last.description:Instant.ofEpochMilli(p.getLong("utc",0))+" · "+last.description;
    }
}
