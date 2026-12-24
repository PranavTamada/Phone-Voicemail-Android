# Decisions

## 0.37 four tabs and one switch

Owner decision of 24 December 2026: plain words, one main action per screen, rare things under Advanced.

* Tabs: Calls, Contacts, Keypad, Voicemail. Settings has one icon at the top. Status is no longer a tab. It is under Settings → Advanced.
* **The Voicemail switch shows what is true, not what was tapped.** It is on only when nothing is missing. Otherwise it stays off and the page names the first missing thing with one button that fixes it. A tap opens that step at once.
* Two older settings stay in the data: "voicemail takes calls" and "answer by itself". The switch turns both on, and off turns only the second one off, so dragging a ringing call to voicemail still works.
* **When** is always, one hour, until a time, or every week. A one-hour or until limit never lasts longer than a day, and a clock that was set back ends it. In doubt the phone rings. Owners who had automatic voicemail on keep it as Always.
* **A greeting is made on one screen.** The owner ticks "My greeting says I record messages". Iris never ticks it. Without it callers hear the greeting and cannot leave a message.
* Schedules with other greetings, a separate greeting for unsaved numbers, imports and the phone's own voice are kept, one level deeper.

## 0.37 call screen

Owner decision of 24 December 2026: show less, and never move a button under a finger.

* What does not apply is not shown. Before, seven controls were always there and explained why they did nothing.
* The panel is built from the bottom up. End is lowest, the row is above it, and extras such as Swap grow upwards into empty space. A hidden button keeps its space.
* **End also saves.** Save now had appeared where Take over was a moment before, so a late tap ended the call. One button fewer solves that. A second tap ends without waiting for the save.
* A call in voicemail that is taken over still loses the message so far. See the open decision below.
* Android's call banner covers the circle, so it comes only when the call screen does not. The wait is 1.3 seconds, and a locked or dark phone does not wait.

## 0.37, voicemail starts from the phone

Owner decision of 24 December 2026: a friend must be able to set Iris up without a PC, Shizuku or typed commands.

* Iris Device contains a Wireless debugging client from a maintained library. Writing our own pairing or TLS was ruled out. See [third-party parts](third-party.md).
* This changes two older rules. Iris Device may use the network, but only to reach 127.0.0.1. And it may hold one permission granted over that connection, WRITE_SECURE_SETTINGS.
* That permission is a choice in the setup, not a condition. Without it the owner turns Wireless debugging on by hand after each restart. It allows more than Iris uses it for, so the setup screen names it.
* Main is open to other apps because it is the phone app. An intent can therefore only open the setup page. The button in the notification goes to a receiver that is not exported and asks for the screen lock.
* USB debugging stays on. The setup says that some banking apps refuse to open then.
* A start from the PC still works and stays the backup.

## 0.37 calls first, voicemail second

Built on 24 December 2026 for app.iris.device, partly shared with the ordinary app. Counts are in [verification 0.37](verification-0.37.md).

