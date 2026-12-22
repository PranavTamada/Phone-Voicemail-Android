# Iris 0.33 verification

**Live status is unverified.** No phone was connected, nothing was installed, no call was placed and no phone setting was changed. Everything below ran on a Windows PC. The [0.32 record](verification-0.32.md) is kept as written.

## Signed debug builds

Version code 33, target API 35. The certificate digest is `A9689B9505E77B49C13E556B7B8EE3D5E8C71AF0031270150102B795882EAC0B`, the same as 0.32, so an in-place update is possible for the matching package.

| File in build | Package | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| Iris-0.33.apk | app.iris | 570234 | `D9976C1FCAE735908933F7936E2492C69D74FE61B106D00283FB6A4D675A2DD0` |
| Iris-Device-0.33.apk | app.iris.device | 619384 | `1EDBDCE69A67B9AF26FA119B5DE162DE9CA2CEF4F10106E40F5AEF9AF47F9CBD` |

The ordinary APK requests no call audio capture, phone state control, phone number, DUMP or Internet permission and contains no session or live-audio class.

## Regression results

| Suite | 0.32 | 0.33 |
| --- | ---: | ---: |
| PCM engine | 47 | 47 |
| Audio policy | 45 | 45 |
| Audio runner | 232 | 257 |
| Offline host | 204 | 206 |
| Trial permit, replaced by session and call permits | 594 | 198 |
| Noise, recovery | 25, 108 | 25, 108 |
| Provider policy, one hour of audio in a 32 MiB heap | Passed | Passed |
| Device views and packaging | 63 | 89 |
| Ordinary views | 12 | 12 |
| PC script | 13 (old runner) | 20 |
| Historical server | 10 | 10 |

Host numbers count checks. View and server numbers count tests. The permit count fell because the one-call suite was rewritten for sessions, not because a suite was skipped.

## Upgrade from 0.32

A library with a greeting, three messages and changed settings was written by the 0.32 storage code with a test key. The 0.33 code opened it, and restored its encrypted backup into an empty folder. Both gave the same catalog fields and the same exported audio, with nothing set aside. This does not cover the Android Keystore or an app update on a handset.

## Not shown by these results

See "Only a phone can prove" in [progress](progress-0.33.md) and the [physical checklist](physical-checklist.md).
