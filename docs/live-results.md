# Live results

Only things a person observed on a real phone belong here. No names, numbers or audio.

| Test | Build | Phone | Route | Timing | Outcome | Failure reason |
| --- | --- | --- | --- | --- | --- | --- |
| 1. No-call check | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |
| 2. Greeting-only call | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |
| 3. Greeting, beep and reply | 0.32 Device | realme RMX3750, Android 15 | | | **Not run yet** | |

**Do not install 0.33 until these three tests are finished.** Android will not go back from 0.33 to 0.32 without uninstalling Iris Device, which deletes its data.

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