* **A fault stays where it is.** Everything around a call that is only useful, such as voicemail, rules, contacts, pictures, history and notifications, runs through Faults. The call is added and shown first. If the call screen cannot be drawn, a plain one with Answer, Decline, Mute, Speaker and End takes its place. A background thread that fails ends alone and no longer closes the app. Only a fixed place name and the exception class are kept.
* **What Android does when Iris is killed in a call.** Measured on Android 15: Telecom keeps the call, gives it to the phone's own dialer and does not come back to Iris until the next call. Iris can still end and mute it. Android ignores its speaker request, so Speaker opens the phone's own call screen, which has a working one.
* **The microphone stays muted when voicemail had answered.** Telecom keeps the mute after the kill, checked every 50 ms while Iris was gone. Iris also writes a note to disk before voicemail answers, sets the mute again when it returns, and asks the owner to take or end the call. The mute never carries into the next call.
* **Only the owner can help.** Without the Phone permission or the phone app role a session would end at once. The watcher then starts nothing and asks Iris every 20 seconds, later every 40. The notification names what is missing and its button opens the answer.
* **A message cut off by a full phone** stays on disk. Iris tries again every half minute while idle until it is saved.
* **Two watchers.** One holds the session, the other waits on a kernel lock and takes over the moment it is free. Each restarts the other. A lock cannot go stale, so there are never two sessions. They never give up. The wait grows from 1 second to 10 minutes and starts again after a session that lasted one minute. A session that was ready and then closed, for example by the phone maker's cleaner, waits 20 seconds at most, because starting clearly works. After thirty such sessions in a row without one good minute the wait grows as well, so there is no endless loop. Before this, several kills in a row led to the ten-minute wait (found by the emulator campaign on 25 Dec 2026).
* **USB debugging must stay on.** When both USB debugging and Wireless debugging are off, Android stops its debugging service and kills everything that service started, detached or not. With USB debugging on, Wireless debugging and Wi-Fi can both be off. Iris checks this and says so.
* **The notification belongs to the process.** "Voicemail is on" is a foreground service of type phoneCall. Android removes it when the process dies, so it cannot claim more than is true. A swipe from recents no longer ends the process.
* **Off for more than a minute is said once,** with the reason and one button. An alarm that does not wake a sleeping phone covers the case that everything is dead.
* **A kill keeps the message.** From the first speech on, a small encrypted note stands next to the recording, and the unfinished block is written every half second. After a kill, everything up to the last whole block becomes a message. End, a second call or a lost permission also keep the verified part. Only Take over discards it.
* **The catalog has a previous copy.** When the current one cannot be read, Iris uses the previous one, adopts recordings it does not know as "Recovered recording" and keeps the damaged file aside. A catalog from a newer version is never replaced.
* **A backup leaves out damaged recordings** and says how many. Before, one damaged message blocked every backup.
* **Iris lets go of its page after a minute in the background.** On the emulator that took it from 76 MB to 28 MB. Without a page open it uses about 10 MB. Swiping Iris out of the recents used to cancel this, and closed screens kept their pictures: 199 MB after ten swipes and still about 100 MB an hour after many. Tidy now cleans up five seconds after a screen has closed, never during a call. After eight swipes Iris is at 29 MB within 13 seconds.

## 0.36 no new features, only fixes

Found on 24 December 2026 by running 0.35 on the Android 15 emulator and by reading the code since 0.34. Each fix has a test that fails on the old code. See [verification 0.36](verification-0.36.md).

* **A finished message outlives the call.** Android can close the call's audio before Telecom says that the caller hung up. The recorder closes at once, then waits up to 0.7 s for that answer. Only a confirmed hangup by the caller keeps the message. Any other loss is refused as before.
* **A finished message outlives the lender.** If `am instrument` dies while a caller is being recorded, the permission cannot be given back. Every block is already checked, so the message is saved. The session still ends, and Iris still ends its process to give the permission back.
* **The older audio state counts for the earpiece and a wired headset.** On the emulator, Android gave some new calls only the older audio state and sent the endpoints seconds later, or not at all while ringing. Voicemail then refused a call that was on the earpiece. Telecom names the route in both, and the actual audio device is still checked during the call. Bluetooth still needs its own endpoint, because its type does not say which device it is. The speaker and unknown routes stay refused.
* **The watcher waits for more.** It does not restart Iris while a greeting is recorded, a save or backup is written, or a file picker opened from Iris is in front. The last one gives way after about two minutes, like an open Iris screen.
* **The notice is withdrawn during a call too.** Iris killed in a call used to leave "Voicemail ready" for up to 45 s. The session still says ready while a message is being finished after the lender died, until that call ends.
* **A failed backup is deleted.** One damaged message stops a backup, and the half that was written looked like a whole one.

## 0.35 owner decision: voicemail restarts by itself

