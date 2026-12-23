# Iris 0.36

Iris is a Java Views Android dialer with a private voicemail library. Neither application includes simulated calls, synthetic caller audio or virtual endpoints. Iris Device can answer an unanswered call when the owner turns that on. It is off by default. Manual and automatic voicemail worked on live calls in 0.34 on one phone. Version 0.36 passes PC tests and simulated calls on the Android 15 emulator. It has not handled a real call. See [live results](docs/live-results.md) and [test on return](docs/test-on-return.md).

* **Iris** (app.iris, Android 10+) provides ordinary calling, local greetings, assignments, playback, imports and encrypted storage. Cellular transmission and recording are excluded.
* **Iris Device** (app.iris.device, Android 14+) is a personal build that can send SIM calls to voicemail after a PC starts a session. Read [personal voicemail](docs/personal-voicemail.md). A normal APK install cannot obtain the two protected system permissions.

Read [what changed in 0.33](docs/progress-0.33.md), the [access boundary](docs/iris-5.2.md), the [physical checklist](docs/physical-checklist.md) and [verified results](docs/verification-0.36.md). One session serves many calls until it is stopped or the phone restarts.

## Can I share the APK for phone-only voicemail?

**No for personalized local voicemail on SIM calls.** A friend can use the ordinary app for calls, create and play greetings and organize a private library entirely on the phone. Android's phone role cannot grant the protected call uplink or isolated caller audio. No reviewed public manufacturer interface supplies both. An unplugged developer test still requires a fresh session initiated from a trusted computer.

See the [standalone findings](docs/standalone-authorization.md), [JemRec, AfterBeep and public Iris comparison](docs/project-comparison.md), [Android 15–17 review](docs/android-api-compatibility.md), [manufacturer matrix](docs/manufacturer-matrix.md) and [authorization design](docs/authorization-architecture.md). Eligible Pixel and Galaxy owners can check independent native features in their own Phone apps.

## Using Iris on a banking phone

