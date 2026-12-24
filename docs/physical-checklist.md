# Physical acceptance checklist • Iris 0.33

All items below are pending. Begin with the [phone-only guide](device-compatibility.md). Only a separately approved Device test uses the [session steps](personal-voicemail.md). Record only the build, OS level, route class, timing, reason and pass or fail. Never send caller details, codes or private audio. Use another explicitly authorized session for every independent call. Never test emergency lines.

## Phone-only acceptance on realme RMX3750, Android 15, India

1. Keep Developer Options, USB and wireless debugging off. Use only a trusted copy of **build/Iris.apk** (version 0.33) for ordinary use. Compare its SHA-256 with the [verified release record](verification.md). Respect any Android installation block. Use an in-place update only for the matching package and signer. Do not remove the existing Device app to install ordinary Iris.
2. Follow the [launcher guide](device-compatibility.md). Skip the role initially if testing the library only. No pairing, external device or developer command is involved. Avoid financial apps entirely during these tests.
3. Open **Settings → Advanced → Phone diagnostics**. Select Check compatibility, then Review authorization requirements. Expect the SIM restriction and no active provider. Do not request a live call from a tester to check this.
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

## Added in 0.32 and still unchecked

Use ordinary Iris as the default phone app. Call a person who has agreed to help. Never test an emergency number.

- [ ] **Proximity.** Make an ordinary call on the earpiece. Cover the sensor: the screen turns off. Uncover it: the screen returns. Switch to speaker, then Bluetooth: covering the sensor leaves the screen on. End the call while covered: the screen works normally afterwards. An incoming call that is still ringing must not turn the screen off.
- [ ] **Both SIMs.** Set Android to ask for a SIM on every call and start a call from another app. Iris shows both SIMs. Call once with each and check the number the other person sees. Rotate the phone while the picker is open. Cancel once: the call ends. Confirm Android's default SIM setting has not changed.
- [ ] **Earpiece playback.** Disconnect every headset and open an inbox message. Play: sound comes only from the earpiece. Turn Speaker on: sound moves to the loudspeaker. Turn it off: the loudspeaker is silent at once. Connect a headset during playback: sound stays on the earpiece or stops. Let a call arrive during playback: playback stops. With Speaker off nothing may come from the loudspeaker. If the phone refuses the earpiece, Iris shows an error and plays nothing.
- [ ] **Existing library.** Update in place over 0.31. Earlier greetings, messages and rules still open. No damaged-message notice should appear for a healthy library.

## New in 0.33

- [ ] Answer and Decline from the notification, locked and unlocked.
- [ ] Exactly one missed call notification, with Call back and Message.
- [ ] Flip to silence. Speed dial. Recents filter, search and row actions.
- [ ] Phone accounts shows synced contacts and can hide an account.
- [ ] Settings at the phone's largest text size, rotated, in a light theme.

## Device session

Follow [personal voicemail](personal-voicemail.md). Call only someone who agreed to be recorded.

- [ ] Back up first. Update in place over 0.32 Device and confirm greetings, messages and rules still open.
- [ ] Start a session. The codes match, the PC reports ready, and the notice says Voicemail ready.
- [ ] Manual: send a call, hear the greeting and one beep on the caller's side, leave a reply, find it in the inbox. No words cut and no beep in the recording.
- [ ] Screen locked. Earpiece. Bluetooth. Each SIM. The room stays silent.
- [ ] Caller hangs up during the greeting, at the beep and during the reply.
- [ ] A second call during the greeting saves nothing. During a reply it saves "Incomplete" and the second call keeps ringing.
- [ ] Answer wins before pickup. Take over stops the recording before your microphone opens.
- [ ] Unplug, leave the screen off for several hours, then check Ready is still true and a call still works.
- [ ] Ten calls in a day. After a restart the notice does not claim ready.
- [ ] Stop from the PC and from the phone. Calls ring as usual afterwards.
