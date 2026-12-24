# Iris development

Iris is a Java Views phone app with an offline voicemail library. Read README.md and docs/architecture.md before changing ownership. The repository uses aapt2, javac, d8 and apksigner. Keep the Android application free of new framework dependencies.

## Local checks

* In PowerShell set JAVA_HOME to JDK 21 and ANDROID_HOME to an SDK containing platforms/android-37.0 and build-tools/36.0.0.
* Run `powershell -ExecutionPolicy Bypass -File .\test.ps1` for the host suites and `powershell -ExecutionPolicy Bypass -File .\build.ps1` for the signed debug APK. Run build.ps1 -Device before test-views.ps1 to check both variants in separate JVMs. See docs/development.md.
* Use uv for Python, e.g. `uv run --python 3.12 --with-requirements legacy/server/requirements.txt legacy/server/test_iris.py -v` for historical server regression tests.
* Review git status, diff and new files. Preserve unrelated work. Avoid device actions, call tests, publication or pushes without explicit authorization.

## Ownership

* Calls owns Telecom identity and lifecycle. Phone renders controls. CallOutputs owns Android endpoints. No second InCallService. An ordinary answer or reject wins over pending work.
* Main, Pages, StatusPage and Base own the existing dock, contacts, status and themed controls. Keep app.iris package access for related view helpers. Use the existing sheets, ripple, spacing, Aurora, GlassDock and IrisMotion. Ensure text wraps and interactive targets are at least 48 dp.
* domain owns models, rule selection and one-session transitions. core owns PCM and security primitives. Keep platform imports out of host-testable code. data owns the catalog, migration and authenticated files. features bind views to workers. Keep I/O and processing off the main thread. Never edit a published catalog snapshot.
* backend/ must not use frontend classes, Activity, Dialog, View or widgets; build.ps1 enforces it. Report to screens through small interfaces. Read the README in backend/ and frontend/ first.
* Keep backend/ordinary and frontend/ordinary free of protected audio permissions and code. The explicit build.ps1 -Device option also produces a separate app.iris.device test APK. Only that package links backend/device, backend/experimental and frontend/device. Keep all mocks, synthetic audio and virtual endpoints in tests. Never add a permission grant workflow or shell bridge. The only stored authorization is the KeepOn digest: it lets the two iris-watch.sh watchers restart a session the owner approved, until Stop or a reboot, and it never replaces the access check. The app never sends the watcher a command. Use docs/iris-5.2.md for the access boundary.
* A call comes before everything else. In Calls, run anything that is not needed to ring, answer, mute or end through Faults.guard. CallRescue is all that is left for a call that Telecom took away after a kill. Keep the microphone muted when voicemail had answered.
* Never claim voicemail is on outside SessionService. Its notification dies with the process.
* iris-watch.sh runs in Android's mksh, which hides file descriptors above 2 from programs. Hand a lock over with "9>&9" and test changes on Android with tools/test-watchers-on-android.sh, not only against the fake phone.
* Restarting instrumentation force-stops Iris. iris-watch.sh must have proof of an idle phone first. A dead "am instrument" process must never crash the dialer: do not call finish() without a live lender.
* Iris Device is a personal build for phones the owner and friends own. It may serve many calls in one session started from a PC, and may answer automatically when the owner turns that on. The ordinary app never answers for voicemail. See the 0.33 owner decision in docs/decisions.md.
* Fail closed on permission or route change, identity uncertainty, emergency, conference or capture contention. Never answer emergency, conference, VoIP, hidden or blocked callers automatically. Never redirect to a speaker, capture a room as a reply or record after takeover. A caller is recorded only after a greeting that says so and the beep. A microphone can create a greeting only outside calls. Keep the disclosure gate. Replies have no duration ceiling. Renew the one-call inactivity watchdog only on verified progress. Preserve the initial wait and configurable silence policy.
* Keep audio and identifying data private. No network uploads, logging names or numbers, embedded greetings, APKs, platform tools, signing material or private fixtures. Use synthetic audio and anonymous test identities. Require explicit export. Never silently purge to free space.
* New audio uses PcmFile authenticated PCM blocks, bounded buffers, long positions and atomic publication through Vault. Run the 32 MiB long-audio test in test.ps1. Preserve the older single-record reader, old backups and the Keystore alias.
* GreetingPreview permits explicit local media output outside calls. Inbox messages default to a headset or the earpiece. Only the owner's Speaker button may set PrivatePlayback.loud, never a fallback. Loudness changes samples during playback only, never a stored file, an export or a greeting. Keep private inbox routing and live telephony routing separate. Capabilities is a fresh diagnostic snapshot only. Validate every actual endpoint and permission again in its owning component.
* PhoneSetup is a skippable launcher guide. Preserve direct dial, share and active-call priority. Save progress and user preferences only. Use the existing Android role request and defer feature permissions until needed.
* Read docs/authorization-architecture.md before changing provider selection. Providers ranks only explicitly supplied adapters. Enforce current identity, exact operation, effective grants and media safety on each call. Keep API 37 processing reasons read-only and guarded. Carrier handlers and OEM phone features do not establish a native integration.
* Recheck the 30-minute and one-hour host tests under the 32 MiB heap limit. Test ordinary greeting preview and explicit export without a phone role or session. Keep handset evidence separate from Robolectric and test doubles.

* Keep PhoneChecks and PhoneSetup independent of developer settings and installed apps. Run expensive checks on LocalMail.IO. Never issue pairing prompts without a supported provider contract, automate security settings, collect debugging trust or identify financial apps. Treat copied evidence as display-only. Read docs/banking-compatibility.md and docs/reboot-recovery.md when changing these boundaries.

## Extending Iris

Add a host test for new policy and failure paths, implement the plain Java behavior, then adapt Android inputs and bind existing views. Keep old data readable and validate an upgrade and an interrupted write before changing the schema. Update the relevant docs, decisions, test matrix and readiness claims in the same change. Keep simulated results separate from device observations.
