# Grapsee Phone

Grapsee Phone is a native, local-first phone interface with Home, Contacts (numbers saved in this app), circular Keypad, Favorites & Speed Dial, per-number history detail, Recent Calls, Contacts and Contact Details, and Phone Search. Account sign-in and internet access are not required.

**Status:** development source preview. Debug APKs are intended for testing, not production distribution.

- Android: choose Grapsee explicitly as the default phone app, then allow calling to use Android Telecom for cellular calls. Incoming and ongoing call controls and calling-line selection depend on system Telecom and the carrier. Optional call-history access is read-only and requires both the dialer role and permission. Per-number details use the loaded Android call-log rows, actual times and durations, and available system calling-line labels. Without the role, a reviewed number is handed to the current system dialer. Emergency routing remains with Android. Cellular service still requires a usable carrier connection.
- iPhone: prepare and review numbers, then request the system phone handoff. This build has no Apple-provisioned default-dialer entitlement or system call-history access, and does not claim Android parity.
- Saved contacts, editable local My Card, contact labels/groups, optional secondary numbers, email, birthday and private notes are independent of the device address book. Phone Search uses only actual app-local entries/notes and authorized Android call history. GrapMail sync/directory, SMS inbox search, recording, system caller blocking/ringtones/routing and OS contact access are not implemented. Favorites and speed slots 2–9 use your saved numbers and stay on-device; long-pressing a slot prepares a number for review, never silently calls. Where Android supplies a safe voicemail number for an actual calling line, the long-press 1 action prepares it for review. SMS actions open the system composer on a deliberate tap. Spam classification/reporting, voice search, voicemail playback, video calling, recording and system call-log deletion are not implemented. Their visible controls disclose this. Home contains only user-saved numbers and actual authorized device history; there is no installable synthetic preview.

The keypad accepts 1–15 digits, an optional leading plus, and ordinary visual separators. Bengali, Arabic-Indic, Eastern Arabic-Indic and fullwidth digits normalize to equivalent ASCII. Ambiguous international `(0)` prefixes require correction; letters, dial modifiers and extensions are rejected. Review the precise number before placing a call or handing it to the system. The app does not infer country codes or guarantee reachability.

| Platform | Native UI | Minimum OS |
| --- | --- | --- |
| Android | Kotlin, Jetpack Compose | Android 8.0 (API 26) |
| iOS | Swift, SwiftUI | iOS 16 |

[Build and test](docs/build.md) · [Privacy and data](docs/privacy.md) · [Design and platform boundaries](docs/product.md) · [Verification record](docs/verification.md)
