# Verification 0.37

Built and tested on 24 and 25 December 2026. No phone was used. The emulator runs Android 15 with a simulated SIM.

## Phase 1, stability

* PC: every suite passes. See the final table below for the counts of the released build.
* Two real watchers on Android's own shell with a fake session: 12 kills, a second start and Stop. Never two sessions. Run it with tools/test-watchers-on-android.sh.
* First mixed run with real calls: 25 rounds, 7 messages, nothing lost.

Found and fixed on the way:

| Problem | Where it showed | Now |
| --- | --- | --- |
| A fault in voicemail or caller data stopped the call from being shown | PC test that fails on 0.36 | Call first, everything else guarded |
| One damaged recording blocked every backup | PC test that fails on 0.36 | Left out and counted |
| A kill lost the message being recorded | PC and emulator | Kept up to the last half second |
| Iris had no call screen after a kill in a call | Emulator | Screen returns with End and Mute |
| The page was not drawn again after Iris let go of it | PC test | Fixed before release |
| Dragging the circle in the first 1.3 seconds did nothing | Emulator | About half a second. Android gives a screen no touches while it slides in, so the call screen no longer slides |

Two effects belong to the emulator and not to Iris. Its modem ignores a second incoming call, so a small test phone account delivers that one. Its graphics sometimes stall for many seconds in every app at once. The test counts such a stall apart, and only when Android's own SystemUI froze at the same moment.

## Phase 2, built-in starter

The whole setup was done by hand-like taps on the emulator, with and without "Allow one tap": developer options, pairing with the code in the notification, start, Wi-Fi off, restart of the phone, one tap. Voicemail was on 2 to 4 seconds after the tap, both watchers were detached and the port was closed.

Not proven here: the emulator accepts every debugging key, so only a real phone can show the message for a lost pairing. PC tests imitate it.

| Problem | Now |
| --- | --- |
| Android ended the start command when Iris disconnected | Iris hears "started" only once the watcher runs on its own |
| The port of a pairing pop-up that was already closed was used | Every announced port is tried, the dead ones are skipped |
| "Voicemail is still off" disappeared after a minute | Has its own notification number |
| Android folded Iris's notices together and hid the code field | Each has its own group |
| The debugging port of the last start, still announced by Android, looked like a lost pairing | A port that nobody listens on is skipped. A phone that hangs up is asked twice |
