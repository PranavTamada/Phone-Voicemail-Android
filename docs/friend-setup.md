# Set up Iris on your phone

For Android 14 or newer. About ten minutes, once. No PC, no cable, no other app.

**Before you start:** Iris needs Developer options and USB debugging. Some banking and payment apps refuse to open while they are on. If you need such an app every day, use Iris without voicemail and skip part 2.

## 1. The phone app · 3 minutes

1. Open `Iris-Device-0.37.apk` and install it. Allow your file app to install apps when Android asks.
2. Open Iris and follow the first steps. Make Iris your phone app and allow what it asks for.
3. Call someone, and let someone call you. Drag the circle **up** to answer and **down** to decline.

Calls work from now on, always, with or without voicemail.

## 2. Voicemail · 7 minutes

Connect to Wi-Fi first. Another phone's hotspot is fine, even without internet.

1. Open **Voicemail** and turn on **Answer for me**. Iris shows what is missing, one thing at a time. Tap the button it offers.
2. **Record a greeting.** Say something like: "I can't answer now. Please leave a message after the beep. Your message will be recorded." Tick **My greeting says I record messages**, then **Use this greeting**.
3. **Set up voicemail.** Each screen opens the right settings page. Come back to Iris after each step.
   * **Allow one tap** lets Iris switch Wireless debugging on by itself after a restart. Android calls this permission "modify secure system settings". Iris uses it for this one switch. You can say no and use the switch yourself.
   * At **Pair Iris with this phone**, leave the pop-up with the 6 digits open. Pull down the notifications and type the digits into the one from Iris.
   * At **Let Iris run in the background**, follow the steps for your phone. On realme, Oppo, OnePlus, Xiaomi and Vivo this step decides whether voicemail lasts.
4. Tap **Turn on voicemail**. Iris closes and opens again. When the page says **On**, you can turn Wi-Fi off.
5. Test it: call from another phone and do not answer.

Choose **When** and **Who** on the same page.

## After a restart of the phone

Calls work normally. Voicemail needs Wi-Fi or a hotspot for about a minute. Iris shows a notification: tap **Turn on**. No new pairing.

## If something is wrong

| Iris says | Do this |
| --- | --- |
| Voicemail stopped. Iris is starting it again. | Wait a minute. If it stays, tap **Turn on now**. |
| Iris lost the Phone permission | Tap **Fix** and allow it. Voicemail starts by itself. |
| No Wi-Fi | Connect to Wi-Fi or a hotspot, then tap again. |
| Wrong code | Open the pairing pop-up again and type the new digits. |
| The pairing was lost | Pair once more. Android forgets a pairing after about seven days without use. |
| Debugging is off | Turn on USB debugging. It has to stay on. |

**To stop:** turn off **Answer for me**. To end voicemail completely: Settings → Advanced → Voicemail status → Stop voicemail. Then turn off Developer options.

**Good to know:** messages stay on this phone and are not sent anywhere. Uninstalling Iris deletes them, so make a backup first in Settings → Backup, lock and storage. Recording calls has rules that differ by country. The greeting has to tell callers that they are recorded.
