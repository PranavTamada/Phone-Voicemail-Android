package app.iris;

import android.content.Context;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;

/** Turns the screen off at the ear so a cheek cannot press End or Mute. Calls owns the only instance. */
final class Proximity {
    private final Calls calls;
    private PowerManager.WakeLock lock;

    Proximity(Calls calls) {
        this.calls = calls;
    }

    /** Only a dialing or connected call can be at the ear. Other states need a usable screen. */
    static boolean atEar(int state, CallOutputs.Option output) {
        boolean talking = state == Call.STATE_DIALING
            || state == Call.STATE_ACTIVE
            || state == Call.STATE_HOLDING;
        return talking && output != null && output.route == CallAudioState.ROUTE_EARPIECE;
    }

    /** Safe to call after any change. Reads the current call and confirmed output each time. */
    void update() {
        Call call = Calls.service == calls ? Calls.current : null;
        // Voicemail stops when its call screen turns off, so it must never share this lock.
        boolean voicemail = call != null && calls.voicemailOwns(call);
        if (call != null && !voicemail && atEar(call.getState(), calls.outputs.active)) {
            acquire();
            return;
        }
        // At the end of a call the phone may still touch the cheek. Wait until it moves away.
        // A new output or voicemail needs the screen immediately.
        boolean stillAtEar = call == null || !voicemail && call.getState() == Call.STATE_RINGING;
        release(stillAtEar ? PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY : 0);
    }

    void release(int flags) {
        if (lock != null && lock.isHeld()) lock.release(flags);
    }

    private void acquire() {
        if (lock == null) {
            PowerManager power = (PowerManager) calls.getSystemService(Context.POWER_SERVICE);
            int level = PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK;
            if (!power.isWakeLockLevelSupported(level)) return;
            lock = power.newWakeLock(level, "iris:call");
            lock.setReferenceCounted(false);
        }
        // No timeout: a call has no length limit, and Android drops the lock if this process dies.
        if (!lock.isHeld()) lock.acquire();
    }
}
