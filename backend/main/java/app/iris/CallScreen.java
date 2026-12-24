package app.iris;

import android.os.CancellationSignal;

/** What call control may ask of the visible call screen. The screen itself lives in the frontend. */
interface CallScreen {
    void toast(String message);
    void finish();
    boolean isFinishing();
    void refresh();
    void audioChanged();
    void renameCaller(String key,String name);
    /** True while this screen is in front and has focus. */
    boolean ready();
    /** True while the owner can see this screen, also behind one of its own sheets. */
    boolean visible();
    void keepOn(boolean on);
    /** Explains why something is unavailable. The call keeps ringing. */
    void explain(String title,String message);
    /** Asks for the owner's biometric or screen lock. */
    CancellationSignal unlock(Runnable done,Runnable failed);
}
