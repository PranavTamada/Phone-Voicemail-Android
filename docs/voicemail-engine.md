# Voicemail engine

## Inputs and matching

Catalog stores recordings, contact keys, overlapping groups, SIM scope and an ordered list of rules. MatchPreview builds a Resolver.Context from an explicitly chosen Iris contact, account and instant. The device zone is read at evaluation. A spring-forward gap is rejected. For an ambiguous fall-back time, select the desired offset. Actual blocked and suspected spam flags are used. System blocking is queried where the phone role gives access. No real number is needed for host tests.

The order starts with temporary, scheduled contact, contact, group, scheduled or calendar, then default greeting. Moving a category to first changes that order. Moving an assignment to first breaks ties within its category. Ordered rules have unique IDs and keep their order across persistence. Blocked callers never match. A presented unsaved number can receive only an explicitly designated unsaved-caller greeting or the default greeting if unknown callers are allowed. Hidden numbers are ineligible on a device trial. Group and contact rules use exact local card keys. A calendar rule uses local busy intervals only. No event titles are read. Unavailable calendar data skips those rules.

Windows are start-inclusive and end-exclusive. Equal times mean all day. Overnight windows apply the day mask, inclusive date range and excluded dates to their start day. Set both dates to the same value for a single occurrence. SIM-specific assignments compare opaque account keys. Temporary overrides use absolute start and expiry instants. The next-change preview enumerates potential boundaries, offset transitions and calendar edges over 366 days and checks whether the winning rule actually changes.

## Handoff

Preview validates encrypted clips on the worker. Device calls resolve the live SIM, presented number, saved contact, local time and optional calendar, then repeat the check on Send. A changed winner or audio ID cancels the request. The default greeting covers eligible callers without a matching assignment. Hidden or unverified numbers are refused for device trials. An undisclosed reply greeting must be corrected or explicitly set to greeting only.

Each accepted reply gets one session UUID. The inbox and contact query that record. Callback opens the keypad for review. Reminder alarms are approximate, cancel when the call connects and do not survive a restart. A local status, repeated call or quiet-hours exception never overrides voicemail eligibility.
