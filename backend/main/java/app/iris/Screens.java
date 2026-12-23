package app.iris;

import android.content.*;

/** Opens frontend screens by name, so the backend never refers to their classes. */
final class Screens {
    /** The owner is looking at the main screens. A restart waits a little for them. */
    static volatile boolean front;
    /** The owner went from Iris to a file picker, a share sheet or another app's screen and may come back with an answer. */
    static boolean away(Context context){
        for(android.app.ActivityManager.AppTask task:context.getSystemService(android.app.ActivityManager.class).getAppTasks()){
            android.app.TaskInfo info=task.getTaskInfo();
            if(info!=null && info.topActivity!=null && !context.getPackageName().equals(info.topActivity.getPackageName()))return true;
        }
        return false;
    }
    static Intent main(Context context){return named(context,"app.iris.Main");}
    static Intent phone(Context context){return named(context,"app.iris.Phone");}
    private static Intent named(Context context,String screen){
        return new Intent().setClassName(context,screen);
    }
}
