package app.iris;

import android.content.*;

/** Opens frontend screens by name, so the backend never refers to their classes. */
final class Screens {
    /** The owner is looking at the main screens. A restart waits a little for them. */
    static volatile boolean front;
    static Intent main(Context context){return named(context,"app.iris.Main");}
    static Intent phone(Context context){return named(context,"app.iris.Phone");}
    private static Intent named(Context context,String screen){
        return new Intent().setClassName(context,screen);
    }
}
