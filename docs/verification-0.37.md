# Verification 0.37

Built and tested on 24 and 25 December 2026. No phone was used. The emulator runs Android 15 with a simulated SIM.

## Phase 1, stability

* PC: every suite passes. Counts of the released code on 25 December: 104 screen tests on two Android versions, 5 lab and 12 ordinary-app tests, 394 runner, 206 host, 300 session and permit, 139 starter, 32 automatic voicemail, 25 noise, 243 interrupted save, 35 PC script and 47 watcher checks, and the 32 MiB long-audio test.
* Two real watchers on Android's own shell with a fake session: 12 kills, a second start and Stop. Never two sessions. Run it with tools/test-watchers-on-android.sh.
* First mixed run with real calls: 25 rounds, 7 messages, nothing lost.

Found and fixed on the way:

| Problem | Where it showed | Now |
| --- | --- | --- |
| A fault in voicemail or caller data stopped the call from being shown | PC test that fails on 0.36 | Call first, everything else guarded |
| One damaged recording blocked every backup | PC test that fails on 0.36 | Left out and counted |
| A kill lost the message being recorded | PC and emulator | Kept up to the last half second |
| Iris had no call screen after a kill in a call | Emulator | Screen returns with End and Mute |
| The page was not drawn again after Iris let go of it | PC test | Fixed before release |
| Android refused the automation connection because another tool held it. The start command then waited for ever and voicemail never came back | Emulator, while the screen was being read | Iris ends itself when idle, so the watcher tries again |
| Dragging the circle in the first 1.3 seconds did nothing | Emulator | About half a second. Android gives a screen no touches while it slides in, so the call screen no longer slides |
| After about eight kills in quick succession voicemail stayed off for up to ten minutes. The watcher counted a session that had worked as a failed start | Emulator, 35 kills in a row | A session that was ready comes back within 20 seconds of waiting. After 30 short sessions without one good minute the waits grow again |
| Iris kept about 200 MB after its screens were closed, which makes it a likelier victim for the phone | Emulator, after swipes | 29 MB 13 seconds after 8 swipes. In the final run 104 MB shortly after 25 swipes and 56 MB an hour later |

Three effects belong to the emulator and not to Iris. Its modem ignores a second incoming call, so a small test phone account delivers that one. Its graphics sometimes stall for many seconds in every app at once. The test counts such a stall apart, and only when Android's own SystemUI froze at the same moment. Once the graphics died for good after five hours: Iris, Android's system service and its display service all waited for the PC, and Android could not take a picture of its own screen. That run was thrown away and repeated from zero on a fresh emulator.

The third is slow drawing. Measured right after the final run, the PC's graphics card was 96 % busy with another program and Android's own Settings app drew 7 pictures a second. During the run 23 drags to answer or decline came before the circle was on the screen and were made a second time. In the same check 3 of 3 drags after 0.8 seconds failed and 3 of 3 after 2.5 seconds worked. The call kept ringing in every case. A phone has to confirm that the first drag works.

## The final campaign

One uninterrupted run of 251 minutes on 25 December 2026 with exactly the app in Iris-Device-0.37.apk (SHA-256 18D07190...A26C79). Wi-Fi was off after the start. The emulator was never restarted. Earlier runs on earlier builds are not counted here.

| | Count |
| --- | --- |
| Calls | 210: 52 answered, 30 declined, 79 voicemail, 41 early hang-ups, 25 with a second call. Some belong to two kinds |
| Kills | 100: Iris 25, "am instrument" 24, watcher a 26, watcher b 25. 43 idle, 23 ringing, 16 in a call, 18 while recording |
| Swiped away | 50 |
| Rest with the screen off | 158 minutes in three parts, 32 looks |
| **Calls lost** | **0** |
| **Messages lost** | **0** of 88 |
| **Voicemail shown as on while it was off** | **0**, see below |
| **Two sessions at once** | **0** |
| **Crashes of Iris** | **0** |
| Recovery after a kill | average 12.7 seconds, slowest 38.0, none above 60 |
| Recovery after a swipe | average 1.0 second, slowest 1.2 |

After a kill the status can still say "on" for a moment, until Iris notices. The longest was 1.3 seconds here and 1.7 in an earlier run. This is not counted as a false "on".

**Battery and memory**, over 58 minutes of rest: both watchers together used about 9.5 seconds of processor time, "am" 1.5 and Iris 2.0. That is 0.4 % of one core. Iris went from 104 MB to 56 MB. The emulator has no real battery, so a phone has to show the percentage.

The test of two watchers on Android's own shell was repeated with the final watcher script and passed.

## Scenarios

On the emulator with real calls. In each one a call was answered, one went to voicemail and one was declined, unless the line says otherwise.

| Scenario | Result |
| --- | --- |
| Restart of the phone, no Wi-Fi | Off is shown as off. Calls work. With Wi-Fi one tap on the notification turns voicemail on in 4 seconds, without a new code |
| Airplane mode on and off | Voicemail stays on |
| Battery at 4 % with battery saver | Voicemail stays on, also with the screen off |
| Clock a day ahead, a day behind, right again | No effect |
| Contacts, notifications, call log, calling or microphone denied | Android closes Iris. Voicemail is back after 1 to 8 seconds. The microphone case was not tested with a message |
| Phone permission denied | Calls work. Voicemail is off, the notification says why and **Fix** brings it back in 20 seconds |
| 100 MB and 20 MB free | Messages are saved |
| Nothing free at all | Calls ring and are answered. Voicemail does not answer |
| Phone fills up during a recording | The part before that becomes a message within a minute of having room again |
| 0.37 to 0.36-safe and back to 0.37 | Same 126 messages, identical audio files, calls work in both |

Found here and fixed: a missing permission was reported as "Iris was a permission changed" with a button that could not help, and voicemail came back only after three minutes. A message cut off by a full phone waited for the next start of Iris.

## Phase 2, built-in starter

The whole setup was done by hand-like taps on the emulator, with and without "Allow one tap": developer options, pairing with the code in the notification, start, Wi-Fi off, restart of the phone, one tap. Voicemail was on 2 to 4 seconds after the tap, both watchers were detached and the port was closed.

Not proven here: the emulator accepts every debugging key, so only a real phone can show the message for a lost pairing. PC tests imitate it.

| Problem | Now |
| --- | --- |
| Android ended the start command when Iris disconnected | Iris hears "started" only once the watcher runs on its own |
| The port of a pairing pop-up that was already closed was used | Every announced port is tried, the dead ones are skipped |
| "Voicemail is still off" disappeared after a minute | Has its own notification number |
| Android folded Iris's notices together and hid the code field | Each has its own group |
| The debugging port of the last start, still announced by Android, looked like a lost pairing | A port that nobody listens on is skipped. A phone that hangs up is asked twice |

## Phase 3, call screen

Walked through on the emulator: ringing, one call, More, Hold, a second call, Swap, voicemail stages, End during a recording, Take over, a locked phone, and leaving the screen while it rings. Merge and conferences ran only in PC tests, because the emulator cannot merge calls.

## Phase 4, simple pages

Every main screen was opened in a dark and a light theme and with text at 1.5. Old and new pictures are in build/screens-0.37. They are not in Git.
