# Reboot and recovery · Iris 0.31

Iris Device 0.35 adds one exception to this page: after a process death without a reboot, the watcher restarts a session the owner approved. A reboot still ends it for good. See [decisions](decisions.md).

Use **Status → Settings → Phone diagnostics → Check compatibility** after a change. Preview the default greeting and check the outputs you intend to use. Ordinary Iris has no developer identity, pairing or privilege to restore. Its startup does not depend on a network. The guide can be reopened from Settings. It will not run again automatically after completion or Skip.

## Expected behavior and owner actions

| Change | What remains usable | Recovery |
| --- | --- | --- |
| Swipe the app away, close it or leave the screen | Committed preferences and library remain. Playback stops when leaving the app. Closing a view does not guarantee termination of the process. | Open Iris and refresh. Never use a task swipe to conclude developer cleanup succeeded. |
| Process termination | Android can remove a [process without a final callback](https://developer.android.com/guide/components/activities/process-lifecycle). Committed encrypted items are separate from transient work. An interrupted test with no final event has unverified cleanup. | Reopen after unlock. Check failure and cleanup. Do not reuse a report, old session or unfinished recording. A trusted checkpoint may be recovered under the [existing storage rules](database.md). |
| Lock or screen off | The optional private gate covers the library. Ordinary phone controls stay available. Local preview stops on leaving the foreground. Device trials check screen and keyguard. | Unlock and reopen. A cancelled trial cannot continue. No app dismisses keyguard for the owner. |
| Reboot | The same installed package normally keeps its preferences, contacts, rules, committed encrypted files and Keystore access. The system owns role and runtime grants. Instrumentation cannot be restored. | Unlock, open Iris, refresh and preview. No pairing or privileged startup runs. Verify existing data before changing any settings. |
| Battery saver, idle or [Doze](https://developer.android.com/training/monitoring-device-state/doze-standby) | Local foreground checks require no long-lived worker. Background delivery and timing can be limited. Diagnostics report power state. Low or unknown charge or stalled progress can block a trial. | Resume in the foreground and recheck. No battery exemption or security-setting change is required. |
| Wi-Fi disconnected | Iris's local phone setup, storage and media have no network dependency. Wi-Fi Calling can change carrier service independently. | No reconnect or repair step for ordinary Iris. Never infer live audio eligibility from network presence. |
| Bluetooth disconnected or reconnected | The preview must stop if its selected route is lost. A new endpoint cannot inherit a pinned test plan by name. The active diagnostic sheet listens for device changes. | Inspect routes and explicitly select a valid local output before another preview. No automatic speaker fallback. |
| Default phone changed | Losing the role removes Iris's authority over ordinary Telecom UI. Local playback, greetings and the inbox remain available. | Recheck after returning. Use Phone app in Settings only if you intend to select Iris again. The system confirms the role. |
| Runtime permission revoked | Each affected feature checks access. Import and local playback do not need the microphone. Live Device work must stop on loss of required authority. | Request only the ordinary feature needed. Revisit Android's app permission controls if necessary. Never grant extra permissions to fix protected SIM audio. |
| Developer Options, USB debugging or Wireless debugging disabled | All ordinary features continue subject to their normal permissions. No Iris pairing exists. Neither a settings toggle nor a stored result establishes live test access or proves cleanup. | Leave them off for the ordinary app. There is no phone-only reauthorization procedure. See [banking assessment](banking-compatibility.md). |
| Authorization timeout, denial or unverified cleanup | The Device permit becomes unusable. No new call can claim the previous attempt. Before pickup normal ringing is preserved. Following pickup unsafe evidence stops the worker and requests disconnection. | Read the dated failure, verify the current call ended and stop if cleanup is uncertain. A new, separately authorized laboratory test requires fresh preparation. |
| Android or Iris update | Compatible in-place updates preserve the sandbox. Keystore, role, voice service, permissions and media must be checked again. Vendor behavior may change. | Back up beforehand. Never replace the key, uninstall or clear storage to resolve an update conflict. Verify the app's package and signer, data, rules and role. |

## Ending access

The owner can change default apps or revoke ordinary runtime permissions through Android. During a supervised Device setup, **Cancel test session** ends the attempt. During active voicemail, use **Stop voicemail** or **Take over** and wait for verified release. A completed no-call preflight ends on its own. Check the last cleanup result and treat any missing terminal evidence as unverified.

Iris never creates wireless pairing trust. If a phone has a separate development pairing, Android manages it through [paired devices and authorization revocation](https://developer.android.com/tools/adb#wireless). Forgetting a selected client and revoking all existing debugging trust have different scope. Neither action is part of ordinary Iris setup.

The [automated report](verification.md) covers simulated process loss, role and route changes, expiry, release failures and reopening storage. The [hardware checklist](physical-checklist.md) covers OS and firmware behavior that cannot be certified by those tests.
