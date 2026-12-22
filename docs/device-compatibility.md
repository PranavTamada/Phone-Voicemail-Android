# Using Iris 0.32 on different devices

| Feature | What to expect |
| --- | --- |
| Ordinary Iris, Android 10 or newer | Local greeting creation, assignment, review and encrypted library work without a computer or developer settings. Select Iris as phone app for ordinary Telecom calling. Android restricts live local SIM voicemail. |
| Iris Device, Android 14 or newer | Separate test package and private data. One approved trial needs a developer computer, working Android instrumentation and both appropriate system scopes. Verification can fail at any stage. |
| realme RMX3750, Android 15, MT6833 | The owner reported a 0.28 no-call pass with Bluetooth and a historical 5.1 call. No specific chipset, model, free-space amount or route is assumed. No physical 0.31 or 0.32 results are available. |
| Preview and inbox | For a greeting, select a media output before Play. An explicitly selected phone speaker is allowed outside calls. A Bluetooth media endpoint may work while its call profile is unavailable. Inbox audio requires one private endpoint. |
| Live audio | The chosen earpiece, wired or Bluetooth call endpoint must match Telecom and the active communication device. A paired watch or headset may support media only. A second candidate never proves the route. Live greeting audio must go to telephony TX and replies must come from VOICE_DOWNLINK. No physical speaker or microphone substitution. |

## First launch without a computer

Use the ordinary Iris APK. Developer Options, USB, a second app and an Internet connection are unnecessary for these steps. Iris will not change any phone settings automatically.

1. **Welcome to Iris** explains the library and SIM limits. Use Next to continue or Skip setup to dismiss the guide.
2. **Set as default phone** offers Android's role chooser for ordinary calls. Skip this to keep the current phone app and use only local features.
3. **Call permissions** offers missing outgoing-call and notification permissions when relevant. Recording a local greeting asks separately for microphone access. File import and preview work without that permission.
4. **Device compatibility** checks this device without making a call. Choose Review authorization requirements for the reason pairing is unavailable. Open Phone diagnostics for a timestamped report. There is no additional supported pairing step to perform. Refresh after a system, network or accessory change. Review the model and build information before sharing a copy.
5. **Personalized greeting** offers recording or import, preview, disclosure and a default greeting. A user can keep personal greetings for contacts without using them as the default.
   Open **Voicemail preferences** on this page to review reply policy, silence, speech wait and privacy. Automatic answer is unavailable. Only Device offers supervised manual Send.
6. **Your setup summary** distinguishes the library from call audio. Tap Done. Launching again will not repeat a completed or skipped guide. An unfinished guide continues at its stored page. Return via Status → Settings → Phone setup.

Without a qualifying provider the app cannot use a SIM call for local voicemail. See [eligibility](standalone-authorization.md) and [manufacturer options](manufacturer-matrix.md).

## Phone diagnostics

Open **Status → Settings → Phone diagnostics** while idle and unlocked. This secure, scrollable screen requires no command, separate app or setup code. It can be opened without a default phone role. None of these operations starts a SIM call or recording.

| Action | Expected result |
| --- | --- |
| Check compatibility | Read current phone role, voice service where visible, greeting, storage, alerts, routes and SIM limitations. |
| Check greeting | Verify the actual encrypted default file and review disclosure and recording settings. Choose Greetings to add, repair or select a default greeting. |
| Test greeting playback | Open the default in the local preview. Confirm the chosen output and press Play. Pause, seek and close when finished. This is an outside-call playback test. |
| Inspect audio routes | See output classes separately for media and communications. A headset may support media only. No route is changed. |
| Review authorization requirements | Read why debugging is unnecessary for ordinary use and why pairing does not confer protected call audio. |
| Voicemail availability | Review the fresh provider and configuration result. Android's role chooser or the relevant library action can be opened explicitly when offered. |
| Review last failure | See the last recorded local failure and, on Device, historical trial failure and cleanup evidence. Unverified cleanup must never be interpreted as a pass. |
| Advanced audio diagnostics or Copy Diagnostics | Check the software version, model, API, role, current permissions, recording policy, audio candidates, provider and UTC time. Copying is explicit. Review the report before sharing. |

If the phone changes, see [recovery](reboot-recovery.md). Keep debugging off on a [banking phone](banking-compatibility.md). There is no bank or Play Integrity test in Iris.

## On-device setup

1. Back up the existing library. Install the matching package in place. Keep both app data and the signing identity. The ordinary and Device sandboxes are separate.
2. Open **Voicemail → Greetings → New greeting**. Record outside calls or import local audio. Choose **Play greeting** on a saved clip, check Output, then tap Play. Verify pause, resume and seek. If Android does not select the requested route, choose the output in Android media controls and retry.
3. Choose **Export greeting as WAV** for a separate, unencrypted local copy. Use **Set as default** on a recording safe for strangers. For personal messages open **Assign or schedule**. The initial order is temporary override, scheduled contact, contact, group, schedule or calendar, then default greeting. Check **What will they hear?** with the intended contact, SIM and time. Confirm the recording notice and consent before enabling replies.
4. In **Status → Settings → Voicemail controls**, check reply policy, storage and privacy, notifications and device compatibility. Advanced audio diagnostics rechecks role, device routes, minimum input/output bytes, free heap, disk and permissions. Its copied text excludes caller data and media device names. The status describes a snapshot and must be checked again after reboot or hardware changes.
5. On an ordinary installation, use normal Answer or Decline. Unanswered carrier handling stays unchanged. For the supervised Device build follow the [Windows guide](iris-5.2.md). Do not proceed from a completed no-call check directly to a call.

## Resources and interruptions

At 16 kHz mono PCM16, allow about 1.92 MB per minute plus authentication overhead. At 48 kHz allow about 5.76 MB per minute. Leave additional space for backups and explicit exports. The writer preserves 16 MiB plus buffer headroom. No message is automatically evicted for a new one. A playback program or document provider may reject RF64 or large files even if Iris can read the original.

Pause music and video before starting Device trials. Keep the screen unlocked and call UI in front. Unplug only when instructed. Locks, competing calls, a change of SIM identity, conflicting capture, unsafe route or authority loss stop the attempt. Rotation or backgrounding can close the active screen. A supervised call cannot be resumed after process loss. Check [physical acceptance](physical-checklist.md) before relying on any new device or software version.
