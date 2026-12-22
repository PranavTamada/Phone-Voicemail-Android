package app.iris;

import android.content.*;
import android.os.PersistableBundle;

/** Shows and copies the technical report. */
final class Diagnostics {
    static void copy(Main m,String report){
        if(!m.mail.resumed || !m.mail.lock.open || m.getSystemService(android.app.KeyguardManager.class).isDeviceLocked())return;
        try{
            ClipData item=ClipData.newPlainText("Iris audio",report);
            PersistableBundle privacy=new PersistableBundle();
            privacy.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            item.getDescription().setExtras(privacy);
            m.getSystemService(ClipboardManager.class).setPrimaryClip(item);
            m.toast("Diagnostics copied");
        }catch(RuntimeException unavailable){m.toast("Could not copy diagnostics");}
    }
    static void show(Main m){
        m.mail.run(()->Capabilities.inspect(m,m.mail).report(),report->{
            if(!m.mail.resumed || !m.mail.lock.open)return;
            m.sheet().setTitle("Advanced audio diagnostics").setMessage(report)
                .setNegativeButton("Refresh",(d,i)->show(m)).setNeutralButton("Copy Diagnostics",(d,i)->copy(m,report)).setPositiveButton("Done",null).show();
        },()->m.toast("Audio capabilities unavailable. Unlock Iris and try again."));
    }
}
