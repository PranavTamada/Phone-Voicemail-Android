# Iris 0.23

## Acoustic auto-answer experiment

This test needs two phones for one ordinary voice call. Only the Realme runs Iris. There is no forwarding, server, second SIM in the Realme, or root requirement. The caller may incur ordinary call charges.

1. Install this signed test update and select Iris as the default phone app. Allow notifications and, if Android asks, enable full-screen incoming calls.
2. Disconnect headphones, car audio and Bluetooth headsets. Turn off silent mode and Do Not Disturb. Set media volume to a comfortable, audible level. Leave the Realme on a table in a quiet private room. Use another room for the caller so you can distinguish sound heard through the call from sound traveling through the air.
3. Open Settings > Acoustic auto-answer. Enter the consenting caller's full number. Start with Test tones, a 10-second delay and 70% playback. Tap Arm once and confirm. Do not use the forwarding switch under Greeting only.
4. Call the Realme from that number within ten minutes. Leave the call unanswered. Iris should answer, switch the call to speakerphone, play five notes over five seconds, then disconnect. Ask how many notes the caller heard. Check the last test result in the same settings dialog.
5. If the tones pass, try speech. Import a short audio clip under Settings > Greeting only or record a status greeting. Return to Acoustic auto-answer, choose Saved announcement or Current status recording, and arm again. A paired server can sync the saved announcement or status audio. Test tones need no file or pairing.

Only the next matching incoming audio call is eligible. Trusted, Family and spam-listed numbers are excluded. Other numbers ring normally. Manual answer or decline cancels the pending test. Tap the test control while ringing to cancel or use Disable in settings before a call. During playback use End call to stop. Check that the call really ends, especially if Iris or Android reports an error.

The microphone is live while the call is answered. The caller may hear conversations, and anyone nearby may hear the caller. Caller ID is not authentication. Use only in a controlled setting. Iris does not record the caller. Echo cancellation, media ducking, device routing, Jio call timing or OS restrictions may prevent remote playback. The playback result is local only. This experiment cannot verify what reached the other person.

## Previous release 0.22

Install Iris-0.22.apk over the earlier test build. The signature matches 0.19. This release combines the 0.20 through 0.22 roadmap. No account or call forwarding changes happen during installation.

## Play one greeting without taking a message

1. In Settings > Greeting only, import a supported short clip (for example MP3 or PCM WAV, 0.25 to 30 seconds), copy an existing status recording, or record a new one. Preview the result. Import converts it locally to 8 kHz mono PCM.
2. Choose Enable for all callers. This one recording is public to everyone routed to the service, including unknown callers. Do not include private details. The switch overrides the normal status and caller rules on the server. Turning it off restores normal voicemail handling.
3. For real calls, the forwarded destination still needs Asterisk and the matching Iris server. Update both the API and answer.py together, restart the API and confirm that the inbound dialplan invokes the updated executable. Use the same IRIS_DATA directory for both. The phone needs to reach the paired API to publish changes. Check the status inside Greeting only and test the destination before enabling carrier forwarding. An older, unreachable or unpaired server can continue using previous rules.
4. In this mode the server answers, plays the file and hangs up. It never opens the voicemail recording or live monitor. Missing audio causes a hang-up. This does not change Jio's carrier voicemail settings. Stock Android cannot send a local media file down an ordinary SIM call through Iris. Local preview plays only on this device.

## Phone

