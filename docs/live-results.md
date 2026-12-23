# Live results

Only things a person observed on a real phone belong here. No names, numbers or audio.

## 23 December 2026, 0.34 Device on the realme RMX3750, Android 15

Reported by the owner, with the phone's crash and exit records kept off Git.

* **Manual voicemail worked on live calls. Automatic voicemail worked on live calls.**
* Iris crashed once at 08:31. `UsbTrial.onStart` called `finish()`, Android tried to disconnect UiAutomation and threw `DeadObjectException`, because the `am instrument` process had already died.
* The phone killed Iris during live sessions at 07:30, 11:54, 12:47 and 15:50. Android recorded `o-kill(2)` with importance 125.
* Swiping Iris away also ends the session.

0.35 was written against these results.

## 24 December 2026, 0.35 and 0.36 Device on the same phone, no calls

Read over ADB while the owner slept. No test call was made, and the test recorded and played nothing.

* 0.35 replaced 0.34 with `install -r` at about 02:00 and voicemail became ready.
* Three times Iris was removed from recents and left for three minutes, with the screen on. The same Iris process stayed alive and voicemail stayed ready. **The watcher had nothing to restart, so its restart is not proven on this phone.** The screen was not turned off, because that would have locked the phone.
* 0.36 replaced it at 04:35 and became ready. With Iris removed from recents and the screen off, it was still ready 12 minutes later, on USB power. Again nothing had to restart.
* The circle, real call audio and message playback were not checked on the phone.

See [test on return](test-on-return.md).

## Planned 0.32 tests, replaced by the results above

| Test | Build | Phone | Route | Timing | Outcome | Failure reason |
| --- | --- | --- | --- | --- | --- | --- |
| 1. No-call check | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |
| 2. Greeting-only call | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |
| 3. Greeting, beep and reply | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |


## How to run Phase 1

Before the first install, open Iris Device and make a backup: Status → Settings → Voicemail controls → Storage and privacy. Installing is an in-place update. Nothing is uninstalled or cleared.

1. Connect the phone by USB, unlock it and end all calls. Close other phones and emulators in ADB. The 0.32 test kit is in `build/phase1`. Run these one at a time from the repository folder. `install` asks you to type INSTALL.

```powershell
uv run --python 3.12 build/phase1/iris_trial.py check
```

```powershell
uv run --python 3.12 build/phase1/iris_trial.py doctor
```

```powershell
uv run --python 3.12 build/phase1/iris_trial.py install
```

2. Make Iris Device the default phone app. Connect the Bluetooth headset you want to test.
3. In Voicemail → Greetings record a short greeting that says the caller will be recorded after the beep. Confirm the disclosure and set it as default.
4. **Test 1.** Run `uv run --python 3.12 build/phase1/iris_trial.py preflight` and type CHECK. Compare the code on the phone, approve, and unplug when the phone says so. Result to report: passed, or the exact sentence shown.
5. **Test 2.** Run `uv run --python 3.12 build/phase1/iris_trial.py start --route bluetooth --greeting-only` and type ONE TRIAL. When the phone says it is ready, a friend who agreed to be recorded calls. Tap Send to voicemail once. Ask the friend: Did you hear the whole greeting? Were the first and last words complete? Was there noise or echo? Did your phone make any sound in the room?
6. **Test 3.** The same command without `--greeting-only`. The friend waits for the beep and says an agreed first and last word, then hangs up. Listen to the saved message and check both words, and that the greeting and beep are not in it.
7. After each test use Copy Diagnostics. Reconnect USB only after the phone says the session has ended.
