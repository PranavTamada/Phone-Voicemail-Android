# UI audit · 0.33

Checked on the PC, with the screens rendered at 320 × 568 dp, text at 130% and a light theme. **Nothing here was checked on a handset.**

## Screens and what was decided

| Screen | Purpose | Duplicates found | Decision |
| --- | --- | --- | --- |
| Voicemail inbox | Listen and manage messages | "Mailbox options" menu repeated settings, carrier voicemail, phone app and drafts | Menu removed. The row now opens Voicemail settings. Carrier call and Import audio are in Settings |
| Inbox More menu | Search, select, bin, import a reply | Storage is also in Settings | Kept. It is where the messages are |
| Contacts | Iris cards, favourites, phone accounts | none | Long names wrap |
| Keypad | Dial | none | Speed dial and tones added |
| Status | Current status and greetings | "Voicemail controls" under another name | Renamed to Voicemail settings |
| Recents | Calls Iris handled | none | Filter, search, grouping, row actions |
| Settings | Everything configurable | "Voicemail controls", "Voicemail settings" and "Mailbox options" were three names for two lists | One "Voicemail settings", grouped as below |
| Voicemail settings | Greeting, timing, privacy | "Device compatibility" and "Advanced audio diagnostics" repeated Phone diagnostics | Removed from this list |
| Voicemail settings in ordinary Iris | Greeting and rules | Enable voicemail, silence detection and wait for speech could not do anything | Hidden. They remain in Iris Device |
| Phone setup | First-run guide | none | Kept, under Calls |
| Phone app | Become the phone app | none | Kept, under Calls |
| Phone diagnostics | Compatibility and audio routes | It holds audio diagnostics | Kept, under Advanced |
| Voicemail session (Device) | Start approval and status | "Advanced · Device test access" and "Device voicemail" sounded alike | Renamed "Voicemail session", under Advanced |
| Device voicemail | Carrier messages Android shares | Also offered at the foot of the inbox | Kept in both. It opens the same sheet |
| Personal greetings | Manage greetings | Reached from Status, Settings and Voicemail settings | Kept. Each is a natural place to look |

## Settings groups

Calls · Voicemail and greetings · Contacts · Appearance · Privacy and storage · Advanced.

Backup, restore, the app lock, retention and export are unchanged, and storage is now also one tap from Settings.

## Layout checks

| Check | Result |
| --- | --- |
| Touch targets of at least 48 dp | No faults on the six main pages, a contact, ringing and in-call |
| Controls without a label | None on those screens. "InboxItem options", a label broken in an earlier 0.33 step, now reads "Message options" |
| Cut-off text at 130% | Fixed: long contact names, numbers, "Import contacts" and "Update names" |
| Lost scroll position | Fixed: a redraw of the same page keeps its place |
| Light theme | Rendered in the same run. Colour contrast was not measured |
| Back and rotation | Covered only by the older tests. Not re-examined |
| Dialogs and sheets | Not measured by the audit test |
| TalkBack | Not tried |