- Make Iris the default dialer and allow contacts and notifications. Caller names use Iris cards, Android call details and a device contact lookup. Unknown numbers can still show as numbers. View the Android call log in Recents > Android call history. The original local history is separate and capped at 150 calls.
- The keypad matches phone digits and T9 names. Call preferences includes optional caller announcements and SIM selection when multiple calling accounts are available. Android controls emergency calls. Use Decline with SMS on supported incoming calls to select and send a response. Carrier SMS charges may apply.
- In People, open Caller reputation to mark a number as spam, trust it, or block it with Android. Use Settings > Blocked numbers to manage the system list. No public reputation service is contacted. Three short missed incoming calls under 12 seconds from a number trigger a local warning. Connecting a call clears that counter.
- Callback reminders are approximate. A connected call with the number cancels the pending alarm. Alarms do not persist across a restart.
- Quiet mode silences the ringer for busy Iris statuses. Trusted contacts and Family can bypass Iris quiet mode by calling again within three minutes. It cannot bypass Android Do Not Disturb, blocked numbers, carrier forwarding or the device's silent mode. Automatic Do Not Disturb and car-mode statuses are local, evaluated when Iris resolves status, including on incoming calls. Car mode means Android UI car mode. It does not infer motion. Manual statuses take priority. The forwarded server continues to use the synced schedule and manual rules.

## People

- Use + to save in the native phone or Google account editor, create an Iris-only card, or review duplicate numbers. Import the new numbers you want in Iris. The Phone profile action shows linked numbers, email and other saved fields. Edits through the native editor go to the selected account. Android handles Google synchronization. Local nicknames and Iris photos stay private to Iris. Reimport new numbers and relink replaced contacts when necessary.
- Duplicate review links selected raw contacts using Android contact aggregation. It does not erase source records or perform a cloud-wide merge. Grant write access only for this action. QR and vCard sharing support the current number or all numbers and email addresses from a linked profile. Check the preview before sharing.
- Build requires the Android SDK described below and network access on first build for the pinned ZXing Core 3.5.3 dependency. The build checks its SHA-256. Apache 2.0 license and attribution are packaged in app assets.

## Verification

Signed APK upgrade, simulated incoming calls with device-only contacts, Android call log, T9, phone profile, QR display and stereo MP3 import were checked on an Android 11 emulator. Ten Python tests passed including simulated Asterisk commands and greeting upload. Physical dual SIM, SMS delivery, contact-provider behavior on Realme, live Asterisk forwarding, Bluetooth and 120 Hz remain unverified for this build.

## Previous release 0.19

## Call audio output

During a connected call, tap Audio between Mute and Keys. The button follows the selected route. Select Earpiece, Speaker, a wired headset or Bluetooth when offered by Android. The list updates as devices connect or disconnect. Only routes available for phone calls are shown. If a headset is missing, check the Phone calls setting for that device in Android Bluetooth settings.

Android 14 and later use the individual call endpoints supplied by Telecom. Earlier versions use the supported call audio routes and expose Bluetooth as one option. A checkmark indicates the route confirmed by Android. An unsuccessful switch keeps the last confirmed selection and shows a message. Call preview simulates earpiece and speaker only. No Bluetooth scanning or additional permissions are required.

## Previous release 0.18

In People, tap Update names to link existing cards to phone contacts. Select the changes you want and tap Link & update. New imports follow phone name changes automatically.

## Previous release 0.17

Settings > Preview incoming call and Preview photo card show the expanded orbit on full-size ringing screens. Ethereal uses 144 particles. Immersive uses 196. Both include 12 bright trails on four planes. The central area fades foreground sparks over faces and initials. Minimal and Still keep the orbit off. The animation stops when the call is answered or the screen loses focus. No new permissions.

## Previous release 0.16

Settings > Theme includes the original three choices and eleven new dark and light pairs. Each swatch shows the original four colors. Text and icon tones are adjusted for contrast and vivid fourth colors appear as reflections. The new themes use the palette for status lighting unless a custom status color was saved.

The top-right and bottom-left cuts are 45 degrees. Settings > Motion intensity controls corner lighting, press depth, settling and edge traces. Use Ethereal or Immersive for the full effects. Android animation settings still apply. Settings > Preview photo card uses a sample image. Swipe up or down in the preview to test gestures without placing a call.

## Performance check for 0.16

