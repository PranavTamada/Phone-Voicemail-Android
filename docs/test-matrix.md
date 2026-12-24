# Validation matrix

## Automated checks without a phone

| Suite | Coverage | Limits |
| --- | --- | --- |
| test.ps1 | Priority and ties, contacts, groups, overnight windows, exceptions, SIM filters, date ranges, expiry, calendar edges, time zones, DST gap and overlap | Deterministic synthetic inputs |
| test.ps1 | Call identity, duplicate rings, competing calls, ordinary pickup, true reject, timeout, loss of capability, mute, lock, private route, takeover, clean partial and empty replies | No real Telecom transport |
| test.ps1 | PCM framing, first samples, VAD, 7.98 and 8 second pauses, initial wait, extended pauses, until disconnect, no reply duration cap, WAV trim and header validation, adaptive capacity, short and zero writes, no replay, clustered underruns, buffer shrink, owner revision and route loss | Thresholds require acoustic tests |
| test.ps1 | Catalog v1–v3 upgrade, fresh reopen, wrong key, damaged data, interrupted backup, restore, retention, protection, contact identity, export and deletion | JVM AES provider, synthetic files |
| test.ps1 | 25 developer sessions spanning consent, expiry, competing calls, RX verification, clean disconnect during a read, silence, manual save and encrypted publication | Virtual clocks and synthetic PCM |
| test-views.ps1 | Downloads pending publication and rollback, byte-exact WAV import, 5.1 and 5.2 migration, invalid formats, endpoint mapping and downlink constraints | Test provider and direct policy checks |
| test-views.ps1 | Dock, Settings, mocked Telecom controls, answer, decline, compact controls, recreation, legacy import, matching, device packaging, shared inbox and contact reply, no private route, favorite, pin, export prompt, bin, restore and unavailable key | Robolectric APIs 34 and 35 and an injected test storage key |
| test.ps1 | Test expiry, revocation, non-overlap, cancellation, route, mode, second ring, no replay, stalled work and cleanup failure | Anonymous host permission adapter |
| tools/test-start-voicemail.ps1 | Fake adb: start, several phones, refused and unauthorized phones, stop, in-place install, refused update, never during a call. |
| SessionPermitTest | Twenty calls in one session, one permit per call, expiry, lost access, failed release ends the session. |
| test-views.ps1 | Secure diagnostics, copy redaction, owner cancellation and manifest plus DEX isolation | No real UiAutomation delegation |
| test.ps1 · LongAudio | 32 MiB heap, 10–3600 seconds, six rates, peak bins, recovery, partial save, corruption, trim, export, RF64 header and portable restore | JVM measurements only |
| test.ps1 · ProviderTest | Seven readiness classes, missing scope, native and public priority, no eligible adapter and fresh selection | No real OEM integration |
| test-views.ps1 · OrdinaryViews | Six visible pages with no unsupported authorization offer, skip, progress, debugging off, role loss, diagnostics, Bluetooth removal, direct dialing, permission deferral, stale snapshot rejection, preview, export and redaction | Separate ordinary JVM on API 34 and 35 |
| test-views.ps1 · IrisViews | Simulated expiry, incomplete cleanup, hostile text redaction, instrumentation loss while bound, stale provider, replaced Bluetooth endpoint and pending route | No actual reboot or radio |
| test.ps1 · NoiseTest | Quiet steady caller, noise after speech, empty and noisy empty calls, clicks, pauses, a softer second speaker, lost packets and a 30-minute reply | Generated noise and levels, no real phone line |
| test.ps1 · RecoveryTest | Damaged, truncated and missing pending audio, damaged ready record, wrong and temporarily failing key, low storage, repeated opens and a save after an interrupted save | JVM files and an AES test key |
| test-views.ps1 · call screen | Proximity by state, output, hardware support and voicemail ownership. SIM picker choice, cancel, rotation, call end and empty list | Shadow Telecom and wake lock |
| build.ps1 | Packaging, alignment and debug signature verification | No device installation |
| Historical server tests | Original backend regression suite | Disconnected from the Android app |

The host demonstration creates a synthetic greeting, schedules a matching contact, runs the state sequence, feeds test PCM, reopens the encrypted store, checks object identity, reads the waveform, exports WAV bytes and deletes the message. The view suite also reads the player source and rejects playback when a private route is absent. Listening quality, actual storage providers and real Keystore behavior remain unverified.

## Later physical-device checklist

The 0.26 handset denial was reported by the owner. The 0.27 terminal report is analyzed in [the diagnosis](0.27-root-cause.md). The owner reported successful 0.28 no-call preflight. No physical steps were run for 0.31 or 0.32. Follow the [device checklist](physical-checklist.md). Obtain separate authorization and participant consent before device or live-call testing. Use only the [authorized device procedure](iris-5.2.md) for physical tests.