Decided by the owner on 23 December 2026, for app.iris.device only. The phone kills Iris several times a day, and each kill used to end voicemail until the next PC visit.

* The PC start leaves [iris-watch.sh](../iris-watch.sh) on the phone as a detached shell process. It holds `am instrument` open and starts it again after a kill.
* The owner approves once. The approval stores a digest of a random token from that start, the boot count and the time. A restart with the same token skips the approval, never the access check. Stop clears it. A reboot makes it worthless. Any other token asks for approval again.
* This replaces "no stored authorization" for that one case. The token grants nothing by itself: only the adb shell user can start instrumentation at all.
* A restart force-stops Iris, so the watcher needs two idle answers from the app and a last look at Android's call state. When nothing proves the phone is idle, it does not restart. A call that starts within the last moment before the restart can still lose the Iris call screen for a few seconds. That gap cannot be closed from a shell.
* If the lending process dies while a permission is borrowed, Iris waits for an idle phone and ends its own process, because only that gives the permission back.
* Delays grow from 5 seconds to 10 minutes. After nine failures in a row the watcher stops and Iris notifies the owner.

## 0.33 owner decision: Iris Device is a personal build

Decided by the owner on 22 December 2026. **This applies to app.iris.device only.**

Iris Device is for the owner's phone and a few friends' phones. They own these phones, and Developer Options and USB debugging are on. They accept that a PC starts the voicemail session and that a reboot ends it. The goal is greeting and reply recording on normal SIM calls, for many calls per session.

This replaces three older rules for the Device build: one call only, no automatic pickup, and laboratory use only. Older entries below that state those rules are kept as history.

What does not change:

* The ordinary app has no protected permissions, no live-audio code and no live voicemail.
* The route is instrumentation started over ADB, with shell permissions borrowed only for the step that needs them. No root, Shizuku, exploit, accessibility service, loudspeaker, call forwarding or cloud.
* A caller is recorded only after a greeting that says so, followed by the beep. Never a normal conversation, never the room microphone.
* Emergency, conference, VoIP, hidden and blocked callers are never answered automatically.
* Automatic answer is off by default. In 0.33 it was to be built only after manual voicemail passed on a real call. The owner overrode that for 0.34: it is built, labelled **Not proven on a real call**, and left off.
* Automatic answer keeps its choice in preferences, not the library, so the 0.33 code rebuilt as version code 35 can still read every message and greeting.
* Automatic answer does not run while app lock is on. The lock cannot be asked for on an unanswered call, so the phone rings.

The open question from 0.32 about interrupted voicemail is answered for **one case only**: when a second call arrives, Iris saves the verified part marked Incomplete, ends the first call and lets the second ring. Nothing is saved if mute, source, route, permission or disclosure was in doubt. Take over and other interruptions keep today's behavior.

## 0.31 temporary pairing and banking

