# Personal voicemail with Iris Device

Iris Device answers a call you choose, plays your greeting and records a reply after a beep. It runs on your own phone, on normal SIM calls, with no Internet.

**Status:** 0.34 worked on live calls on one phone. 0.36 passes PC tests and simulated calls on an emulator, and has not handled a real call. See [live results](live-results.md). Until a call works on your phone, do not rely on it.

## What you need

* A phone with Android 14 or newer that you own.
* A Windows PC with [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools).
* Developer options and USB debugging switched on in the phone's own settings.
* A folder with `Iris-Device.apk`, `Iris-Device.apk.sha256`, `start-voicemail.ps1`, `iris-watch.sh` and `Start voicemail.cmd`.

**Before you turn debugging on:** some banking and UPI apps refuse to run while Developer options or USB debugging is on. Only connect the phone to a PC you trust.

## Install

1. If you already use Iris Device, make a backup first: Settings → Storage and privacy → Encrypted local backup.
2. Connect the phone by USB and allow debugging for this PC.
3. Open PowerShell in the folder and run:

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1 install
```

The script updates in place and keeps your data. If Android refuses the update, stop and send the message it shows. Do not uninstall to force it.

4. Open Iris Device, follow Phone setup and make it the phone app.
5. Allow every permission that Phone setup or the Voicemail page asks for.
6. In Voicemail → Greetings, create a greeting that says the message will be recorded after the tone. Set it as default.

## Moving greetings and messages from ordinary Iris

The two apps keep separate private libraries. In ordinary Iris, export an encrypted backup. In Iris Device, choose Restore into empty library. Restore only works while the Device library is empty, so do it before adding anything there. Then use only one of the two as your phone app.

## Start

Double-click **Start voicemail.cmd**. It does the same as this command:

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1
```

1. If more than one phone is connected, the script asks which one.
2. The phone shows a six-digit code. Check it matches the PC, then tap **Start voicemail**.
3. Wait until the PC says **Voicemail ready. You can unplug now.**

## Daily use

* When a call rings, drag the circle to the right. Iris answers, mutes your microphone, plays the greeting, beeps and records.
* The button only appears while voicemail is ready. If it is not there, the call rings as usual.
* **Answer** always wins. During a voicemail you can tap **Take over** to talk to the caller. Recording stops before your microphone opens.
* If a second person calls during a reply, the first reply is saved as *Incomplete*, that call ends and the second one rings. During the greeting nothing is saved.
* Calls are not sent to voicemail by themselves unless you turn on **Automatic voicemail**. See below.
* Hidden, emergency, conference, internet and blocked callers are not eligible.
* The sound goes through the earpiece, a wired headset or Bluetooth. Never the loudspeaker.

The Voicemail page shows **Voicemail ready** or **Voicemail off**. A quiet notification shows the same. If the session dies while the phone is awake, Iris should say so within about 15 seconds.

## When the phone closes Iris

Some phones close apps to save battery, and swiping Iris away closes it too. A small watcher on the phone then starts voicemail again, without asking and without opening Iris. It waits for calls to end first. After nine failures in a row it stops, and you get a notification.

* **Stop voicemail** also stops the watcher.
* Turning off USB debugging or restarting the phone ends it. Start again from the PC.
* Voicemail page → Voicemail session shows recent stops and restarts, with reasons. No names or numbers.

## Automatic voicemail

Off until you turn it on. In Voicemail → **Automatic voicemail** choose 10, 15, 20 or 25 seconds. If you do not answer in that time, Iris answers, plays the right greeting, beeps and records.

It answers only while voicemail is ready, only for an eligible caller, and only with a greeting that explains recording. Otherwise the phone just rings. It does not run while app lock is on. Answer, Decline and a second call always win. **Send to voicemail** and **Take over** work as before.

Your carrier may send an unanswered call to its own voicemail first. If it does, choose a shorter delay.

## After a restart

A restart ends the session. Connect to the PC and start it again. Your greetings and messages stay.

## Check and stop

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1 status
```

```powershell
powershell -ExecutionPolicy Bypass -File .\start-voicemail.ps1 stop
```

You can also stop on the phone: tap the Voicemail ready line, then **Stop voicemail**.

## How long a session lasts

It lasts until you stop it or the phone restarts. On 23 December the realme closed Iris four times in one day during 0.34 sessions. Restarting after that passes PC tests and has **not been tried on a phone**. Check the Voicemail page before you depend on it.

## Undo everything

1. Run `stop`.
2. In the phone's settings, choose your old phone app as the default.
3. Export anything you want to keep from Iris Device.
4. Uninstall Iris Device yourself. This deletes its library.
5. Turn off USB debugging, revoke USB debugging authorisations and turn off Developer options.

## If it will not start

| Message | Do this |
| --- | --- |
| No phone found | Check the cable and USB debugging. |
| Allow USB debugging | Unlock the phone and accept the prompt. |
| Iris Device is not installed | Run the install command. |
| Make Iris Device the phone app first | Open Iris Device and follow Phone setup. |
| Voicemail did not start | Open Voicemail on the phone to read the reason. |
