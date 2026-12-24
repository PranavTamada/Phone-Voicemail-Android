# UI guidelines

Keep the four destinations in GlassDock order: Calls, Contacts, Keypad, Voicemail. Settings has one icon, and Status is under Advanced. Inbox owns message actions, People owns identity and linked messages, Keypad owns dialing, Recents owns call history and Status owns the original visual editor. The settings icon opens calling and voicemail preferences. Contact details and Settings return to the previous context.

New features reuse Base.sheet, form, input, wrap, button, click and the existing icon vocabulary. Keep Aurora surfaces and Facet geometry, existing typography and motion preferences. Use 48 dp minimum touch targets, descriptive accessibility labels for icons, multiline labels for long notes and a scrolling container for forms. Motion can be disabled without changing the meaning of an action.

A ringing call has one control, `CallWheel`: a circle dragged from the centre. Up answers, down declines, left sends a message and right asks for voicemail. It acts only when the finger lifts at least 72 dp away in a clear direction. Returning to the centre, a diagonal, a second finger or a system gesture cancels. A drag that starts anywhere else, such as an edge back gesture, does nothing. All four choices stay in place throughout preflight, are TalkBack actions and open as a list on a double tap. A choice that cannot be used is dimmed and gives its reason. Names, warnings and large text scroll above the circle and never share its space.

During a call Mute, Keypad, Audio, Hold, Add call, Merge and Swap keep fixed places. Dim what cannot be used and say why on a tap and to TalkBack. Do not hide it.

Approve the developer session while idle. Voicemail takes one deliberate action. No second greeting or recording dialog appears. Keep status messages actionable and never expose synthetic endpoints.

Use Voicemail → Greeting to create, duplicate or edit a clip. Use What will they hear? to understand the winner, conflicts and next change. Never present simulated recording controls. Require a confirmed notice or explicit greeting-only mode. Use the existing player card, waveform, saved filter and contact avatar for stored audio. Tapping a contact reply opens its actions and the same inbox record.

Run the view suite to regenerate build/Iris-Inbox.png, build/Iris-Contact.png and build/Iris-Incoming.png. These are synthetic Robolectric renders. Check light themes, TalkBack, high font scales, smaller displays, keyguard and animation performance on actual hardware before release.