- [ ] Verify install identity and upgrade safety with a disposable synthetic library. Test Android 10, 14, 15, 16 and 17 across several manufacturers.
- [ ] Exercise default phone selection, ordinary inbound and outbound calls, actual answer and rejection, missed calls, SMS rejection, hold, swap, merge, DTMF and dual-SIM account changes. Exercise emergency exclusions only with controlled simulated inputs.
- [ ] Inspect notifications, silent mode, DND, lock and unlock, rotation, killed process, reboot, role loss, permission revocation, media focus and competing microphone behavior.
- [ ] Test each headphone, car, watch and Bluetooth endpoint separately. Disconnect mid-preview and measure any fallback. Check wired and Bluetooth routing, focus interruption and media resumption.
- [ ] Import exported legacy and variable-length WAVs from local storage. Check byte equality, unknown caller, Downloads publication and cleanup on an interrupted export. Preserve the source and verify recovery before retiring any old installation.
- [ ] Record, import, preview, trim and replace audio with several local speech engines and file providers. Verify missing voices and invalid codecs. Test a large library, memory pressure, low battery, low storage and interrupted writes.
- [ ] Check Keystore persistence, biometric and credential fallback, backup integrity, wrong passwords, recovery on a second test device and explicitly exported files.
- [ ] Inspect light and dark themes, font scaling, TalkBack, hardware back gestures and frame pacing.
- [ ] Only in a separately authorized research environment, independently measure caller delivery, actual downlink, muted owner, room leakage, echo, clipping before and after the beep, quiet starts, noise, long pauses and disconnect ordering. Use agreed first and last words. Never log identifying information.
- [ ] Validate capture release before owner speech, private monitoring route loss and maximum duration independently during supervised takeover testing. Automated pickup and locked operation remain disabled.

## 0.36 fixes

Host and view tests, and simulated calls on the Android 15 emulator. No real call.

| Case | Expected |
| --- | --- |
| Call audio closes, then Telecom confirms the caller's hangup within 0.7 s | Message saved |
| No confirmation, a later one, or an owner's choice | Refused as before |
| `am instrument` dies while recording | Message saved when the caller hangs up, then the session ends |
| Only the older audio state arrives, earpiece or wired | Voicemail may answer. The endpoints arriving later are not a route change |
| The same with the speaker, Bluetooth or an unknown route | Refused, the phone rings |
| Watcher asks during a greeting recording, a save, a backup or a file picker | Wait |
| Iris is killed during a call | "Voicemail ready" goes within seconds, the call stays |
| Backup meets a damaged message | No file is left, and the message says so |
| Two calls, one held | Swap works |
| Session starts or dies while the Voicemail page is open | The line changes within a second |

## 0.35 voicemail stays on

PC tests with stand-ins for Android and the phone's shell. Not tried on a phone.

| Case | Expected |
| --- | --- |
| `am instrument` dies while idle | Noticed in under 15 s, no crash, "Voicemail off", calls still ring and answer |
| It dies while a permission is borrowed | Iris ends its own process once the phone is idle |
| Iris is killed or swiped away | The watcher waits for an idle phone and restarts it |
| Restart with the approved token | No approval, no screen, full access check |
| Wrong, missing or malformed token, or another boot | Approval needed |
| Ringing or active call | No restart |
| No proof that the phone is idle | No restart |
| Stop on the phone or the PC, also between restarts | Token cleared, watcher ends |
| Many failures in a row | The watchers keep trying, at most every ten minutes. Off for a minute is said once |
| Many kills in a row while voicemail works | Back within a minute each time. Slower only after thirty without one good minute |
| Hang up, decline and cancel, 12 rounds | Session stays ready |

## 0.37 calls survive everything else

PC tests with stand-ins, then the real app on the Android 15 emulator. Not tried on a phone.

| Case | Expected |
| --- | --- |
| Voicemail throws at every question | The call rings, is announced, answers, declines and ends |
| Caller data of the wrong type | The same |
| The call screen cannot be drawn | Plain screen with the same buttons |
| Iris killed in a call | Call goes on. Screen returns with End and Mute. Speaker opens the phone's own call screen |
| Iris killed while voicemail records | Microphone stays muted, Take call or End, message kept up to the kill |
| Either watcher, the session or both killed | Back by itself, never two sessions |
| Everything dead for a minute | One notification with the reason and Turn on |
| Service restarted by Android without a session | No "Voicemail is on" |
| Catalog missing or damaged | Previous copy, unknown recordings adopted, damaged file kept |
| One damaged recording | Backup written without it, and the number is said |
| Iris left open in the background | Page freed after a minute and drawn again on return |

## 0.35 call screens

PC tests with a simulated call at 320x480, 360x640, 360x740 and 640x320 dp, up to 2x text. Not tried on a phone.

