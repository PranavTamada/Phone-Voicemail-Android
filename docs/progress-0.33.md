# Progress · Iris 0.33

Read this first when continuing the work. Branch: `iris-0.33`, started from `94a5f28` (0.32).

## Done

* Working tree was clean. `git fetch` found no commits on origin that are missing from 0.32, so nothing was merged.
* Owner decision recorded in [decisions](decisions.md). AGENTS.md updated for the Device build.
* 0.32 APKs kept as `build/Iris-0.32.apk` and `build/Iris-Device-0.32.apk` for Phase 1 and for the upgrade test.

* Baseline on this branch before any code change: engine 47, policy 45, runner 232, offline 204, lifecycle 594, noise 25, recovery 108, long audio and provider suites pass. Views 63 Device and 12 ordinary. Python 13 and 10.
* Phase 2: sources are in `backend/` and `frontend/`, the server is in `legacy/server`. build.ps1 compiles the backend alone first and rejects screen code. All host and view suites passed on the split.

## Next

* Phase 3: simplify greetings.

## Waiting for a phone test

No phone was connected when the work started. Phase 1 is described in [live results](live-results.md). These items depend on it:

* Everything in Phase 4 that touches live audio is unproven until test 3 passes.
* Automatic answer is not built before manual voicemail passes on a real call.

## Small decisions

| Question | Choice | Why |
| --- | --- | --- |
| Which build is used for Phase 1? | The saved 0.32 Device APK | Later builds must not change the baseline. |

## Problems

None yet.
