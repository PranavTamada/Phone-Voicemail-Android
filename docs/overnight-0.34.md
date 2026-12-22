FINISHED

# Overnight 0.34

Finished about 03:00 on 23 December 2026. One thing is left for you: **the voicemail session is not started**, because the phone was locked after the update. Calls ring as usual until you start it.

## Your first 3 steps

1. Unlock the phone, keep it on USB, and in this folder run the command below. Check the code matches, then tap **Start voicemail** and wait for *Voicemail ready*.

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1
```

2. In Iris, on the Voicemail page, tap **Create a greeting**. Say that the message will be recorded after the tone. Open the greeting, review the recording disclosure and tap **Confirmed**, then **Set as default**.
3. Ring your phone from another phone and tap **Send to voicemail**. Check the message in the inbox. Turn on **Automatic voicemail** only after that works.

## What works in tests

PC tests with stand-ins for Android's call and audio. None of this is a phone result.

* Automatic voicemail is off until you choose it, and answers after 10, 15, 20 or 25 seconds (default 20).
* It uses the same checks and permission probe as **Send to voicemail**. If anything fails, the phone keeps ringing.
* It needs a greeting that explains recording. With no greeting, no session, or app lock on, the call rings.
* Answer and Decline win before the timer, after it, and after Iris has already asked Android to answer. Answer also wins while the muted route is being checked.
* A caller who hangs up, or a second call before or after the claim, stops it. A locked screen does not.
* **Send to voicemail** still works. **Take over** was not changed.
* Phone setup and the Voicemail page ask for phone state, phone numbers, microphone, calls and notifications.
* The Voicemail page shows status, the missing greeting or permission, and both buttons.
* The voicemail session sheet lets the screen sleep once ready.

Results: all host suites (including 16 new automatic voicemail checks and 24 PC script checks), 113 Device view tests on Android 14 and 15, 12 ordinary view tests, and 10 old server tests passed.

## Not proven

* **Automatic voicemail on a real call.** It is labelled *Not proven on a real call*.
* **Manual voicemail on a real call**, for 0.33 or 0.34: greeting heard, beep, caller recorded, Take over.
* **Your microphone at connect.** Iris asks for mute as soon as the call connects, as before. There may be a very short moment before Android applies it.
* **Your carrier.** It may send an unanswered call to its own voicemail before your delay ends. If so, choose 10 or 15 seconds.
* **Bluetooth in a car.** A Bluetooth route counts as private, so a car's speakers may play the call.
* **A headset button** pressed just as Iris answers goes straight to Android. Iris may carry on with your microphone muted. Tap **Take over**.
* The inbox notification, and the new screens on your phone. I could not look: the phone was locked and Iris blocks screenshots.
* How long a session survives. Before this update, 0.33 stayed ready for at least 30 minutes on USB with the screen off.

## On the phone

* Iris Device **0.34, version code 34**, installed at 02:56 with `install -r`. Data, permissions and the phone-app role were kept. No crash is logged.
* Voicemail session: **off**. Automatic voicemail: **off** (a new setting that has never been set).
* Default greeting: **none**. There are no greetings yet. I did not create one.
* I placed and answered no calls, recorded nobody and did not enter a PIN. Keep-awake is back to its old value.

## Files and checksums (SHA-256)

| File | Checksum |
| --- | --- |
| `build/Iris-Device-0.34.apk` (installed) | `2E5F9AC9693C17C21C373CF8F696517E3D8B26F0F3C6539E521B98FF26D30063` |
| `build/Iris-Device-0.33-safe.apk` (not installed) | `614C3B5CED19A6F3C8BFD14DA274F217913ADF3EB38108544A7FFE13ADF5CCAA` |

Both use the same signing key and have no Internet permission. The code is committed locally (`ecc0bca`). Nothing was pushed.

## Going back to 0.33

The fallback is the committed 0.33 code (`1d2f319`) with only the version code changed to 35. It reads the same greetings and messages and ignores the automatic setting. It has not been run on the phone.

Stop voicemail first, then:

```powershell
& "D:\Downloads\platform-tools-latest-windows\platform-tools\adb.exe" install -r build\Iris-Device-0.33-safe.apk
```

After that, 0.34 cannot be installed again over it. A newer build would need version code 36 or higher.

## About the shutdown

The PC was told to shut down two hours after this report with `shutdown /s /t 7200`, without `/f`. Windows still forces apps to close when the delay is above zero, so unsaved work in open apps could be lost. To cancel:

```powershell
shutdown /a
```
