package app.iris;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.telecom.TelecomManager;

/**
 * The one missed-call notification. Android hands it to the default phone app, which stops the
 * system from posting a second one.
 */
public final class MissedNotice extends BroadcastReceiver {
    static final int ID=95;
    @Override public void onReceive(Context context,Intent intent){
        if(!TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION.equals(intent.getAction()))return;
        show(context,intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT,0),
            intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER));
    }
    static void show(Context context,int count,String number){
        NotificationManager nm=context.getSystemService(NotificationManager.class);
        if(count<=0){nm.cancel(ID);return;}
        nm.createNotificationChannel(new NotificationChannel("missed","Missed calls",NotificationManager.IMPORTANCE_DEFAULT));
        SharedPreferences prefs=context.getSharedPreferences("iris",0);
        String dialable=PhoneBook.key(number).isEmpty()?"":number;
        String card=dialable.isEmpty()?"":PhoneBook.lookup(prefs,dialable);
        String who=dialable.isEmpty()?"Private number":prefs.getString("name"+card,dialable);
        Intent recents=Screens.main(context).setAction("app.iris.RECENTS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Notification.Builder note=new Notification.Builder(context,"missed").setSmallIcon(R.drawable.signal)
            .setContentTitle(count==1?"Missed call":count+" missed calls").setContentText(who)
            .setCategory(Notification.CATEGORY_MISSED_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(open(context,1,recents));
        if(!dialable.isEmpty()){
            // Call back fills the keypad. The owner still presses Call.
            Intent back=Screens.main(context).setAction(Intent.ACTION_DIAL).setData(Uri.fromParts("tel",dialable,null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            note.addAction(action("Call back",open(context,2,back)));
            note.addAction(action("Message",open(context,3,new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",dialable,null)))));
            if(prefs.getBoolean("replyEnabled",false)){
                Intent draft=Screens.main(context).setAction(MissedCalls.ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
                note.addAction(action("Draft",open(context,4,draft)));
            }
        }
        try{nm.notify(ID,note.build());}catch(SecurityException denied){/* Recents still lists the call. */}
    }
    /** The owner has seen recent calls, so Android's missed count starts again. */
    static void seen(Context context){
        context.getSystemService(NotificationManager.class).cancel(ID);
        try{context.getSystemService(TelecomManager.class).cancelMissedCallsNotification();}
        catch(SecurityException notDefault){/* Nothing to clear without the phone role. */}
    }
    private static PendingIntent open(Context context,int code,Intent intent){
        return PendingIntent.getActivity(context,9500+code,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static Notification.Action action(String label,PendingIntent intent){
        return new Notification.Action.Builder((android.graphics.drawable.Icon)null,label,intent).build();
    }
}
