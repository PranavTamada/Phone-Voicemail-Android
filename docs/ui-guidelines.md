# UI guidelines

Keep the existing five destinations in GlassDock order. Inbox owns message actions, People owns identity and linked messages, Keypad owns dialing, Recents owns call history and Status owns the original visual editor. The settings icon opens calling and voicemail preferences. Contact details and Settings return to the previous context.

New features reuse Base.sheet, form, input, wrap, button, click and the existing icon vocabulary. Keep Aurora surfaces and Facet geometry, existing typography and motion preferences. Use 48 dp minimum touch targets, descriptive accessibility labels for icons, multiline labels for long notes and a scrolling container for forms. Motion can be disabled without changing the meaning of an action.

Keep Answer and Decline on the incoming screen throughout preflight. Approve the developer session while idle. Send to voicemail takes one deliberate action. The optional owner-enabled swipe uses the same checks. No second greeting or recording dialog appears. Keep status messages actionable and never expose synthetic endpoints.

Use Inbox → Greetings to create, duplicate or edit a clip. Use What will they hear? to understand the winner, conflicts and next change. Never present simulated recording controls. Require a confirmed notice or explicit greeting-only mode. Use the existing player card, waveform, saved filter and contact avatar for stored audio. Tapping a contact reply opens its actions and the same inbox record.

Run the view suite to regenerate build/Iris-Inbox.png, build/Iris-Contact.png and build/Iris-Incoming.png. These are synthetic Robolectric renders. Check light themes, TalkBack, high font scales, smaller displays, keyguard and animation performance on actual hardware before release.
