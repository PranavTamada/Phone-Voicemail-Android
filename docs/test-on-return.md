# Test Iris 0.35 when you are back

Everything here **passes PC tests**. None of 0.35 has run on a phone. Allow about 15 minutes, a second phone to call from, and a USB cable. Do the steps in order and stop at the first ✗ in part A or B.

## What changed

* **Voicemail stays on.** Iris no longer crashes when the PC-started process dies. A watcher on the phone starts voicemail again when the phone is idle, without asking you. Stop or a phone restart ends that.
* **Ringing.** One circle: up Answer, down Decline, left Message, right Voicemail.
* **In a call.** Mute, Keypad, Audio, Hold, Add call, Merge and Swap stay in place. Tap a grey one to see why.
* **Contacts.** A refused contact picture no longer crashes Iris. Phone pictures appear in the list, contact page, Recents and calls. Share is a button.
* **Listening.** Earpiece by default, a Speaker button, and quiet messages play louder.

## What is unproven

* Whether realme lets the watcher live after you unplug, and lets it start Iris again after "o-kill(2)". If it dies too, voicemail stays off until you start it from the PC. Iris should say so.
* How long deep sleep delays noticing a dead session. The 15 seconds hold only while the phone is awake.
* If a call starts in the last instant before a restart, the restart could still close Iris. The check runs immediately before it, but the gap is not zero.
* Whether your import crash was the one I fixed. I found and fixed a real crash with contact pictures, but there is no log of yours.
* Whether the earpiece really plays messages on this phone, and how the louder playback sounds. Carrier mailbox messages are not made louder.
* The circle under a real thumb, and TalkBack with a real screen reader.

## A. Install and start · 3 minutes

1. In Iris: Settings → Storage and privacy → Encrypted local backup.
2. Stop the 0.34 session: Settings → Voicemail session → Stop.
3. Connect USB. In the project folder run:

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1 install
```

   ✓ Installed, messages and greetings still there. If Android refuses, do not uninstall. Keep the message it shows.
4. Double-click **Start voicemail.cmd**. Compare the code and tap **Start voicemail**. ✓ The PC says Voicemail ready.
5. Unplug.

## B. Voicemail stays on · 6 minutes

6. Call from the other phone and drag **down**. ✓ Declined. Voicemail still says ready.
7. Call again and drag **right**. Leave a short, quiet message. ✓ Greeting, beep, message saved.
8. Lock the phone for a minute, then swipe Iris away from recent apps. Leave it idle for 2 minutes. ✓ Voicemail becomes ready again, with no approval and without Iris opening.
9. Call while it is still off after another swipe. ✓ The call rings normally and nothing restarts during it.
10. Open Settings → Voicemail session. ✓ The log shows each stop, its reason and the restart, with no phone numbers.

If step 8 fails, plug in and double-click **Start voicemail.cmd**, then repeat step 8 with the cable in. If it works only then, unplugging ends the watcher. Tell me which.

## C. Calls · 3 minutes

11. Let it ring. Drag up a little and return to the centre. ✓ Nothing happens. Swipe back from the edge of the screen. ✓ No answer, no decline.
12. Drag **up**. ✓ Answered. Try Mute, Keypad and Hold. Tap grey Merge. ✓ It says to add a second call.
13. Call once more, drag **left**, then Cancel. ✓ It keeps ringing. Choosing a text sends an SMS, which may cost money.

## D. Contacts and listening · 3 minutes

14. Contacts → Import contacts. Rotate the phone while the list is open, then import a few. Open Phone accounts and scroll. ✓ No crash, pictures appear.
15. Open a contact that has a phone picture and tap **Share**. ✓ A QR code and Share vCard.
16. Play the message from step 7 without a headset. ✓ It plays in the earpiece, clear and loud enough, without crackling. Turn **Speaker** on, then off. ✓ It moves at once both ways.

## Leave it running

Keep voicemail on for the afternoon. 0.34 was closed four times between 07:30 and 15:50. Later open Settings → Voicemail session and check the log. ✓ Every stop is followed by a restart. After any failure, use Copy Diagnostics before starting again.

To switch voicemail off: Stop in Settings → Voicemail session, or `.\start-voicemail.ps1 stop` on the PC.
