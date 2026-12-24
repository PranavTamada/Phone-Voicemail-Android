# Google Phone features in Iris

Compared on 23 December 2026 against [Google's Phone app help](https://support.google.com/phoneapp). The aim is the features, not the look. **"Done" means built and covered by PC tests. None of it has been tried on a handset.**

| Feature | What Google's app does | In Iris | Decision | Source |
| --- | --- | --- | --- | --- |
| Search | Contacts list and call history | Contacts search, Recents search by name or number | Done | [calls](https://support.google.com/phoneapp/answer/2811745) |
| Keypad letter search | Not described on the pages read | Names and numbers matched from the keypad | Already there | none found |
| Speed dial | Not described on the pages read | Hold 2 to 9. Hold 1 is carrier voicemail | Done | none found |
| Favourites | Shown on the home tab | Star a contact | Already there | [calls](https://support.google.com/phoneapp/answer/2811745) |
| Recents: details, delete one or all, add to contacts, block | Yes | Hold a row. "Clear call history" removes all. Android's own log is left alone | Done | [history](https://support.google.com/phoneapp/answer/2811854) |
| Recents: grouping and filters | Sort options | Repeats folded per day, "Missed only" filter | Done | [settings](https://support.google.com/phoneapp/answer/2895524) |
| Incoming notification | Answer and decline | Answer and Decline buttons | Done | [calls](https://support.google.com/phoneapp/answer/2811745) |
| Missed call notification | Call back through history | One notification with Call back, Message and optional Draft | Done | [Take a Message](https://support.google.com/phoneapp/answer/16515613) |
| Quick replies | Editable list | Three editable texts | Done | [settings](https://support.google.com/phoneapp/answer/2895524) |
| Flip to silence | Not on the pages read | Off by default, in Call preferences | Done | none found |
| Caller announcement | Always, headset only or never | On or off | Already there, without "headset only" | [caller ID](https://support.google.com/phoneapp/answer/3459196) |
| Vibration and keypad tones | Own settings | Ringing uses the phone's settings. Keypad tones follow the system "dial pad tones" setting | Done | [settings](https://support.google.com/phoneapp/answer/2895524) |
| Block unknown numbers | Switch in blocked numbers | Android's own blocked numbers screen, opened from Settings | Already there | [blocking](https://support.google.com/phoneapp/answer/6325463) |
| Spam marks | Google's database | Your own marks, stored on the phone | Already there | [caller ID](https://support.google.com/phoneapp/answer/3459196) |
| Caller verification | Not described | A call the network fails to verify is marked | Done, where the carrier reports it | [Android](https://developer.android.com/reference/android/telecom/Call.Details#getCallerNumberVerificationStatus()) |
| Calling cards | Full screen photo and font | The call card shows the Iris photo, or the phone contact's photo | Partly. A full screen card would redesign the call screen | [calling card](https://support.google.com/phoneapp/answer/16539485) |
| Hold, swap, merge, add call | Yes, carrier dependent | Yes | Already there | [calls](https://support.google.com/phoneapp/answer/2811745) |
| SIM choice and audio output | Yes | Yes | Already there | [calls](https://support.google.com/phoneapp/answer/2811745) |
| Carrier visual voicemail | Listed carriers | Shows messages Android shares with the default phone app | Already there, carrier dependent | [visual voicemail](https://support.google.com/phoneapp/answer/2811844) |
| Contacts from accounts | Through Google Contacts | "Phone accounts": every synced account, no import, no sign-in | Done | [Android](https://developer.android.com/identity/providers/contacts-provider) |
| Video calls | Some carriers | No | Not built. Android has a public API, but it needs camera access, its own screen and a carrier to test with | help page returned 404 |
| Real-time text | Device and carrier dependent | No | Not built. Public API exists, and there is no carrier here to prove it | [accessibility](https://support.google.com/accessibility/android/answer/9042284) |
| International dialling help | Adds country codes | No | Not built. Android offers no API for another app to apply its assisted dialling | [settings](https://support.google.com/phoneapp/answer/2895524) |
| Wi-Fi calling shortcut | Points to phone settings | No | Not built. No public settings shortcut. Calls use Wi-Fi as the carrier and system decide | [Wi-Fi calling](https://support.google.com/phoneapp/answer/2811843) |
| Take a Message | Answers missed calls on supported phones | Personal voicemail | Our own version, Iris Device only, manual. See [personal voicemail](personal-voicemail.md) | [Take a Message](https://support.google.com/phoneapp/answer/16515613) |

## Deliberately not built

| Feature | Why |
| --- | --- |
| Call Screen | Needs a speech assistant talking on the call and listening to the caller. A normal app has no such access, and Iris records only after a disclosed greeting. |
| Call recording | The owner's rule: never record a normal conversation. |
| Call Notes | Built from recording and transcribing conversations. |
| Hold for Me | Needs to listen to the call audio and judge it. |
| Direct My Call | Needs live transcription of the call. |
| Scam Detection | Analyses conversations. |
| Live translation | Needs call audio in both directions and a translation service. |
| Spam database and business lookup | Google's own data and an Internet connection. Iris sends nothing to the Internet. |
