# Iris 0.31 verification

**Live status is unverified.** No phone was connected, no installation or real SIM call was performed, and no phone settings were changed during development. The 5.1 Bluetooth call, 0.27 failure and 0.28 successful no-call probes and cleanup are historical user observations. Current authorization on the realme RMX3750 and hardware behavior remain unknown.

## Signed debug builds

Both APKs were compiled against platform android-37.0 and target Android API 35. The ordinary APK supports API 29 and newer. The device variant requires API 34 or newer. Both passed zipalign, apksigner v3 verification with one signer, CRC and sidecar checks. The SHA-256 signing certificate digest in both builds matches the preserved 0.30 Device kit. An installation signed with another key would still be incompatible.

Certificate digest is `A9689B9505E77B49C13E556B7B8EE3D5E8C71AF0031270150102B795882EAC0B`.

| File | Package | Bytes | SHA-256 |
| --- | --- | --- | --- |
| Iris-0.31.apk | app.iris | 549752 | `379BD5634A828A2EBFB764A65DE27EC05FCCB2CE235420B017127684624E2AF3` |
| Iris-Device-0.31.apk | app.iris.device | 598907 | `2A9056FF4B73D2119948630E4EE34F9A03F962FF8BFAA9033CFC9DB8A9CA6DD5` |

The compiled manifests each contain one InCallService and their own provider authority. Only the device build contains the self-targeted app.iris.device/app.iris.UsbTrial, protected trial permissions, scoped automation calls, read-only DUMP-protected status receiver, handset adapter and caller downlink. Neither application requests DUMP or Internet permission. DEX and asset checks found no simulation classes, virtual audio ports, embedded recordings, shell execution bridge, runtime permission granting interface or developer scripts in either APK.

## Regression results

| Suite | Passed | Scope |
| --- | ---: | --- |
| PCM engine | 47 | Adaptive buffers, drain, route and fault guards |
| Audio policy | 45 | Ownership, power, mute and endpoint controls |
| Audio runner | 232 | 25 synthetic sessions, one beep, first sample, event order, clipping guards, silence, two and thirty minutes, remote partial save and stop during greeting or recording |
| Offline host | 204 | Rule priority, unsaved callers, neutral fallback, schedules, encrypted publication, same contact and inbox record, interrupted writes, v1–v3 compatibility and v4 round trip |
| Trial permit | 594 | Approval, stable unplug, no-call completion, revocation, stale ownership, single use, fresh probes, long-session watchdog, expiry and cleanup failures |
| Device Android and packaging | 45 | Robolectric APIs 34 and 35, delayed Telecom arrival, ordinary calls, single tap with a controlled validation result, no repeat answer, redacted secure clipboard, timestamps, status codes, encrypted preview, endpoint policy, capability refresh, persistence, lost instrumentation, identical-name Bluetooth reconnection and APK isolation |
| Ordinary Android | 12 | Separate JVM on API 34 and 35. Launcher guide, skip and reopen, dial intent, protected redacted copy, no role or session, encrypted preview UI, 32,044-byte WAV export, fresh capability snapshots and API 37 label mapping |
| Provider policy | Passed | Native before public, missing TX or RX, trial exclusion, mode selection, lost eligibility and all seven compatibility levels. Native and public candidates are test doubles. |
| LongAudio | Passed | Up to one hour of synthetic audio at 16 kHz, 115,200,000 PCM bytes, 1,679,200 live Java heap bytes sampled under a 32 MiB heap limit. Integrity, seek, waveform, export and storage pressure tested. |
| Python 3.12 Windows runner | 13 | Offline transport doubles, missing Android header, direct status, failed launch, USB change, checksum mismatch, installation and cancellation |
| Historical server | 10 | Independent legacy suite, disconnected from the Android app |

See the separate [long-duration report](long-recording.md) for the constrained heap, integrity and restart tests. Both applications have version code 31.

Compilation emitted deprecated-API notes and Robolectric logged resource ID zero warnings. These did not fail the tests. Synthetic data is confined to tests. The Windows runner was exercised offline and the local check was repeated from the extracted kit. No real ADB session or on-device UiAutomation adoption was attempted.

## New checks for 0.31

* Host policy checks cover preserved setup completion, legacy progress, the skipped authorization page, failure vocabulary, elapsed-time expiry and an injected release failure. Identity, saved messages, contact association, no recording after ordinary pickup, takeover and storage remain covered by the existing suites.
* Ordinary application tests on API 34 and 35 used isolated Robolectric settings with Developer Options and USB and wireless debugging off. They verified no extra activity, automatic permission prompt or setting change during the phone checks. They exercised phone diagnostics, authenticated greeting preview UI, local failure history, copy, Bluetooth removal and role loss on resume.
* Device tests expired an armed test clock and exercised redaction of arbitrary saved text, historical cleanup failure and missing terminal evidence. These tests cannot prove actual permission cleanup on an OEM handset.
* Inspection covered both compiled manifests and DEX. Neither package declares Internet, security-settings writes, boot restoration, package enumeration permission, accessibility service binding, install permission or system overlays. Tests also check for debugging setting keys and a pairing service marker. The ordinary APK excludes test controllers. These are targeted checks and do not certify banking compatibility.

## Scope of evidence

[Reproduction commands](development.md) run on Windows with JDK 21 and Python 3.12 through uv. The ordinary suite loads the ordinary class archive, so Device code cannot satisfy its tests. Recreating the activity or removing the volatile session models specific restart conditions. It cannot verify reboot, OEM process management or actual package upgrades. Default-role dialogs, audible local playback, secure key persistence, carrier behavior and API 37 callbacks remain physical checks. The API 37 branch was compiled and the labels tested with supplied integers.

The versioned APKs have the same bytes as the local build outputs. The Device kit includes the Device APK, digest, Windows script and documentation. The Android source ZIP contains both variants and verification sources, without signing material, generated binaries, private media, platform tools or the disconnected server. Its server test command applies to the full repository. Rebuilding without the original private signing key cannot create an in-place update for these builds.

## Still requires hardware

No banking applications were queried or tested. Begin with [ordinary phone diagnostics](physical-checklist.md). A separately authorized laboratory trial requires its own Device preflight before any incoming test call. Verify actual USB behavior, active role, Android delegation and release on this firmware. Then independently verify mute, caller receipt, endpoint isolation, timing, absence of room leakage, downlink fidelity, takeover, notification, encrypted playback and real remote hangup ordering. Playback counters and probe results cannot establish those facts.
