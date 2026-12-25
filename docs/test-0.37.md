# Test Iris 0.37 on your phone

0.37 passes the PC tests and a long emulator campaign. **It has not run on a real phone.** The counts are in [verification 0.37](verification-0.37.md). Parts A to D take about 40 minutes and need a second phone. Part E is one normal day.

Keep `Iris-Device-0.36-safe.apk` at hand. It is the 0.36 code with a higher number, so it installs over 0.37 without losing data. 0.37 cannot be installed over it again. The next version needs number 40 or higher.

## A. Update · 5 minutes

1. In Iris: make an encrypted backup and copy it off the phone.
2. Stop voicemail, then install `Iris-Device-0.37.apk` over the old app. If Android refuses, **do not uninstall**. Keep the message.
3. ✓ Your contacts, greetings and messages are all there. ✓ The four tabs are Calls, Contacts, Keypad, Voicemail.

## B. Calls without voicemail · 5 minutes

Leave voicemail off, turn Wi-Fi off.

4. Get a call and answer by dragging up. ✓ The **first** drag works, also right after the screen lights up. ✓ Nothing covers the circle. ✓ Mute, Keypad, Speaker and End work.
5. Get a call and decline. Get another one with the phone locked. ✓ It rings on the full screen.
6. With a third phone take a second call. Swap twice, then Merge. ✓ The conference shows both people. *The emulator could not test Merge.*
7. With a Bluetooth headset: tap Speaker. ✓ A list appears and the headset works.

## C. Start voicemail without a PC · 10 minutes

8. Turn on **Answer for me** and follow Iris. Say no or yes to "Allow one tap", as you like.
9. ✓ Pairing works with the code typed into the notification. ✓ The page says **On** within half a minute.
10. Follow the background steps for realme. Write down any name that differs, so the screen can be corrected.
11. Turn Wi-Fi off. ✓ Settings → Wireless debugging is off. ✓ Voicemail stays on for 10 minutes.
12. Do not answer a call. ✓ Greeting, beep, message saved. Let the caller hang up in the middle of a sentence. ✓ That message is kept as well.
13. During another voicemail tap **Take over**. ✓ You can talk. During the next one tap **End**. ✓ The message is saved.

## D. What realme does · 15 minutes

14. Swipe Iris away. ✓ Voicemail is on again within a minute, by itself.
15. Swipe it away and call at once. ✓ The phone rings.
16. Restart the phone, leave Wi-Fi off. ✓ Calls work. ✓ The notification says that voicemail needs Wi-Fi. Turn it on and tap once. ✓ On, without a new code.
17. Optional: Developer options → Revoke USB debugging authorisations, restart, tap Turn on voicemail. ✓ Iris asks to pair again. *Only a real phone can show this.*

## E. One full day · unlocked in recents

Do **not** lock Iris in recent apps. Leave the cable off and use the phone as usual.

| When | Look at | Write down |
| --- | --- | --- |
| Morning | Voicemail page, battery level | Says On? Battery % |
| Midday | One missed call from the second phone | Message there? |
| Afternoon | Settings → Advanced → Voicemail status | How many stops and restarts |
| Evening | The same, and Settings → Battery → Iris | Longest time off, battery used |

✓ No call failed to ring. ✓ Every stop is followed by a restart. ✓ The page never said On when a call was not answered. After a problem use **Copy Diagnostics** before you change anything. It holds no names or numbers.

**Stop and go back to 0.36-safe** if a call does not ring, cannot be answered or cannot be ended.
