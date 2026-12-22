# Why this keypad exists

When a number arrives on paper or in a message, you should be able to check it before the phone takes over. Grapsee Phone separates preparing a number, naming it for later, and choosing to leave the app.

## Interaction

The two destinations, Keypad and Saved, are visible at the bottom. A dark green accent identifies the primary action; confirmation names the number, never substitutes a person. The large keypad and native text field serve different needs: one is easy to tap, the other supports paste and hardware keyboards. The Save action keeps a maximum of 50 numbers, with labels up to 40 Unicode scalar values. The name is editable by saving the same number again. Removing an entry always asks first.

There is no Recent Calls tab. Opening the system dialer cannot establish that a call happened. There is no permission dialog asking for a person's entire address book just to remember a handful of chosen numbers.

## Implementation boundaries

- Android: Compose renders both screens, a small rule object validates every outgoing number, and the store uses app-private preferences. The handoff callback is injectable for instrumented tests.
- iOS: SwiftUI renders both screens. Foundation rules and the iOS file store are separate; the shared Xcode project links the same rules exercised by Swift Package Manager tests.
- Only an optional leading ASCII plus and 1–15 ASCII digits leave the app. ASCII, Bengali, Arabic-Indic, Eastern Arabic-Indic and fullwidth decimal digits map one-for-one to ASCII. ASCII and fullwidth plus are allowed only as a leading prefix. ASCII space, nonbreaking space, narrow nonbreaking space, parentheses, hyphens and periods are formatting. Letters, dial modifiers, bidi controls and invisible zero-width characters are rejected, not stripped. This does not infer a country code or rewrite leading zeros. A pasted international number with a standalone parenthesized zero must be checked and corrected before review or saving. The keypad cannot know whether that notation means an optional national prefix, so it never adds or deletes a digit on the user's behalf. No payload is ever taken as a URL supplied by the user.
- Android requests `ACTION_DIAL`, not `ACTION_CALL`. iOS uses the system's `tel:` scheme, not CallKit, a VoIP stack or a private URL scheme. Lack of a handler is handled in the UI.
- Both apps are standalone. No automatic cross-product integration or data transfer is implied. No emergency-call availability, default-dialer status, tariff lookup or number verification is supplied.

Official references: [Android common phone intents](https://developer.android.com/guide/components/intents-common#DialPhone) · [Apple phone links](https://developer.apple.com/library/archive/featuredarticles/iPhoneURLScheme_Reference/PhoneLinks/PhoneLinks.html).
