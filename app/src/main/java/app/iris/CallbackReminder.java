package app.iris;
import android.app.*;
import android.content.*;
import android.net.Uri;
public class CallbackReminder extends BroadcastReceiver {
    static void cancel(Context m,String id){
        String n=Directory.key(id);if(n.isEmpty())return;
        PendingIntent p=PendingIntent.getBroadcast(m,0,new Intent(m,CallbackReminder.class).setData(Uri.fromParts("tel",n,null)),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_NO_CREATE);
        if(p!=null)m.getSystemService(AlarmManager.class).cancel(p);
    }
    static void plan(Main m,String id,int choice){
        if(choice<3&&android.os.Build.VERSION.SDK_INT>=33&&!m.directory.permission("android.permission.POST_NOTIFICATIONS",82))return;
        AlarmManager alarms=m.getSystemService(AlarmManager.class);
        PendingIntent target=PendingIntent.getBroadcast(m,0,new Intent(m,CallbackReminder.class).setData(Uri.fromParts("tel",Directory.key(id),null)).putExtra("card",id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        alarms.cancel(target);
        if(choice==3){m.toast("Reminder cancelled");return;}
        long delay=new long[]{15,60,1440}[choice]*60000L;
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,System.currentTimeMillis()+delay,target);
        m.toast("Reminder scheduled");
    }
    public void onReceive(Context ctx,Intent i){
        String id=i.getStringExtra("card");if(id==null)return;
        NotificationManager manager=ctx.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("callback","Callback reminders",3));
        PendingIntent open=PendingIntent.getActivity(ctx,0,new Intent(ctx,Main.class).setAction(Intent.ACTION_DIAL).setData(i.getData()),PendingIntent.FLAG_IMMUTABLE);
        try{manager.notify("return:"+Rules.hash(id),33,new Notification.Builder(ctx,"callback").setSmallIcon(R.drawable.signal)
            .setContentTitle("Call back "+ctx.getSharedPreferences("iris",0).getString("name"+id,id))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentText("Tap to open the keypad").setContentIntent(open).setAutoCancel(true).build());}catch(SecurityException ignored){}
    }
}
