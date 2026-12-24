# Dialer notes for Pranav

What changed in the dialer's code and screens. The newest version is on top.

## 0.37

Tried on an emulator with Android 15, not on a phone.

| Where | Change |
| --- | --- |
| One call (`Phone.draw`) | One row: Mute, Keypad, Speaker, More. A large End button at the bottom. Hold and Add call are under More. A held call shows Resume above the row. |
| Two calls | Both people are listed in the order the calls began, with "Talking now" or "On hold". Only then Swap appears, and Merge only when Android says that these calls can be merged. |
| Conference | Everyone is listed. Talk alone and Remove appear only for people the network allows it for. |
| Things that do not apply | Gone, no longer dimmed. The row and End are built from the bottom up, and a hidden button keeps its space, so nothing moves under a finger. |
| Speaker | One tap without a headset. With a wired or Bluetooth headset the same button opens the list. |
| Voicemail on a call (`MailPanel`) | Stage, timer, Take over and End keep fixed places. The separate Save now button is gone: End saves what the caller has said. A second tap on End does not wait for that. |
| Ringing notification (`Calls.banner`) | Android's banner used to cover the top of the circle. While the call screen is showing, the notification is quiet. If that screen does not appear within 1.3 seconds, or is left while the phone rings, the banner comes. A locked or dark phone gets everything at once, as before. There is a second notification channel, "Calls on the screen". |
| Second call while talking | Says "Answer puts … on hold". |
| Any fault around a call | Runs through `Faults.guard`. If the normal screen cannot be drawn, `RescueCall` shows a plain one with the same actions. |
| Iris killed in a call | `CallRescue` brings back End and Mute. Speaker opens the phone's own call screen, because Android gives the call to that app. |

New small interface method: `CallScreen.visible()`.

### Pages

| Where | Change |
| --- | --- |
| Dock (`GlassDock.ORDER`) | Four places: Calls, Contacts, Keypad, Voicemail. Status (tab 3) is a side page like Settings, with a Back arrow (`Pages.side`). |
| Calls | Search, missed only and the phone's older calls are behind the "…" button. A filter that is on shows as one button that ends it. |
| Contacts | "Add" stays at the top. Import, update names, phone accounts and duplicates are behind "…". Import is a large button while the list is empty. |
| Settings (`Pages.preferences`) | Calls, Voicemail, Look, and Advanced, which stays folded until tapped. |
| First steps (`PhoneSetup`) | The Device app has four short steps: welcome, phone app, permissions, calls are ready. The last one leads to the voicemail switch. The ordinary app keeps its longer guide. |
| Voicemail | One card: switch, Greeting, When, Who. See `VoicemailScreens.card`. |

Please check on a phone: a real conference, since the emulator cannot merge calls, a Bluetooth headset during a call, and the banner on ColorOS.

## 0.33

New work is in new files. The hooks in your files are small. **None of this has run on a handset.**

### Screens and behavior you will notice

| Where | Change |
| --- | --- |
| Incoming call notification | Decline and Answer buttons (`Calls.update`, the existing actions in `Phone.handleAction`). |
| Missed calls | Iris now handles Android's missed call broadcast (`MissedNotice`), so the system no longer posts its own. The draft reminder notification is now only for declined calls. |
| Call card | Falls back to the phone contact's picture (`Phone.bindPhoto`, `PhoneBook.photo`). |
| Decline with SMS | Texts come from `QuickReplies`. |
| Ringing | Optional flip to silence (`FlipSilence`). A "network could not verify" warning. |
| Call screen focus | Losing focus no longer cancels voicemail. `MailControl.interrupted` was removed. |
| Keypad | Hold 2 to 9 for speed dial. Tones follow the system setting. |
| Recents | "Missed only", search, grouping, hold a row for actions. |
| Contacts | "Phone accounts" button for synced contacts without import. |
| Settings | Speed dial and Quick replies rows. Groups are now Calls, Voicemail and greetings, Contacts, Appearance, Privacy and storage, Advanced. |
| Contacts, Recents, contact page | Long names wrap, so those rows grow instead of staying one height (`Base.lines`). |
| All pages | A redraw keeps the scroll position (`Pages.shell`). |

### Check on a phone

* Answer and Decline from the notification, locked and unlocked.
* Exactly one missed call notification.
* Flip to silence with the phone starting face up and face down.
* A contact with a phone picture and none in Iris.

### Noticed and left alone

* The earlier dialer review said the keypad had no letter search. `PhoneTools.suggest` already does it.
* Recents shows at most 150 calls that Iris itself handled. Older history is under Android call history.