The app requests the fastest supported same-resolution refresh mode up to 120 Hz. Android controls the actual display rate. The photo preview reuses cached glass, particle sprites and tapered trail meshes. The mesh renderer preserves the projected 3D orbit and depth ordering.

Android 11 emulator at 540 x 1206 and 60 Hz using SwiftShader. Three five-second photo preview samples in Electric Cobalt. For each, the last 120 valid gfxinfo frames used SwapBuffers minus SyncStart. Median render-thread interval was 14.20 ms before the trail change and 4.74 and 4.79 ms afterwards. SurfaceFlinger presentation intervals had a 95th percentile of 31.12 ms before and 32.86 and 32.79 ms afterwards. The render-thread improvement did not resolve uneven presentation. These are emulator data only. Use Measure-Iris.ps1 with an authorized device for hardware results. Earlier hardware measurements below refer to older builds.

## Motion

In Settings → Appearance → Motion intensity, choose Still, Minimal, Ethereal (default), Immersive or System. Android’s disabled animator scale takes precedence. Still keeps essential direct manipulation and playback indicators. System follows Android animator timing and uses minimal transitions at reduced scale. Immersive increases movement and press depth.

Swipe horizontally across the main pages or tap the glass dock. Swipe right on contact details or settings to return. Pull down at the top of the inbox to check a paired mailbox, or check device voicemail when available. For calls, swipe up to answer or down to decline. Releasing before the threshold returns to ringing. Settings → Preview incoming call is a safe way to practice. Accessibility actions remain on the hint.

A removed message can be restored for 6.5 seconds using Undo in the current activity. The app hides that message immediately and delays deleting its local audio. Removal does not change the original on the server or device voicemail provider.

## Motion changes and limits

* The original short monogram entrance now leads into continuous counter-moving light traces while the incoming window has focus. A photo or compact layout uses moving swipe cues instead. Answer and decline keep the 96 dp threshold. The caller name and number transition as one group.
* The call timer rolls changed digits. The keypad animates inserted digits. A bookmark fills when saved. The player follows display frames with a 125 ms media clock correction, and row expansion uses clipping and translation. The recorder shows real signal levels inside a square progress frame.
* Status cards have distinct light paths. Contact photos respond to scrolling. Theme changes use a rectangular wipe. Main-page back gestures support Android 14 progress events when the system provides them.
* Glass uses gradients, moving highlights and supported platform blur. Full optical refraction, live blur behind every control and custom system dialogs are outside this build. The launcher mask and OS permission prompts remain system controlled. Navigation reuses selected views as described below.
* Iris requests the highest advertised same-resolution mode near or below 120 Hz when above 90 Hz. The system decides which refresh rate runs. No global refresh settings change.

## Photo cards

Settings > Preview photo card opens a sample call. To see a saved photo, open the contact editor and choose Preview incoming call. The background decoder centers a square crop without changing the stored photo. A cached glass tile sits between two depth passes of the orbiting particles. Animations run while ringing in Ethereal, Immersive or full-motion System mode with Android animations enabled. Short screens and large type switch to a simpler layout. The card remains after answering while the particles stop.

