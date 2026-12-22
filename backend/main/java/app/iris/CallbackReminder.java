package app.iris;
import android.app.*;
import android.content.*;
import android.net.Uri;
public class CallbackReminder extends BroadcastReceiver {
    static void cancel(Context m,String id){
        String n=PhoneBook.key(id);if(n.isEmpty())return;
        PendingIntent p=PendingIntent.getBroadcast(m,0,new Intent(m,CallbackReminder.class).setData(Uri.fromParts("tel",n,null)),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_NO_CREATE);
        if(p!=null)m.getSystemService(AlarmManager.class).cancel(p);
    }
    /** Returns the message to show. The caller asks for notification access first. */
    static String plan(Context m,String id,int choice){
        AlarmManager alarms=m.getSystemService(AlarmManager.class);
        PendingIntent target=PendingIntent.getBroadcast(m,0,new Intent(m,CallbackReminder.class).setData(Uri.fromParts("tel",PhoneBook.key(id),null)).putExtra("card",id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        alarms.cancel(target);
        if(choice==3)return "Reminder cancelled";
        long delay=new long[]{15,60,1440}[choice]*60000L;
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,System.currentTimeMillis()+delay,target);
        return "Reminder scheduled";
    }
    public void onReceive(Context ctx,Intent i){
        String id=i.getStringExtra("card");if(id==null)return;
        NotificationManager manager=ctx.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("callback","Callback reminders",3));
        PendingIntent open=PendingIntent.getActivity(ctx,0,Screens.main(ctx).setAction(Intent.ACTION_DIAL).setData(i.getData()),PendingIntent.FLAG_IMMUTABLE);
        try{manager.notify("return:"+Rules.hash(id),33,new Notification.Builder(ctx,"callback").setSmallIcon(R.drawable.signal)
            .setContentTitle("Call back "+ctx.getSharedPreferences("iris",0).getString("name"+id,id))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentText("Tap to open the keypad").setContentIntent(open).setAutoCancel(true).build());}catch(SecurityException ignored){}
    }
}
