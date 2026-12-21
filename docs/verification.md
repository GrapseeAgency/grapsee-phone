# What was verified

This is a source preview, not a release certificate. All examples used synthetic phone numbers. None of the checks placed calls, opened a production account, or accessed device contacts or call logs.

| Check | Evidence for this source preview |
| --- | --- |
| Android rules | Compiled the actual `DialRules.kt` and shipped `DialRulesTest.kt` using Kotlin/JVM 1.9.24 on JDK 17; **4/4 JUnit 4 tests passed**. The app build declares Kotlin 2.1.21 and has not been substituted by this host test. |
| iOS rules | `swift test` with Swift 6.4.4 on Linux: **4/4 XCTest methods passed** against the actual Swift source. |
| Cross-platform number handling | `scripts/check-parity.sh`: the actual two native rule implementations each passed **31/31** identical UTF-8 vectors. Includes Bangladeshi/US formatting, invalid control characters and fixed-length bounds. |
| iOS source checks | All Swift sources parsed. The actual Foundation rules and file store type-checked together on Linux. The Xcode project and privacy manifest passed `plutil -lint`; shared scheme XML references and declared assets passed the project check. None of these verifies SwiftUI type checking against the Apple SDK. |
| Android packaging setup | Official Gradle 8.10.2 wrapper generated, SHA-256 pinned. Source manifest, number handoff action, asset references and project structure checked. |
| Device and package checks | **Not run**: Android APK build, two instrumented Compose tests, Xcode simulator build, visual review, accessibility-reader audit, real-device storage lifecycle and native system handoff. The test machine lacked an installed Android platform and an Apple SDK/Xcode. No APK or IPA is included. |

## Before calling this a release

Run the commands in [Build and test](build.md) on supported hosts. Test rotation, relaunch, large text, dark mode, VoiceOver/TalkBack, duplicate rename, removal, unavailable-handler messaging and storage failures. Do not test with emergency or service numbers. Use the fake-handoff Android tests, or stop at the confirmation on a test device.

Direction of evidence matters: the tests show that preparing and validating local numbers works. They do not prove a telephone call was placed, an account was connected, or an app was published.
