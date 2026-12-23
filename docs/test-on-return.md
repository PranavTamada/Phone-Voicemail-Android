# Test Iris 0.36 when you are back

0.36 is 0.35 with fixes only. It **passes PC tests and simulated calls on an emulator**. It has not handled a real call. Allow about 15 minutes, a second phone to call from, and a USB cable. Do the steps in order and stop at the first ✗ in part A or B. [The overnight report](overnight-0.35.md) says which version is on the phone now.

## What is unproven

* Whether realme lets the watcher live after you unplug, and lets it start Iris again after a kill. Overnight the phone never closed Iris, so there was nothing to restart.
* How long deep sleep delays noticing a dead session.
* If a call starts in the last instant before a restart, the restart could still close Iris. The gap is not zero.
* Whether your import crash was the one fixed in 0.35.
* Whether the earpiece plays messages on this phone, and how the louder playback sounds.
* The circle under a real thumb, and TalkBack with a real screen reader.

## A. Start · 3 minutes

1. In Iris: Settings → Voicemail settings → Storage and privacy → Encrypted local backup.
2. If Settings → Voicemail session shows an older version than 0.36, stop the session, connect USB and run this in the project folder. If Android refuses, do not uninstall. Keep the message it shows.

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1 install
```

3. If the Voicemail page does not say ready, double-click **Start voicemail.cmd**. Compare the code and tap **Start voicemail**. ✓ The PC says Voicemail ready.
4. Unplug.

## B. Voicemail stays on · 6 minutes

5. Call from the other phone and drag **down**. ✓ Declined. Voicemail still says ready.
6. Call again and drag **right**. Leave a short, quiet message and hang up. ✓ Greeting, beep, message saved. Do this three times. A message lost right after hanging up was the most serious bug in 0.35.
7. Lock the phone for a minute, then swipe Iris away from recent apps. Leave it idle for 2 minutes. ✓ Voicemail is ready, with no approval and without Iris opening.
8. Open Settings → Voicemail session. ✓ The log shows any stop, its reason and the restart, with no phone numbers.

If step 7 fails, plug in and double-click **Start voicemail.cmd**, then repeat it with the cable in. If it works only then, unplugging ends the watcher. Tell me which.

## C. Calls · 3 minutes

9. Let it ring. Drag up a little and return to the centre. ✓ Nothing happens. Swipe back from the edge of the screen. ✓ No answer, no decline.
10. Drag **up**. ✓ Answered. Try Mute, Keypad and Hold. Tap grey Merge. ✓ It says to add a second call.
11. With a third phone, take a second call and tap **Swap** twice. ✓ It changes calls both ways.
12. Call once more, drag **left**, then Cancel. ✓ It keeps ringing. Choosing a text sends an SMS, which may cost money.

## D. Contacts and listening · 3 minutes

13. Contacts → Import contacts. Rotate the phone while the list is open, then import a few. ✓ No crash, pictures appear.
14. Open a contact that has a phone picture and tap **Share**. ✓ A QR code and Share vCard.
15. Play the message from step 6 without a headset. ✓ It plays in the earpiece, clear and loud enough. Turn **Speaker** on, then off. ✓ It moves at once both ways.

## Leave it running

Keep voicemail on for the afternoon. 0.34 was closed four times in one day. Later open Settings → Voicemail session and check the log. ✓ Every stop is followed by a restart. After any failure, use Copy Diagnostics before starting again.

To switch voicemail off: Stop in Settings → Voicemail session, or `.\start-voicemail.ps1 stop` on the PC.
