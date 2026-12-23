FINISHED

# Overnight 0.35

24 December 2026, 02:00 to 04:50. **Your phone runs 0.36 and says Voicemail ready.** 0.36 is 0.35 with eight fixes and nothing new. It passes PC tests and simulated calls on an emulator. **It has not handled a real call yet.**

**Automatic voicemail is off on your phone.** It was already off, so I left it. Until you turn it on, a call goes to voicemail only when you drag right.

## Your first 3 steps

1. Unlock the phone, open Iris and check that the Voicemail page says **Voicemail ready**. If it does not, connect USB, double-click **Start voicemail.cmd**, compare the code and tap **Start voicemail**.
2. Call from another phone, drag the circle **right**, leave a short message and hang up. Do it three times. All three messages should be in the inbox. Then play one.
3. If you want it, turn on **Automatic voicemail** on the Voicemail page. Unplug, use the phone as usual and check Settings → Voicemail session in the evening. Every stop should be followed by "ready again".

The full list is in [test on return](test-on-return.md).

## Bugs found and fixed

Each fix has a test that fails on the old code.

| # | Bug in 0.35 | How to repeat it | Seriousness |
| --- | --- | --- | --- |
| 1 | A finished message was lost when Android closed the call's audio just before it reported the hangup | Leave a voicemail and hang up. On the emulator 1 of 4 was lost | Serious |
| 2 | A message was lost if the phone killed the PC-started process while someone was talking | Kill `am instrument` while recording | Serious |
| 3 | Voicemail sometimes refused a call with "A confirmed earpiece or headset is required", although the call was on the earpiece. It would stop automatic voicemail too | Send calls to voicemail one after another. On the emulator about 1 in 10 | Serious |
| 4 | An automatic restart could cut off a greeting recording, a save, a backup, or a file you were choosing | Kill the session during one of these | Serious |
| 5 | "Voicemail ready" stayed up to 45 seconds after Iris was killed during a call | Kill Iris during a call and look at the notice | Medium |
| 6 | Swap was always grey with two calls | Answer a second call | Medium |
| 7 | The Voicemail page kept an old status | Leave it open while voicemail starts or stops | Small |
| 8 | A failed backup left half a file that looked finished | Back up with a damaged message in the library | Medium |

## Still open

* **If Iris itself is killed while recording, that message is lost.** The caller stays connected to you. Voicemail comes back when the phone is idle.
* **If only the watcher is killed, voicemail keeps working, but nothing restarts it** after the next stop. Start it from the PC again.
* If the PC-started process dies while someone is leaving a message, the notice still says ready until that call ends.
* One damaged message stops the whole backup. Verify recordings only says how many are damaged, not which.
* If the first caller hangs up within a moment of a second call arriving, the reply may be lost. Found by reading, never seen.
* While a message is recorded, **Save now** appears where **Take over** was a moment before, so a late tap can save and end the call.
* On a very small screen held sideways with the largest text, Android's own call notice can cover the circle. Its Answer and Decline buttons still work.
* The list of phone accounts is read on the main thread. No freeze was seen.

## What passes on the emulator

Android 15, fake numbers, a virtual earpiece. The first three rows were repeated on the final 0.36 build.

| Area | Result |
| --- | --- |
| Circle | Up, down, left and right. Short and diagonal drags do nothing. Returned, cancelled and outside drags and the back gesture were tried on 0.35 only |
| Voicemail, then the caller hangs up | 14 of 14 saved after fix 1, and 6 of 6 on the final code. Hanging up at any stage left no stuck call |
| Second call | Swap both ways. During a greeting or a recording, the second call keeps ringing and the unfinished message is saved |
| Hold, Resume, Mute, Keypad, Merge | Pass. Keypad tones were not heard |
| Automatic voicemail | Answers 1 second after 10, 15, 20 and 25 seconds. Off never answers |
| Answer at the last moment | You win at 24.2, 24.8 and 25.4 seconds |
| Take over | During the greeting and during the recording |
| No greeting | The phone keeps ringing |
| Kill Iris or `am instrument`, idle, ringing and recording | Voicemail comes back every time, and the call stays |
| Screens | Locked, dark, light, sideways, small, largest text |
| 2,000 contacts | Imported with missing names, duplicates, and damaged or unreadable photos. Search, scrolling and rotation. The Share sheet opened, but Share vCard was not tapped |
| Listening | Earpiece and Speaker, stops for a call and when you leave Iris. A quiet and a loud file play |
| Damaged files, low storage | No crash. With almost no space Iris refuses before answering, so the phone rings |
| Backup and restore | All 37 recordings came back with the same sizes |
| Random taps | 6,800 events in Iris, no crash and no freeze |

Not tested there: a headset being plugged in (PC tests only), a real refused photo (PC tests only), and a second call while the first still rings, which Android turned away.

The emulator's own graphics hung twice and Android restarted or froze. The second time its records show the graphics driver stuck, with Iris only waiting. The first time looked the same, but the cause was not proven.

## What passes on your phone

* 0.34 → 0.35 → 0.36 installed in place. Your data was kept and Iris is still the phone app.
* 0.35 stayed ready from 02:02 until my update at 04:35. Iris's log shows no other stop.
* Three times I removed Iris from recents and waited three minutes with the screen on. **The phone never closed Iris, so there was nothing to restart. The restart is still not proven on your phone.**
* With 0.36, Iris removed from recents and the screen off, voicemail was still ready after 12 minutes. It was the same Iris process, so again nothing had to restart. This was on USB power.

I placed and answered no calls, recorded nobody and opened no other app. The screen setting is back to its old value.

## Files

| | |
| --- | --- |
| On the phone | Iris Device 0.36, version code 37 |
| File | `build/Iris-Device-0.36.apk` and `.sha256`, same key, no Internet permission |
| SHA-256 | `14445203CE9BD957A04C9E4C7AB4FAC10BE578179BD4B00491F83516BF8014D0` |

All suites pass: the host suites, 157 Device view tests, 12 ordinary view tests, 23 watcher checks, 35 start script checks and 10 old server tests. Details are in [verification 0.36](verification-0.36.md). The work is committed locally. Nothing was pushed.

The Android emulator I downloaded is in `D:\Android` (emulator, system image and a virtual phone named iris35). You can delete the virtual phone and the image if you do not want them.
