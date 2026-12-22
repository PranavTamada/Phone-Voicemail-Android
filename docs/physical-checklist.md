# Physical acceptance checklist • Iris 0.32

All items below are pending. Begin with the [phone-only guide](device-compatibility.md). Only a separately approved Device test uses the [Windows steps](iris-5.2.md). Record only the build, OS level, route class, timing, reason and pass or fail. Never send caller details, codes or private audio. Use another explicitly authorized session for every independent call. Never test emergency lines.

## Phone-only acceptance on realme RMX3750, Android 15, India

1. Keep Developer Options, USB and wireless debugging off. Use only a trusted copy of **build/Iris.apk** (version 0.32) for ordinary use. Compare its SHA-256 with the [verified release record](verification.md). Respect any Android installation block. Use an in-place update only for the matching package and signer. Do not remove the existing Device app to install ordinary Iris.
2. Follow the [launcher guide](device-compatibility.md). Skip the role initially if testing the library only. No pairing, external device or developer command is involved. Avoid financial apps entirely during these tests.
3. Open **Status → Settings → Phone diagnostics**. Select Check compatibility, then Review authorization requirements. Expect the SIM restriction and no active provider. Do not request a live call from a tester to check this.
4. Create or import a greeting safe for strangers, review disclosure and set the default. Run Check greeting. Select Test greeting playback, check the output and tap Play. Listen to the beginning and end. Check microphone denial still permits import and playback.
5. Inspect audio routes with Bluetooth connected and disconnected when an accessory is already available. Check Voicemail availability. Confirm the role, alerts, reply settings and free space. No private call content should be displayed.
6. Use Review last failure and Copy Diagnostics. Check the UTC time, app version, model, API and redaction. Ordinary Iris should report no temporary access. A missing Device cleanup result must stay unverified.
7. Reopen Iris after normal closure and after the next owner-initiated reboot. Confirm saved greetings, contact assignments and replies survive. Refresh the screen and verify no test session is restored. Record only anonymous pass or failure observations.

**End of the phone-only procedure.** The later Device sections are optional supervised laboratory work. The lack of a protected provider remains a blocker even after every local check passes.

## Ordinary app and local features

- [ ] On a clean test handset with no developer setup, open the ordinary app from the launcher. Check the six visible pages, the absence of an unsupported pairing step, Back, Skip, denial of optional permissions, resume midway, Done and Settings → Phone setup. Direct dial intents and incoming calls must bypass the guide.
- [ ] Check the phone role prompt only on request. Refuse the role and still import, play and explicitly export a greeting as a WAV. Confirm the warning, selected destination and original encrypted copy. Verify no protected grants or Developer Options requested.
- [ ] Check advanced diagnostics with and without a voice SIM. Copy and inspect the UTC, manufacturer, model, API, capability and reason. No owner, SIM, route names, phone numbers or credentials may appear. A carrier handler must never show as an integrated provider.
- [ ] On supported API 37 hardware observe a processing label only if Telecom exposes a processing call. No control, recording or authority may follow from it. Verify earlier OS versions do not access the new API.

- [ ] Keep the original app and signing identity. Verify the encrypted backup before an in-place update. Reopen existing messages, assignments, overnight and calendar rules, groups, per-SIM selections and unsaved-caller policy. Confirm earlier recordings still play.
- [ ] With no USB, Internet, developer setup or default role, record a short disclosed greeting, play the draft, save and reopen. Test pause, resume, seek to both ends and remaining time. Check a deliberately selected phone speaker, wired headset, earbuds, hearing device and multiple outputs separately. Stop on a route change, screen lock, loss of focus or incoming call.
- [ ] Record beyond 100 seconds. Check remaining capacity and warning, import, duplicate, rename, trim, replace and cancel a replacement. Verify the original remains after a failed save. Confirm Set as default, including re-review after audio edits.
- [ ] On an unsupported SIM path verify Send leaves the call ringing. Exercise Answer, Decline, outgoing calls, contacts, Recents and normal carrier voicemail. Confirm no ordinary conversation is stored.
- [ ] On a disposable test library, check a long local import, seeking, export, backup and restore to an empty library. Simulate limited resources only on a dedicated test device. Never clear the original phone or fill its disk.
- [ ] Restart and reboot between sessions. Confirm role and audio devices are queried again and a stale report never authorizes an attempt.

## New in 0.32

Use ordinary Iris as the default phone app. Call a person who has agreed to help. Never test an emergency number.

