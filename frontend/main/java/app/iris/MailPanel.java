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
        // Every row keeps its height while voicemail works, so Take over and End never move or change their meaning.
        TextView timer=phone.center("",24,phone.INK,true);timer.setTypeface(android.graphics.Typeface.MONOSPACE);
        phone.put(panel,timer,44);
        if(progress.elapsed()>=0)run(phone,timer,progress);
        TextView note=phone.center(progress.canSave()?"End saves the message.":"",14,phone.SUB,false);
        phone.put(panel,note,28);
        TextView take=phone.large("Take over",progress::takeOver);
        if(!progress.canTakeOver())take.setVisibility(View.INVISIBLE);
        phone.put(panel,take,60);
    }
    private static void run(Phone phone,TextView timer,MailControl.Progress progress){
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
