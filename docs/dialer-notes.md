# Dialer notes for the dialer's owner

Changes made to dialer code and screens in 0.33. New work is in new files. The hooks in your files are small. **None of this has run on a handset.**

## Screens and behavior you will notice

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

## Check on a phone

* Answer and Decline from the notification, locked and unlocked.
* Exactly one missed call notification.
* Flip to silence with the phone starting face up and face down.
* A contact with a phone picture and none in Iris.

## Noticed and left alone

* The earlier dialer review said the keypad had no letter search. `PhoneTools.suggest` already does it.
* Recents shows at most 150 calls that Iris itself handled. Older history is under Android call history.
