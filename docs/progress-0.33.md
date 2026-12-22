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

None yet.