| Case | Expected |
| --- | --- |
| Drag 72 dp or more up, down, left, right, then lift | Answer, Decline, choose a text, voicemail |
| Short, diagonal, returned to the centre, cancelled or second finger | Nothing |
| Drag that starts outside the circle | Nothing |
| Voicemail not ready, or no texts for this call | Dimmed, gives the reason, the call keeps ringing |
| Call or voicemail changes during a drag | The drag survives, the screen redraws after it |
| TalkBack | Four actions, and a list on a double tap |

## 0.35 contacts

PC tests with 2,000 synthetic contacts, a quarter without a usable name, and pictures of which some are damaged, missing or refused. Not tried on a phone.

| Case | Expected |
| --- | --- |
| The contacts provider refuses a picture | Initials stay. 0.34 crashed here |
| Rotate while contacts are read, or with rows chosen | The list and the choice come back |
| Import all 2,000, show more, rotate | All cards saved, no crash |
| Contacts and pictures | Never read on the main thread |
| Phone contact picture | List, contact page, Recents and calls |
| Iris photo and phone picture | The Iris photo wins |

## 0.35 listening

PC tests with a stand-in audio track. No sound was heard.

| Case | Expected |
| --- | --- |
| No headset | Earpiece, no question |
| Android routes to the loudspeaker although the earpiece was chosen | Silence only, then stop |
| Speaker on, off, during playback | Same message continues on the new output |
| Leave Iris with Speaker on | Remembered, but a headset connected since stays private |
| Quiet recording | Raised, at most 18 dB, never clipped, file unchanged |
| Loud recording | Unchanged to the bit |

## 0.34 automatic voicemail

PC tests with stand-ins. Automatic voicemail also worked on live calls on 23 December 2026.

| Case | Expected |
| --- | --- |
| Off (default) | Rings |
| 10, 15, 20, 25 s, unknown value | Answers at the chosen time, unknown means 20 |
| Answer or Decline before the time | The owner's choice, no voicemail |
| Answer or Decline after voicemail asked to answer | The owner's choice; answering releases voicemail unmuted |
| Caller hangs up | Nothing happens |
| Second call, before or after the claim | Voicemail gives way |
| Locked screen | Answers |
| Session ended, setting turned off, app lock on | Rings |
| Greeting without recording notice, or no library | Rings |

## 0.37 pages

| Case | Expected | Checked with |
| --- | --- | --- |
| Voicemail turned on with something missing | Switch stays off, the first missing thing is named, its step opens | PC and emulator |
| Session starts or dies while the page is open | Switch and text follow within a second | PC and emulator |
| One hour, until a time, every week, over midnight, over the end of the week | Answers only then | PC, with the real clock classes |
| Time over while the phone rings, clock set back | Keeps ringing | PC |
| Setting from an older version | Still on, as Always | PC and emulator |
| Greeting recorded, named, ticked and used on one screen | In use at once. Without the tick callers cannot leave a message | PC and emulator |
| Four tabs, Status under Advanced, Back | Returns to where Settings was opened | PC |
| 320 dp wide with 1.3 text, and 1.5 text on a normal phone | Nothing cut off, targets at least 48 dp | PC and emulator |
| Dark and light theme | Readable | Emulator, by eye |

## 0.37 call screen

| Case | Expected | Checked with |
| --- | --- | --- |
| Dialing, connected, on hold | Mute, Keypad, Speaker, More and End never move. Nothing that does not apply is shown | PC and emulator |
| Two calls, then swapped | Same order, the active one is marked. Swap, and Merge only if possible | PC and emulator, Merge on the PC only |
| Conference | People, with only the actions the network allows | PC |
| Speaker without and with a headset | One tap, or a list | PC |
| Voicemail stages | Take over and End never move, no third button | PC and emulator |
| End while recording, then once more | Message saved, then the call ends at once | PC and emulator |
| Ringing with the call screen open | No banner over the circle | PC and emulator |
| Screen does not appear, or is left | Banner with Decline and Answer | PC and emulator |
| Locked or dark phone | Everything at once | PC and emulator |

## 0.37 built-in starter

| Case | Expected | Checked with |
| --- | --- | --- |
| Setup from nothing | One missing step on each screen, right settings page | Emulator |
| Wrong code, closed pop-up, old port still announced | Clear message, or the open pop-up is used | PC and emulator |
| Start with and without "Allow one tap" | On within seconds, port closed, Wireless debugging off | Emulator |
| Wi-Fi off after the start, then Iris killed | Comes back | Emulator |
| Phone restarted without Wi-Fi | "Calls work normally…", one tap, no new pairing | Emulator |
| Start without Wi-Fi | Says so, and the notice stays | PC and emulator |
| Phone forgot the pairing | Asks to pair again | PC, against a server that hangs up. The emulator accepts every key, so a real phone must confirm it |
| Any other address, name or port | Refused before a packet leaves | PC |
| Network code outside LocalAdb | build.ps1 stops | PC, tools/test-network-guard.ps1 |
| Another app opens the setup page | Page opens, nothing starts | PC |