The bundled sample photo and the crop shown in the screenshots are resized versions of [Fronalpstock, Switzerland](https://commons.wikimedia.org/wiki/File:Fronalpstock_big.jpg) by Hannes Röst. The photo and its derivatives are licensed under [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/).

## Compact keypad and conference calls in 0.15

The keypad sits above the bottom bar. At standard font scale each row is 58 to 64 dp high. Tap backspace on the right of the number to erase one digit or a selection. Hold it to clear the field. During a call, Keys transmits each tone immediately, so those tones cannot be erased.

When Android permits another call, choose Add call, enter the second number, and tap Call. When the second party answers, tap Merge if Android offers it. If the provider exposes a conference, Iris shows its conference state and the connected line count when available. End conference disconnects that group. Availability depends on Android Telecom, the phone and the calling service. Iris does not join audio streams locally.

To practice, choose Settings > Preview incoming call, swipe up, then choose Add call, enter sample digits, tap Simulate call and tap Merge. No phone call is placed by that preview.

In Android 11 emulator testing, the system dialer service received a simulated incoming call. The second call placed through Android Telecom put the first on hold. The emulator listed both lines as active after Merge and cleared both after End conference. The preview, single-digit deletion, long-press clear and an enlarged font were also checked. A physical Jio call was not tested.

## Earlier design and testing in 0.14

The continuous swipe guide replaces the previous bottom strip. It supports swiping anywhere, haptics at the existing 96 dp threshold and accessibility actions. Releasing early cancels. The in-call preview has local-only mute, speaker and keypad controls. Settings, the dialer and the in-call keypad share the glass treatment. The gallery uses cropped screenshots from the Realme.

The Realme GT Neo 3 (Android 14) was in 120 Hz mode. The 0.14 photo preview had 2,180 deduplicated presentation intervals with median 8.29 ms, p95 8.36 ms and seven gaps over 12.5 ms. Android gfxinfo separately counted seven missed deadlines out of 2,178 frames (0.32%). These measurements are from the steady-state ringing preview before the final swipe overlay and compact layout fixes. That fix hides the directions while dragging and keeps a cancelled swipe on its original side. The final APK was checked using the Android 11 emulator, including a landscape decline, short swipe cancellation, and answer. The silent video is a 30 fps export from the emulator, not a performance measurement. The numbers do not measure the drag or a live call.

## What your Jio SIM can do

Open Inbox → Device voicemail → Check now. On a fresh install, Android may ask you to select Iris as the default phone app before you can query device voicemail. Enable notifications for incoming calls. On Android 14, check full-screen alerts under Settings → Phone app.

Iris can play recordings that your carrier or another authorized voicemail service has already made available through Android. The check is read-only. The optional refresh switch listens for changes while Iris is open and checks again when Iris returns to the foreground. It can be turned off at any time. A blank result means there is no visible audio in Android's inbox. It cannot determine whether your carrier stores messages elsewhere.

This build cannot act as a cellular answering machine on a stock Realme GT Neo 3. The default phone role allows call controls. Injecting a greeting and capturing the other person's voice require special system access. The Android microphone permission is used for recording your own greeting. Iris never changes your forwarding settings or sends a draft on your behalf. Any existing carrier forwarding will remain until you change it separately.

Status-based greetings work as a local preview. An optional connected answering service is required for a caller to hear them on a phone call. The automated voice service documented below needs a compatible incoming destination, hosting and setup. It has no guarantee of zero cost. It is not enabled by this update.

[Android voice capture rules](https://developer.android.com/media/platform/sharing-audio-input) · [Android voicemail provider](https://developer.android.com/reference/android/provider/VoicemailContract.Voicemails) · [Jio forwarding](https://www.jio.com/help/faq/mobile/services/hd-voice/what-is-call-forwarding-service/)

## Mailbox monitor (experimental)

The phone-only setup cannot receive forwarded Jio calls. On an active Jio plan, forwarding itself is free. Jio requires an eligible destination other than your own number. Only use a destination you control and have verified.

After pairing with the updated Iris server, open Inbox → Monitor voicemail. A loopback connection is labelled Test monitor. Set IRIS_TEST_AUDIO=1 on the API for controlled test streams. Keep Iris in the foreground. The app waits up to two minutes for one new or ongoing recording. It plays recent audio through your media output, so use headphones for privacy. Stop closes the listener, leaving the recording on the server. Ending the recording triggers an inbox refresh. There is no automatic notification, call takeover or real-time transcription.

Deploy api.py, iris.py and answer.py together. The authenticated GET /live endpoint reads standard 44-byte header PCM WAV from the same single-owner IRIS_DATA directory as the answering process. The greeting includes a recording and monitoring notice. Streaming latency and file availability depend on Asterisk buffering. If the server only exposes a file after hangup, live monitoring will not work. Confirm the destination, notice, recording and delivery with a consenting test caller before relying on forwarding. The server tests use simulated audio. A live Jio route has not been tested.

## Import phone contacts

Open People → Import phone contacts → Choose contacts. Allow Contacts access if requested. Select individual numbers or Select all, then Import. The list includes Google contacts already synced to this phone and other visible device contacts. Iris saves each selected name, number and Android contact ID locally. It does not copy photos or write to Google. Add photos from a card’s Edit option. Repeating the import skips existing matching numbers. The full address book is searchable even when only the first 60 results are displayed.

### Updating names

After changing a name in Google Phone or Google Contacts, wait for the edit to reach this device. Iris checks linked names when it opens, watches the Android contacts provider while visible and checks a linked caller when a call arrives. Contacts permission is required. Updates are one-way and leave Iris photos, favorites, phone numbers and greeting rules intact.

For cards created before 0.18, use People > Update names. Existing links refresh first. The review list offers unlinked cards with one matching phone contact. Changed names start unchecked. Numbers shared by multiple unlinked phone contacts are skipped. Missing contacts stay in Iris. If a phone contact was recreated, review and relink it using Update names.

Editing a name in Iris makes it a local nickname until you explicitly link it again. Changing only the photo keeps the link.

## Ethereal controls

* Inbox, status, greeting and contact buttons use smaller tinted surfaces that follow the selected theme. Tap areas remain at least 48 dp for standard buttons.
* Swipe up anywhere to answer or down to decline. The ringing screen and alert have no Answer or Decline buttons. Tap a notification to open the call. TalkBack users can choose Answer call or Decline call from the swipe hint’s accessibility actions. Open Settings → Preview incoming call to try the gestures. Select the phone app through Android settings to return to your earlier dialer.
* Use + in the inbox to import audio. Tap a waveform to seek. The Settings page still includes optional local missed-call drafts. The system share sheet is only used on request. No specific messaging app is required.
* Iris stores contacts, photos, local recents and settings on the device. Pairing a server is separate and optional. Only pair with a server you control. It will receive the rules, assigned numbers and custom recordings as described below.

## Optional local server test

Use a development device with ADB or an emulator. From the extracted source folder on Windows, in PowerShell, with Python 3.12 and Android platform tools installed, run the following. The server binds only to the PC's loopback address.

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r server/requirements.txt
.\.venv\Scripts\python.exe -B server/test_iris.py -v
adb reverse tcp:8787 tcp:8787
.\.venv\Scripts\python.exe -B server/local_demo.py
```

Open Status → Voicemail server. Enter http://127.0.0.1:8787 and the key from server/demo-store/pairing.key. Keep this file private. Tap Pair & sync. A synthetic test recording appears in Voicemail. Change a status and inspect server/demo-store/rules.json locally. This is an isolated test and does not connect to the telephone network. Unpair, stop the console with Ctrl+C and run `adb reverse --remove tcp:8787` when finished. Never put demo-store in a shared archive.

## Optional private answering service for Jio

Jio describes no-answer, busy and unreachable forwarding to a 10-digit destination. Keep unconditional forwarding off so your SIM rings first. Obtain an Indian incoming number you control from a provider that explicitly accepts this use, supports Jio-forwarded traffic and can deliver it to your Asterisk installation over a supported inbound trunk. Confirm number format, KYC eligibility for personal service, charges, and whether the original caller ID is preserved. A provider limited to a hosted dashboard with no inbound trunk will need a separate integration. No number or provider is included. Do not forward calls to any number supplied by an unsolicited caller.

Before changing anything, record previous settings. Test the destination directly and confirm an actual greeting, tone, hangup and audio retrieval. Then use Jio's supported forwarding settings for **No answer** only. Add **Busy** separately if you want to test declines. Declining is not guaranteed to signal busy. Test from multiple numbers, including an unassigned one. If conditional forwarding or original caller ID is unavailable, keep neutral responses. To reverse the change, disable only the options you enabled and restore prior settings. Changing dialer or unpairing does not stop carrier forwarding.

[Jio forwarding types](https://www.jio.com/help/faq/mobile/services/hd-voice/what-are-different-types-of-call-forwarding/) · [Jio deactivation](https://www.jio.com/help/faq/mobile/services/hd-voice/how-can-i-deactivate-call-forwarding-service/)

## Optional server deployment for an administrator

Use a private Linux host with Asterisk, inbound-only provider trunk, Python 3.11 or newer, system time zone data, eSpeak NG and SoX. The API and local Asterisk AGI script share the same directory. Do not expose the raw HTTP port or Asterisk management to the internet.

* Copy the contents of server/ to /opt/iris. Give the Asterisk service user read access and make answer.py executable with Unix line endings. Keep code and the virtual environment administrator-owned. Create /var/lib/iris owned by the Asterisk service user with mode 0700. Use a filesystem with enough space for recordings and a restrictive umask.
* Create /opt/iris/.venv and install requirements.txt there. Install the included iris-api.service after reviewing paths and service account. Set IRIS_DATA=/var/lib/iris in the **Asterisk service environment as well**. The AGI uses system Python and its standard library. Confirm the Asterisk user can run espeak-ng and sox and read the generated WAV files. Use extensions.conf.example only for the intended inbound DID. Adapt the exact number to the trunk and test in an isolated context. Do not add outbound dialing.
* Run api.py with the virtual environment through the service. Put an HTTPS reverse proxy with a trusted certificate in front of 127.0.0.1:8787, ideally reachable only over a private VPN. Preserve the Authorization header and disable request-body logging. The app expects the HTTPS origin without a path. Pair using the generated /var/lib/iris/pairing.key or an independently provisioned high-entropy IRIS_TOKEN. A key gives access to all recordings and rules. Rotate after exposure. Do not place provider credentials on the phone.
* The API accepts authenticated PUT /rules, PUT /voice/{sha256-of-status}, POST /preview with a JSON caller field, GET /messages, and GET /audio/{message-id}. Pairing and manual sync publish phone rules to the server. Changes upload when paired. Failed changes require another Sync. The server evaluates its last received schedule at call time even when the phone is offline. The phone fetches messages on a fresh inbox launch or manual sync. No push delivery.
* By default the AGI discards caller IDs. Confirm the original caller ID on test forwards with the trunk operator before setting IRIS_TRUST_CLI=yes in the Asterisk service environment. Otherwise everyone gets the neutral greeting. Caller ID can be spoofed, so avoid sensitive information even in family messages. The AGI plays a recording notice and beep before capturing up to 120 seconds. Confirm appropriate notice, consent and retention arrangements before use.
* Files are stored locally without app-level encryption. Use encrypted storage, restricted permissions and a deletion policy. Removing a message in Iris only removes the phone copy. Delete the matching UUID .wav and .json on the server separately. Unpairing stops future sync but leaves existing data and rules in place. One phone per server. Pairing a second phone overwrites settings.
* Optional analysis runs separately. Install faster-whisper in the server virtual environment and set WHISPER_DIR to a local model directory. Optionally set OLLAMA_MODEL to a locally installed model on loopback Ollama. Run process_mail.py under the same account and IRIS_DATA, once per batch without concurrent workers. Sync again to see the transcript and AI estimate. No models are bundled. Treat urgency predictions as fallible.

## Build

From Windows PowerShell 7, set JAVA_HOME to a JDK with keytool and ANDROID_HOME to the SDK with platform android-37.0 and build tools 36.0.0. Run `./build.ps1`. The script builds build/Iris.apk. It generates a new debug key when missing. The original test signing key stays in the local workspace and is excluded from the archive, so rebuilding elsewhere requires your own key and a clean install or the matching existing key.



