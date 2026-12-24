# Phone interaction and boundaries

Home is a search-led phone dashboard with filters, local favorite shortcuts, recent call cards where authorized and available, a keypad action, and three destinations. Its warm, tactile cards and icon geometry follow the first reference. Dark mode uses the same hierarchy with cool charcoal/navy and blue accents, including app-controlled Android review sheets.

Contacts shows numbers explicitly saved in Grapsee, not the device address book. Keypad supports typing, paste and touch. Save stores at most 50 entries (40-character names); saving an existing normalized number changes its name. Remove requires confirmation. The number review always names the actual validated number.

Android's default-dialer role is optional, selected by the system. Without the role, phone handoff does not establish that a call occurred. With the role and user-authorized calling permission, explicit confirmation calls through Telecom. Android Telecom also manages emergency routing. Incoming/ongoing UI is tied to actual Telecom state. A separate read-only, role- and permission-gated call-log snapshot shows actual recent calls. Lack of access is distinct from an empty call log. Carrier-specific services, spam protection, voicemail management, device contacts and voice search are not provided in this increment.

iOS does not claim entitlement-backed cellular dialer or call history access; numbers can be prepared locally and handed to the system after review.

Only a validated 1–15 digit number, optionally starting with ASCII plus, can be sent to the system. Dial modifiers, ambiguous international (0), extensions, control characters and letters are rejected. Number preparation is independent from Contacts or Calendar.