The [phone-only study](docs/phone-only-setup.md) reviews temporary pairing on the phone. Ordinary Iris does not require or change Developer Options, USB debugging or Wireless debugging. Keep them off. [ICICI's iMobile guidance](https://www.icici.bank.in/developer-option) explicitly addresses Developer Options. Read the [banking and UPI assessment](docs/banking-compatibility.md) and [reboot and recovery guide](docs/reboot-recovery.md). No payment app compatibility has been certified.

Open **Status → Settings → Phone diagnostics** without a call. Check compatibility and the default greeting, test local playback, inspect available outputs, review current access and previous failures, or copy a redacted snapshot. No pairing or privileged preparation step is offered. A verified greeting or listed Bluetooth route cannot prove live voicemail.

## Availability

The [standalone authorization report](docs/standalone-authorization.md) explains why Developer Options and the default dialer role cannot enable local SIM voicemail in a shared APK. Use the ordinary app for phone calls and the private library without a computer. Device is for phones you own and control.

Read the [duration investigation](docs/greeting-duration.md), [preview diagnosis](docs/greeting-preview.md), [long recording results](docs/long-recording.md) and [compatibility guide](docs/device-compatibility.md). Both packages use their own existing app identity and private data. Make a verified backup before an in-place update. Older apps cannot read a newly committed v4 catalog.

## Using Iris

1. Open Iris from the launcher for the skippable [phone setup](docs/device-compatibility.md). Return via Status → Settings → Phone setup. Choose the phone role only if you want Iris to handle calls. The two packages have separate private libraries. Preserve your original installation and backups.
2. Open Voicemail → Greetings → New greeting. Record outside calls, import local audio or use an offline voice. Choose Play greeting, check the displayed local output, then Play. Pause, seek or change output here. This works without a phone role. Use Set as default only for a clip safe for strangers. Confirm the recording notice or select greeting only. Use Export greeting as WAV to save an unencrypted copy in a private local folder.
3. Select Schedules and assign a greeting to an Iris contact, group, time window or SIM. What will they hear? checks the rule table.
4. **Iris Device only.** Start a session from a PC with [start-voicemail.ps1](start-voicemail.ps1), or double-click `Start voicemail.cmd`, then drag the circle on a ringing call to the right. See [personal voicemail](docs/personal-voicemail.md). Up answers and down declines.
5. Manage stored replies in Voicemail or under the associated contact. Playback uses a connected headset, otherwise the earpiece. The Speaker button plays aloud, and Iris remembers that choice. Quiet recordings are raised while they play; the saved file does not change. Export creates a separate unencrypted copy.

Status → Settings → Voicemail settings groups the default greeting, assignments, calendar, recording policy, storage, notifications and device support. The ordinary app explains why live SIM voicemail is unavailable. On Device, leave Enable voicemail and Reply recording on to record replies. Phone diagnostics holds the audio diagnostics, with Refresh and Copy Diagnostics. The report includes the model, API and UTC time. Voicemail session opens the status sheet.

Replies have no application duration cap. Automatic mode allows 12 seconds to start, then eight quiet seconds after speech. Extended mode allows 20 seconds. A custom timeout or until disconnect is available. The last option also disables the initial timer. Empty recordings are discarded. Stop, takeover, unsafe evidence, disconnect and resource pressure still apply.

## Privacy and recovery

The app has no Internet permission. Local voicemail audio and its catalog use authenticated encryption with an Android Keystore key. Settings → Storage and privacy offers an optional biometric or device-credential gate, retention, file verification and passphrase-protected backup. Default retention is indefinite, including the bin. Restore requires an empty voicemail library. Exports are separate unencrypted WAVs. Choose a private local destination. Uninstalling or clearing storage can make the original library unrecoverable.

To bring over a WAV already exported by the separate Iris 5.1 or 5.2 app, choose Inbox → More → Import an Iris reply. Iris keeps the original bytes in the encrypted library and leaves the caller unassigned. Export WAV offers a local picker or a separate readable copy in Downloads/Iris.

Earlier compatible WAVs in the same app sandbox are migrated with verification. Review earlier files if the app flags a legacy format. An unrelated package or signing identity has a separate sandbox. Keep old installations and verified backups until you have confirmed migration.

The historical server in this repository is disconnected from the Android application. External server and forwarding settings are unaffected. The acoustic experiment, pairing UI and monitor have been removed from the APK. Earlier release notes are available in Git at revision 6763206.

## Build and verify

Use JDK 21 with Android platform android-37.0 and build tools 36.0.0. The minimum device API is 29. See [development](docs/development.md) for prerequisites and test dependencies.

```powershell
.\test.ps1
.\build.ps1 -Device
.\test-views.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\test-start-voicemail.ps1
```

Keep the original build/debug.jks for compatible updates. Never distribute it. The build outputs are build/Iris.apk and build/Iris-Device.apk. Omitting -Device builds only the ordinary app. The build stops if the key is missing. Restore your backup, or pass -NewKey once on a fresh checkout. A new key cannot update apps signed with the old one. View tests render synthetic previews under build. No install or real call is part of these commands.

## Project guide

Start with [AGENTS.md](AGENTS.md) and [architecture](docs/architecture.md). Read the [5.2 integration map](docs/iris-5.2.md), [voicemail engine](docs/voicemail-engine.md), [state machine](docs/state-machine.md), [audio](docs/audio-engine.md), [database and recovery](docs/database.md), [permissions](docs/permissions.md), [UI](docs/ui-guidelines.md), [validation](docs/test-matrix.md), [decisions](docs/decisions.md), [dialer review](docs/dialer-review.md) and [roadmap](docs/roadmap.md).

The archived test photo is a cropped and resized version of [Fronalpstock, Switzerland](https://commons.wikimedia.org/wiki/File:Fronalpstock_big.jpg) by Hannes Röst, licensed under [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). ZXing Core is distributed with its license and attribution in app assets.
