# Iris 0.36 verification

0.36 is 0.35 with fixes only. **It has not handled a real call.** It passes PC tests and simulated calls on the Android 15 emulator. The emulator cannot show how realme closes apps, carrier audio or real sound. Phone observations are in [live results](live-results.md).

## Signed debug builds

Version code 37, target API 35, certificate digest `A9689B9505E77B49C13E556B7B8EE3D5E8C71AF0031270150102B795882EAC0B`, the same as before. Neither requests the Internet permission.

| File in build | Package | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| Iris-Device-0.36.apk | app.iris.device | 635771 | `14445203CE9BD957A04C9E4C7AB4FAC10BE578179BD4B00491F83516BF8014D0` |
| Iris.apk | app.iris | 578424 | `D5441D76A0E1C6AE4B06C3DFDE958F0527D80972ACB1B53366308F734FAFB9FB` |

## Results on the PC

| Suite | Result |
| --- | --- |
| Host suites in test.ps1, including one hour of audio in a 32 MiB heap | Passed |
| Watcher script against a fake phone shell | 23 checks |
| PC script against a fake adb | 35 checks |
| Device views and packaging, Android 14 and 15 images | 157 tests |
| Ordinary views | 12 tests |
| Historical server | 10 tests |

## Tests that fail on the old code

| Bug | Test |
| --- | --- |
| Message lost when Android closes call audio before Telecom confirms the hangup | RunnerTest lateRemote and lateSave, aFinishedMessageWaitsForWhoHungUp |
| Message lost when `am instrument` dies while recording | RunnerTest lender and lenderRemote |
| Voicemail refused although the call is on the earpiece | earpieceIsConfirmedBeforeAndroidSendsItsEndpoints |
| Restart in the middle of a greeting recording, save, backup or file picker | watcherIsToldWhenToRestart |
| "Voicemail ready" stays after Iris is killed in a call | Two checks in test-iris-watch.sh |
| Swap never available with two calls | swapReturnsToTheHeldCall |
| Voicemail page keeps an old status | voicemailPageFollowsTheSession |
| A failed backup leaves half a file | failedBackupLeavesNoFile |

## Emulator

Android 15, Google image, fake numbers, a virtual earpiece added for the test. The [overnight report](overnight-0.35.md) lists what passed, what failed and what was not tried.