Allowing temporary pairing changes the setup constraints. It cannot grant protected media to an installed app. The [other projects reviewed](phone-only-setup.md) require ongoing debug authority or a separate privileged identity, and [ICICI identifies Developer Options as a conflict](https://www.icici.bank.in/developer-option). Preserve ordinary phone-only operation with debugging disabled. Offer foreground diagnostics and explicit recovery. No application inventory, secret collection or settings changes belong in the diagnostic flow.

## Baseline

The checkout began on main at 676320623dac682b71562af7462d078d86533540 with a clean worktree. The original SDK build and ten server regression tests passed. The code already included a default dialer, per-endpoint routing, swipe gestures, theme and motion controls, contact management, visual status previews, a carrier inbox and reminders. Reuse those controls and their Android services. A test-only Gradle dependency resolver leaves the SDK application build intact.

## Local product boundary

The previous speakerphone loop used room playback and a live microphone. Its service hooks, audio asset and configuration were removed. The Android server client, sync, monitor, network permission and network configuration were removed. The separate server directory stays for historical regression tests. An earlier server and any carrier forwarding remain the owner's responsibility. They cannot be turned off by this app update.

## Experimental evidence

The supplied report describes a clear personal greeting in 4.4, a completed unplugged greeting in 4.7.2 and stable buffering in 4.8. Default phone selection did not make the 4.9.2 transmission work. A manually approved Bluetooth session in 5.1 produced a greeting and a 10-second reply on one previously prepared phone. The provided 5.2 notes describe variable replies and local management. These are historical observations. They do not establish distribution readiness, live automation, an inaudible room or accurate first-word timing.

The later Iris-5.2-Integration.zip supplied the Java source patch. It passed an index-only check against the original baseline and conflicted with the updated checkout. The [port](iris-5.2.md) keeps the existing application identity, rule editor, encrypted catalog and call owner. The 0.26 port excluded the developer setup workflow, pinned personal audio and the four-second narration. Version 0.26 excludes virtual endpoints from both APKs. The device package integrates the physical adapters. A per-call confirmation and verified mute are required.

## Product choices

* Keep the dialer operational when storage or experimental capabilities fail. No phone state changes during development.
* Keep new greetings user-defined. Earlier visual statuses and text stay in the original preferences. Device-local schedules follow zone changes. Caller-specific speech and unknown callers stay separate.
* Require explicit neutral-default approval and per-clip disclosure confirmation. A duplicate shares audio. A trim or replacement uses a new blob.
* Superseded for 0.29. The default is eight seconds of silence after speech, configurable separately from the initial wait. Do not impose a duration ceiling on caller audio.
* Keep backups portable with a separate passphrase. Require an empty destination to prevent accidental replacement. Use indefinite retention initially and show manual controls for deletion.
* Keep hardware and privacy validation on a separate release checklist. A local write or successful simulation cannot establish delivery.

## 0.27 developer trial

The physical 0.26 test stopped at the app-level MODIFY_PHONE_STATE check. Both archived APKs registered UsbTrial. The 0.26 APK had no instrumentation and expected protected access before pickup. The [comparison and test guide](iris-5.2.md) records the source limits and exact procedure. The developer variant now verifies scoped OS access after a single explicit approval, while the ordinary application stays isolated. The existing ringing controls and encrypted greeting rules replace the lab's separate screens and fixed media. The protected clipboard report excludes the match code and identifying data. A successful local probe cannot establish delivery or hardware privacy.

## 0.29 audio and authorization

Keep the ordinary APK independent of instrumentation. Protect the actual split in manifest and DEX tests. The [platform study](standalone-authorization.md) records why Developer Options cannot authorize a shared SIM voicemail app. Separate owner-requested local media preview from private inbox and live call paths. Use append-only authenticated PCM blocks, activity-based expiry and a recoverable publication transaction. Only a reviewed greeting may lead to reply recording. The [physical checklist](physical-checklist.md) covers the remaining hardware uncertainty.

## 0.30 phone-only boundary

Preserve manual control, authenticated storage and unlimited caller duration. [Public APIs](android-api-compatibility.md) provide no documented complete shared-APK path on the reviewed devices. Keep a [provider selection policy](authorization-architecture.md) with an empty consumer candidate set. Require a real documented interface and physical validation before enabling an adapter. Do not infer support from Samsung or Pixel branding, a carrier mailbox, API 37 labels, Developer Options, pairing or old reports. Offer the optional launcher guide once, allow direct dial intents immediately, keep local playback independent and require a deliberate export for readable greeting copies.

## 0.35 one circle for a ringing call

The owner asked for one control in place of the buttons and the vertical swipe. Down is always Decline, so the setting that turned a downward swipe into voicemail is gone. Its stored value is still read and written so that old libraries and backups stay valid. Actions happen only on release, because a pocket or an ear can touch the screen. A redraw waits for the finger, since voicemail preflight changes the screen while the call rings.

## 0.35 contact pictures

ImageView.setImageURI decodes on the main thread and only catches an IOException. A contacts provider that throws anything else, such as a SecurityException, ended the app while the Phone accounts list was drawn. Portraits now reads every picture on two background threads, up to 16 MB each, and a failure leaves the initials. No crash log exists for the owner's import crash, so this is a proven crash in that area and not proof that it was the same one. Import also lost its list on rotation, and Recents compared every call with every card several times. Both are fixed.

## 0.35 speaker for messages

Until 0.34 a stored message could never use the loudspeaker. The owner asked for a Speaker button that only they can turn on. It covers stored messages outside calls and nothing else: live calls, voicemail in progress and automatic fallbacks still never use the loudspeaker. The question before earpiece playback is gone, because holding the phone to the ear needs no warning.

## Open decision · What should happen to the caller when voicemail is interrupted?

**Status: open. Nothing here is implemented.** This concerns only the Device build and its supervised one-call test.

Today, once the call is answered for voicemail:

* A second call calls `Voicemail.added`, which calls `ActiveMail.abort("Another call arrived")`.
* A lost call screen calls `Voicemail.interrupted`, which calls `abort("Call screen closed")`. A lost route, power change or lock takes the same path from `ActiveMail.check`.
* `abort` stops the worker and disconnects. The caller is cut off in mid-sentence and the unfinished reply is deleted.
* Take over also stops the worker, so everything the caller said so far is deleted, although the call continues.

Failing closed is the safe default: no audio continues without a verified state. The cost is that a caller who heard the notice and spoke in good faith loses the message. The owner sees only a short notice with the reason.

There are two separate questions: may the **recording up to that point** be kept, and may the **call** continue?

| Option | What the caller gets | Privacy and consent | Cost and risk |
| --- | --- | --- | --- |
| 0. Keep today's behavior | Cut off, message lost | Strongest. Nothing unfinished is ever stored. | Loses real messages. Simple and tested. |
| 1. Save the verified part, then hang up | Cut off, but the message up to the interruption arrives | Consent covers this audio: it was spoken after the notice and before the event. Only blocks that passed both route checks may be kept. The block in progress is dropped. | Needs a new save guard, because `saveGuard` rejects a second call and a locked phone. Mark the message as incomplete. |
| 2. Option 1, plus a short spoken apology before hanging up | Knows what happened | No new recording. | Needs the call route at the moment it is least certain. A second incoming call may own the audio. Not recommended. |
| 3. Let the second call ring and keep recording | Finishes the message | The recording must never contain the second call. Telecom may move audio when the owner answers. | Highest risk. Needs handset evidence that caller audio stays separate for each call. Not recommended now. |
| 4. Tolerate a short loss of focus, for example two seconds, while the route stays verified | A notification shade or volume panel no longer ends the message | The owner may not see the recording screen for that time. The phone stays muted. | Focus loss is also how Iris notices another app on top. Lock, screen-off, route and permission changes must still stop at once. |
| 5. On Take over, save the part before the takeover | Continues live, and the message part is kept | The most sensitive case. The caller agreed to leave a message, not to have a conversation recorded. Capture must be released and verified before the owner is unmuted, as today. | Ask the owner afterwards: Keep or Delete, with Delete as the default. Never add audio from after the takeover. |

Rules for any option: no recording after takeover or an ordinary answer, no loudspeaker, no automatic pickup, no saving after the caller declines, and the disclosure text must match what is kept. If partial messages are kept, the notice should say that a message may be saved even if the call is interrupted. The legal position differs by country and needs advice before release.

**Recommendation for discussion:** option 1 for a second call and lost focus, because the audio was given with consent and losing it harms both people. Then option 5 with an explicit Keep or Delete question. Consider option 4 only after a handset shows how often focus is lost by accident. Leave options 2 and 3 out.

**The team needs to decide:** whether partial messages may be kept at all, what the notice says, whether locking the phone counts as a reason to delete, and who checks this on a phone.
