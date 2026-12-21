# Grapsee Phone

Grapsee Phone is a native keypad and a small, private list of numbers you choose to save. It helps you prepare a number **before handing it to your device's phone app**. It is not a calling service or a replacement for your carrier or emergency dialer.

**Status:** 0.1.0 source preview. No public install, signed release, or app-store listing is asserted here.

## Try the flow

1. On **Keypad**, type or paste a number, or tap the large digit keys. For an international number, start with **+**. **Delete** removes one character.
2. Choose **Save number**, give it a name and save it. It appears under **Saved**. Saving the same normalized number again updates its name.
3. To use a saved number, select **Use number**. This returns to the keypad, not to an active call.
4. Choose **Continue to phone**. Read the number in the confirmation, then cancel or open the system phone app. What happens next depends on your device and its phone service.
5. In **Saved**, select **Remove** to delete an entry from this app after confirmation. The device address book is not involved.

No account, server or contact access is required. Up to 50 saved numbers stay in the app's own storage. The keypad accepts 1–15 digits, an optional leading plus, and ordinary visual separators. You can paste Bengali, Arabic-Indic, Eastern Arabic-Indic or fullwidth digits; the confirmation shows exactly the equivalent ASCII number to be shared. It rejects extensions, letters, star/hash codes, pauses and dial strings rather than sending a changed number. Accepted format does not mean a number is assigned, free to call or reachable.

## Platforms and review

| Platform | Native UI | Minimum OS | Handoff |
| --- | --- | --- | --- |
| Android | Kotlin, Jetpack Compose Material 3 | Android 8.0 (API 26) | Opens the dialer with `ACTION_DIAL` |
| iOS | Swift, SwiftUI | iOS 16 | Requests the system `tel:` handler, subject to OS confirmation |

[Build and test](docs/build.md) · [Privacy and data](docs/privacy.md) · [Design and platform boundaries](docs/product.md) · [Verification record](docs/verification.md)

The apps are independent from Grapsee Calendar, Contacts, and GrapMail. They do not share a sign-in, synchronize address books or transfer data to another Grapsee product. Only the final system handoff sends a number outside the app.
