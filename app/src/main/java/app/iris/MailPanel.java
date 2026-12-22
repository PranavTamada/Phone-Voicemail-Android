package app.iris;

import android.view.View;
import android.widget.*;

/** Draws the progress of a call that voicemail is handling. */
final class MailPanel {
    static void draw(Phone phone,LinearLayout panel,MailControl.Progress progress){
        if(progress==null)return;
        TextView state=phone.center(progress.title(),17,phone.INK,true);
        state.setSingleLine(false);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        phone.put(panel,state,-2);
        if(progress.canTakeOver()){
            timer(phone,panel,progress);
            phone.put(panel,phone.button("Take over",progress::takeOver),48);
        }
        if(progress.canSave())phone.put(panel,phone.button("Save now",progress::saveNow),48);
    }
    private static void timer(Phone phone,LinearLayout panel,MailControl.Progress progress){
        TextView timer=phone.center("",16,phone.INK,false);
        phone.put(panel,timer,48);
        timer.post(new Runnable(){
            @Override public void run(){
                long elapsed=progress.elapsed();
                if(!timer.isAttachedToWindow() || elapsed<0)return;
                String text=phone.time(elapsed/1000);
                long total=progress.total();
                timer.setText(total>0?text+" / "+phone.time(total/1000):text);
                timer.postDelayed(this,250);
            }
        });
    }
}
