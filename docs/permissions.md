# Permissions and privacy

No supported phone-only feature needs Developer Options, a pairing key or a change to system security policy. Phone diagnostics reads Iris's own access, ordinary hardware state and the last fixed diagnostic events. It does not read developer settings or discover financial applications. Android restricts the visibility of [debug settings](https://developer.android.com/reference/android/provider/Settings.Global#ADB_ENABLED). No observed value is treated as bank approval.

| Android access | Use and denial behavior |
| --- | --- |
| Phone role, BIND_INCALL_SERVICE, CALL_PHONE | Telecom controls and ordinary outgoing calls. Use the selected phone app when Iris lacks the role. |
| Notifications and full-screen intent | Call alerts, optional drafts and reminders. Respect keyguard, DND and silent mode. |
| READ_PHONE_STATE and device-only READ_PHONE_NUMBERS | Enumerate actual SIM accounts and verify an incoming account. Missing access blocks the device flow. |
| WAKE_LOCK | Turns the screen off at the ear during a dialing or connected earpiece call. Granted at install. Unused on devices without proximity support. |
| READ_CONTACTS and WRITE_CONTACTS | Explicit contact import, name refresh and user-selected duplicate linking. Local cards remain usable independently. |
| READ_CALL_LOG | Optional system history. Iris has separate local recent calls. |
| READ_VOICEMAIL and ADD_VOICEMAIL | Existing read-only Android provider integration. Carrier availability varies. |
| RECORD_AUDIO | Record an owner greeting outside calls. Also required for consented downlink on Iris Device. Refusal leaves file import and offline TTS. |
| READ_CALENDAR | Opt-in busy-time rule selection and preview. No titles or attendee data. |
| USE_BIOMETRIC | Optional user-interface gate with device credential fallback. Off initially. |

The launcher guide requests the Android role only on an explicit action. Its ordinary permission review is restricted to missing CALL_PHONE and, on API 33+, POST_NOTIFICATIONS when Iris is the phone app. The optional voice subscription count and visual voicemail handler check use existing READ_PHONE_STATE access. They cannot establish a live integration. Copying advanced diagnostics is optional, discloses model, OS level, capability and resource information, and marks the clip sensitive. No new permission is needed for the local greeting export chosen by the owner.

Only the developer package registers UsbTrial. A USB-authorized instrumentation launch and matching on-device approval are both required once per session. [UiAutomation](https://developer.android.com/reference/android/app/UiAutomation) requests one named permission at a time. Iris verifies actual access, drops temporary identity after each probe and phase, and verifies release. Cleanup uncertainty ends the session. No general shell bridge or role assignment is used. The device-only receiver accepts only a sender with android.permission.DUMP. It returns a fixed lifecycle code and can stop an idle session. The PC grants Iris no permission. The protected diagnostics sheet exports only fixed status fields and allowlisted reasons on an explicit clipboard action.

The built-in starter of Iris Device declares these. The ordinary app has none of them, and a test checks both manifests.

| Permission | Used for |
| --- | --- |
| INTERNET, ACCESS_NETWORK_STATE | One connection to this phone's own Wireless debugging at 127.0.0.1, and to see whether Wi-Fi is on. Any other address is refused. build.ps1 stops when other code uses the network. |
| WRITE_SECURE_SETTINGS | Optional. Granted only when the owner chooses "Allow one tap" during setup. Used for one switch, Wireless debugging, on before a start and off after it. Android calls it "modify secure system settings", and it would allow more than Iris does. |
| RECEIVE_BOOT_COMPLETED | Says after a restart that voicemail is off. Starts nothing. |
| REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | Asks Android to leave Iris running in the background. |

The pairing key is encrypted with an Android Keystore key in the no-backup folder. It is never shown, logged or exported. Anything that can read it could control this phone over Wireless debugging while that is on, so forget the entry "Iris" in Settings → Wireless debugging before giving the phone away.

Neither app declares broad storage access. Only the [device build](iris-5.2.md) declares MODIFY_PHONE_STATE and CAPTURE_AUDIO_OUTPUT. RECORD_AUDIO alone cannot capture callers. Main and its sheets use secure windows. The phone call screen remains accessible on the lock screen for ordinary calls. No code dismisses keyguard. The optional app gate covers the main screen on stop and prompts on return. It is separate from the [Android Keystore](https://developer.android.com/privacy-and-security/keystore) encryption key. There is no assumption of hardware backing on every device.

Backup and restore use local file pickers. Explicit WAV export can also publish a copy to Downloads/Iris through MediaStore without broad storage access. Select a trusted local provider. The system picker, offline speech engine, contacts account, carrier and connected audio devices are independent trust boundaries. The original dialer stores status text, cards, photos, preferences and recents in Android-private files outside the encrypted voicemail catalog. No change is made to existing external forwarding, carrier messages or previously exported copies.
