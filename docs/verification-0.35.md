# Iris 0.35 verification

**Nothing here ran on a phone.** 0.35 passes PC tests. The [0.34 live results](live-results.md) of 23 December 2026 cover the voicemail path, not the changes in 0.35. The phone tests are in [test on return](test-on-return.md).

## Signed debug builds

Version code 36, target API 35, certificate digest `A9689B9505E77B49C13E556B7B8EE3D5E8C71AF0031270150102B795882EAC0B`, the same as before.

| File in build | Package | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| Iris-Device-0.35.apk | app.iris.device | 635771 | `CD6713A6AAA949E7A51E1C639529F7F1547988D9818C92111272E2C946385A51` |
| Iris.apk | app.iris | 574329 | `27582710229EA5FF4222796CD496323B4E95034073F7FA7EDD0C1A90429837B8` |

Neither requests the Internet permission.

## Results

| Suite | Result |
| --- | --- |
| Host suites in test.ps1, including one hour of audio in a 32 MiB heap | Passed |
| Watcher script against a fake phone shell | 21 checks |
| PC script against a fake adb | 34 checks |
| Playback loudness | Passed |
| Device views and packaging, Android 14 and 15 images | 147 tests |
| Ordinary views | 12 tests |
| Historical server | 10 tests |

## Tests that fail on the old code

| Bug | Test | On the old code |
| --- | --- | --- |
| Dead lender crashes the dialer | deadLenderLeavesTheDialerRunning | Same "Error while disconnecting UiAutomation" as the phone |
| Resumed session opens Iris | restartNeedsTheRightTokenAndOpensNothing | Fails when a resumed session opens the screen |
| Refused contact picture ends the app | refusedContactPicturesDoNotCrashTheList | SecurityException on the main thread |

The other changes are new behavior. Their tests were not run against old code.
