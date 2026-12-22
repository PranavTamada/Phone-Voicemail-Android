# Iris 0.32 verification

**Live status is unverified.** No phone was connected, nothing was installed, no call was placed and no phone setting was changed. Everything below ran on a Windows PC. The [0.31 record](verification-0.31.md) is kept as written.

## Signed debug builds

Both APKs were compiled against platform android-37.0 and target API 35. The ordinary APK supports API 29 and newer, the Device APK API 34 and newer. Both have version code 32, pass zipalign and verify with one signer.

The certificate digest matches 0.31, so an in-place update is possible for the matching package. Certificate digest is `A9689B9505E77B49C13E556B7B8EE3D5E8C71AF0031270150102B795882EAC0B`.

| File in build | Package | Bytes | SHA-256 |
| --- | --- | --- | --- |
| Iris.apk | app.iris | 553850 | `420914FECA95FC8B9619B11CEF3C9A44C761150E9C096BF85BE3DEF7D162164B` |
| Iris-Device.apk | app.iris.device | 603000 | `3103A593262924A0E302D8A34D54419B16D90A0E9A5B7E737ABADF978068843B` |

A later rebuild can produce different bytes. Compare a shared copy with its own .sha256 file.

The ordinary APK requests no call audio capture, phone state control, phone number, DUMP or Internet permission. Its code contains no test, trial or device-only classes. New in 0.32 is WAKE_LOCK, used only for the proximity sensor. See [permissions](permissions.md).

## Regression results

| Suite | Before (0.31) | After (0.32) | Added in 0.32 |
| --- | ---: | ---: | --- |
| PCM engine | 47 | 47 | |
| Audio policy | 45 | 45 | |
| Audio runner | 232 | 232 | |
| Offline host | 204 | 204 | |
| Trial permit | 594 | 594 | |
| Provider policy | Passed | Passed | |
| LongAudio, one hour in a 32 MiB heap | Passed | Passed | |
| NoiseTest | | 25 | Quiet callers and steady line noise |
| RecoveryTest | | 108 | Damaged, missing and interrupted pending messages |
| Device views and packaging | 45 | 63 | Proximity, SIM picker, damaged-message notice and earpiece playback |
| Ordinary views | 12 | 12 | |
| Python Windows runner | 13 | 13 | |
| Historical server | 10 | 10 | |

Host numbers count checks. View and Python numbers count tests. View tests run on simulated API 34 and 35.

## Not shown by these results

* Whether a real proximity sensor turns the screen off and on again.
* Whether each phone lists both SIMs with useful names, and calls with the chosen one.
* Whether a phone accepts the earpiece for message playback. The carrier voicemail player has only its output selection tested, not its sound.
* Whether the speech thresholds suit real phone lines. They were set with generated noise.
* Keystore, Bluetooth, reboot, app update and emergency behavior on hardware.

Follow the [physical checklist](physical-checklist.md) for these. Commands to repeat this record are in [development](development.md).