- [ ] **Proximity.** Make an ordinary call on the earpiece. Cover the sensor: the screen turns off. Uncover it: the screen returns. Switch to speaker, then Bluetooth: covering the sensor leaves the screen on. End the call while covered: the screen works normally afterwards. An incoming call that is still ringing must not turn the screen off.
- [ ] **Both SIMs.** Set Android to ask for a SIM on every call and start a call from another app. Iris shows both SIMs. Call once with each and check the number the other person sees. Rotate the phone while the picker is open. Cancel once: the call ends. Confirm Android's default SIM setting has not changed.
- [ ] **Earpiece playback.** Disconnect every headset and open an inbox message. Choose the earpiece: sound comes only from the earpiece. Check that the loudspeaker is not offered. Connect a headset during playback: sound stays on the earpiece or stops. Let a call arrive during playback: playback stops. Nothing may ever come from the loudspeaker. If the phone refuses the earpiece, Iris shows an error and plays nothing.
- [ ] **Existing library.** Update in place over 0.31. Earlier greetings, messages and rules still open. No damaged-message notice should appear for a healthy library.

## Device build without a call

- [ ] Back up the encrypted library. Confirm an in-place update from 0.30 or 0.31 Device with existing messages and greetings intact.
- [ ] Check APK digest, package app.iris.device, version code 32, registered instrumentation and idle handset report. Confirm ordinary dialer access and notifications. No setup command should grant permissions or change settings.
- [ ] Set a safe default greeting. Preview a saved contact, an unsaved number, an unassigned time and the intended SIM. Confirm private assignments cannot win for a different caller.
- [ ] Run local readiness, then the PC preflight. Verify a matching six-digit code, owner approval, stable unplug, probes and release. Expect DONE after this no-call check. No call should be armed.
- [ ] Copy the two protected reports. Check UTC stage and failure information. Confirm absence of numbers, codes, names, SIM identifiers, routes by name and audio.
- [ ] In independent sessions verify cancellation, expiry and replugging before any call. Confirm previous results cannot grant access. A missing final event stays unverified.
- [ ] Stop if the phone denies a scope, cleanup cannot be verified, a greeting is unavailable or the requested call output is missing.

## Consented test call only

- [ ] Run start for the intended route and mode. Wait for ARMED, never DONE. Allow only the intended tester to call. Check the same active session proceeds from ringing to a single Send action.
- [ ] Independently verify mute, private route, complete greeting, one tone and no local or room leakage. Stop on any leakage.
- [ ] Have the caller speak an agreed opening word immediately after the tone, pause naturally, then give a closing word. Check both words in the saved message, the absence of beep or greeting in the reply, and the timeline from beep completion to first verified frame.
- [ ] Verify one private notification, one encrypted message and the same message on the correct contact. Reopen after process restart.
- [ ] In separate trials test no speech, quiet speech, eight seconds of post-speech silence, a pause shorter than eight seconds, continuous speech beyond two minutes, Save now, and clean remote hangup with partial speech.
- [ ] Confirm Answer, Decline, a waiting call, rapid taps and cancellation never record an ordinary conversation. Test Take over separately during greeting and capture. Wait for the normal call controls, then verify two-way speech and absence of saved conversation audio.
- [ ] Separately check earpiece, wired, earbuds, Bluetooth headset or a call-capable watch and multiple connected devices. The actual endpoint must remain stable. A media-only device must never qualify.
- [ ] Test lock, background, competing recording, headset loss, route switching, incoming media playback, insufficient storage and lost authorization only under controlled conditions. A competing media stream must pause or the attempt must stop. No loudspeaker fallback.
- [ ] Check release after each outcome. After the call is idle, verify shutdown, prior mute behavior, route, inbox state and normal dialer operation. Do not retry if release or privacy is uncertain.

## Lifecycle and transport changes

- [ ] On a dedicated test phone check process loss, restart, reboot, natural idle, battery saver and an authorized OS update. Confirm setup progress, assignments, encrypted messages and preferences. Recheck Android role, grants and routes. An old report cannot authorize a call.
- [ ] Separately qualify VoLTE and Wi-Fi calling where available. Observe a network handover only in a controlled session. Stop on a change in identity, authorization, selected endpoint, mute, verified source or progress. Have the caller independently check actual delivery and privacy.
- [ ] Switch between two Bluetooth endpoints of the same displayed name. Verify a replaced endpoint or a pending route cannot reuse an earlier call plan. Check simultaneous calls, call waiting and conference exclusions using consenting participants. Never test emergency numbers.

## Longer trials

- [ ] Use separate consented tests for 90 seconds, 2, 5, 15, 30 and 60 minutes or longer. Check timestamps, initial and final words, waveform, elapsed duration, far seek, export, backup and restart. Compare app memory during short and long recordings.
- [ ] Compare automatic and extended pauses, a custom timeout, and until disconnect including a delayed start. Confirm no empty reply. Check a consenting caller disconnecting during a read. Use Stop voicemail separately from Save now.
- [ ] Repeat under both SIMs and with earpiece, call-capable wired devices, Bluetooth headsets, earbuds, compatible watches and multiple paired devices. Record the actual route class and any changes. Test music and video playing beforehand, route loss, rotation, background, lock, simultaneous calls, battery pressure, low memory and safe storage reserve. Stop if privacy is uncertain.
