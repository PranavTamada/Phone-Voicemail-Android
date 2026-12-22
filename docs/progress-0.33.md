# Progress · Iris 0.33

Read this first when continuing the work. Branch: `iris-0.33`, started from `94a5f28` (0.32).

## Done

* Working tree was clean. `git fetch` found no commits on origin that are missing from 0.32, so nothing was merged.
* Owner decision recorded in [decisions](decisions.md). AGENTS.md updated for the Device build.
* 0.32 APKs kept as `build/Iris-0.32.apk` and `build/Iris-Device-0.32.apk` for Phase 1 and for the upgrade test.

* Baseline on this branch before any code change: engine 47, policy 45, runner 232, offline 204, lifecycle 594, noise 25, recovery 108, long audio and provider suites pass. Views 63 Device and 12 ordinary. Python 13 and 10.
* Phase 3: greetings are simpler. One name, "Default greeting", and shorter menus.
* Phase 2: sources are in `backend/` and `frontend/`, the server is in `legacy/server`. build.ps1 compiles the backend alone first and rejects screen code. All host and view suites passed on the split.

* Phase 4, the part that needs no phone: one session serves many calls, a fresh permit per call, screen off and locked, second call saved as Incomplete, status line and notification, button hidden unless ready, [start-voicemail.ps1](../start-voicemail.ps1), [personal voicemail](personal-voicemail.md).

* Phase 5: back and forward 10 seconds, Call and Text from the open message, "New" on unplayed rows, "Incomplete" for cut-off replies. Speed was already remembered, and export already asks first.
* Transcripts: **skipped**. Android's on-device recognizer is a separate app. Whether it takes our audio, works without Internet and leaves no plain copy can only be established on the phone, so nothing was built on an assumption.

* Phase 6: see [feature comparison](google-phone-parity.md) and [dialer notes](dialer-notes.md).

* Phase 7: see [UI audit](ui-audit.md). Back, rotation, sheets, contrast and TalkBack were not re-examined.

## Next

* Version 0.33, final checks, then the report.
* Automatic answer (Phase 4 item 6), after manual voicemail passes on a real call.

## Waiting for a phone test

No phone was connected when the work started. Phase 1 is described in [live results](live-results.md). These items depend on it:

* Everything in Phase 4 that touches live audio is unproven until test 3 passes.
* Session lifetime: unplugged, screen off, Doze, realme battery management, several hours, app swiped from recents.
* Whether the screen-off and locked checks are enough on the handset.
* Greeting delay and clipped words. Earpiece and Bluetooth. Both SIMs. Second call.
* Automatic answer is not built before manual voicemail passes on a real call.

## Small decisions

| Question | Choice | Why |
| --- | --- | --- |
| Which build is used for Phase 1? | The saved 0.32 Device APK | Later builds must not change the baseline. |
| Notice after a restart? | None until the app is opened or a call rings | No boot receiver. An absent notice claims nothing. |
| How long may a ready notice outlive a dead session? | Three minutes | It expires unless the session renews it. |
| Second call during the greeting? | Save nothing | The caller may not have heard the whole disclosure. |
| Old PC tool `tools/iris_trial.py`? | Removed | Its one-call arguments are refused by the new build. It stays in Git history. |

## Problems

### Fixed: the first 0.33 Device build could not keep a session

`UsbTrial` asked `UiAutomation.getServiceInfo()` whether the connection was alive. We open UiAutomation without accessibility, so Android never marks it connected and that call always throws. Every session would have ended just after Ready. Found by the owner in review. Fixed, with a build check against the call.

The tests missed it twice over. They replaced the check with `link=()->true`, and Robolectric replaces both the connected-state check and `Instrumentation.getUiAutomation()`. The new tests switch those replacements off and run Android's own class.

The same review found that a refused permission probe ended only that call's permit and left the session Ready. It now ends the session and the call keeps ringing.

### Only a phone can prove

The PC tests stand in for each of these. None is known to work in 0.33.

* The `am instrument -w` process survives unplugging. It holds the connection that lends permissions. If it dies, **the notice can still say Voicemail ready until the next call**, whose probe then fails, leaves the phone ringing and ends the session.
* Android lends and takes back both permissions for many calls in one process, and the audio service honours them. It may cache its own permission answers.
* Telecom answers, confirms mute and reports the chosen endpoint. The call's audio mode and communication device match it.
* The telephony output accepts the greeting and beep, and the caller hears them with no words cut.
* `VOICE_DOWNLINK` delivers the caller and is not silenced with the screen off or locked. 0.32 required the screen on.
* No other recording on the phone trips the "microphone busy" check.
* The Keystore keeps up with encryption during a reply, and works with the screen locked.
* The "Voicemail ready" notice through deep sleep. Android removes it after three minutes unless the session refreshes it, and a sleeping processor may not, so it can disappear while the session is still alive.
* Battery management on the realme leaves the session running for hours.

### Fixed: the first handset start failed with no useful message

Observed on the realme RMX3750 (API 35) with 0.33 installed as the phone app. The session ended 6 ms after it started with `READ_PHONE_NUMBERS missing`. The phone-app role does not grant that permission and Phone setup does not ask for it. **Allow phone and audio** on the Voicemail session sheet grants it.

The PC script now names a missing phone permission before it launches anything, and no longer treats one unanswered status check as a refused session. Both have fake-adb tests. The app is unchanged.

Device observation on the same phone after granting the permission: the session reached Ready, showed the Voicemail ready notice and stayed ready with the screen off while on USB. No call was made. No greeting exists yet.

Still open in the app:

* Phone setup does not request `READ_PHONE_NUMBERS`.
* A session sheet opened before Ready keeps the screen on until it is closed.
