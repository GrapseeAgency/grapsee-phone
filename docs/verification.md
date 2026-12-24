# What was verified

This is a source preview, not a release certificate. All examples used synthetic phone numbers. None of the checks placed calls, opened a production account, or accessed device contacts or call logs.

## GitHub Actions verification (2026-12-21 UTC)

[Phone native checks #50724062334](https://github.com/GrapseeAgency/grapsee-phone/actions/runs/50724062334) passed both jobs on [`1992793759d2ef2a6b96c57b1c37cc9b0fc20f89`](https://github.com/GrapseeAgency/grapsee-phone/commit/1992793759d2ef2a6b96c57b1c37cc9b0fc20f89). This is the tested code revision, not the documentation commit that records these results.

| Check | Result |
| --- | --- |
| [Android debug build and JVM unit tests](https://github.com/GrapseeAgency/grapsee-phone/actions/runs/50724062334/job/156522707289) | The Kotlin/Compose app built successfully, the runner verified the debug APK, and **4/4 JVM rule tests passed**. No instrumented Android UI tests were run. |
| [iOS unsigned simulator build, core tests and fake-handoff UI](https://github.com/GrapseeAgency/grapsee-phone/actions/runs/50724062334/job/156522707088) | The Swift/SwiftUI app built, installed and launched on a disposable iPhone simulator. **4/4 PhoneCore rule tests** and **2/2 UI tests passed**: cancel requested no handoff; confirm requested exactly one simulated handoff. The fake did not pass a number to the system dialer. |

No real calls were placed and no physical devices were tested. The run published no downloadable APK or IPA. These checks do not verify a signed release or a Play Store or App Store listing.

## Earlier local verification (before GitHub Actions)

The following rows record the pre-publication Linux host run. Its limitations describe that run, not the hosted verification above.

| Check | Evidence from the earlier local run |
| --- | --- |
| Android rules | Compiled the actual `DialRules.kt` and shipped `DialRulesTest.kt` using Kotlin/JVM 1.9.24 on JDK 17; **4/4 JUnit 4 tests passed**. The app build declares Kotlin 2.1.21 and has not been substituted by this host test. |
| iOS rules | `swift test` with Swift 6.4.4 on Linux: **4/4 XCTest methods passed** against the actual Swift source. |
| Cross-platform number handling | `scripts/check-parity.sh`: the actual two native rule implementations each passed **31/31** identical UTF-8 vectors. Includes Bangladeshi/US formatting, invalid control characters and fixed-length bounds. |
| iOS source checks | All Swift sources parsed. The actual Foundation rules and file store type-checked together on Linux. The Xcode project and privacy manifest passed `plutil -lint`; shared scheme XML references and declared assets passed the project check. None of these verifies SwiftUI type checking against the Apple SDK. |
| Android packaging setup | Official Gradle 8.10.2 wrapper generated, SHA-256 pinned. Source manifest, number handoff action, asset references and project structure checked. |
| Historical host limitations | **Not run on this Linux host**: Android APK build, two instrumented Compose tests, Xcode simulator build, visual review, accessibility-reader audit, real-device storage lifecycle and native system handoff. The test machine lacked an installed Android platform and an Apple SDK/Xcode. This local check produced no APK or IPA. |

## Before calling this a release

Run the commands in [Build and test](build.md) on supported hosts. Test rotation, relaunch, large text, dark mode, VoiceOver/TalkBack, duplicate rename, removal, unavailable-handler messaging and storage failures. Do not test with emergency or service numbers. Use the fake-handoff Android tests, or stop at the confirmation on a test device.

Direction of evidence matters: the tests show that preparing and validating local numbers works. They do not prove a telephone call was placed, an account was connected, or an app was published.


## Nine-page reference correction

The native call and conference surfaces, voicemail cards and playback availability controls,
calling-line cards, blocklist and local safety cards were corrected against the normalized
reference geometry (672×1456 artwork rendered at approximately 390dp).
The artwork's sample callers, recording/transcript claims and carrier assertions are not
included in the installable app. Real OS data determines which controls are available.

The optional Android visual step runs only on an already-installed, accessible disposable
emulator with compatible system image and virtualization. No SDK downloads, permission
changes or device access are attempted. The screenshots come from actual native UI
entrypoints with empty data and no handoffs, not mockups. Its status explicitly distinguishes
passed, skipped, and failed capture; the APK is uploaded before this optional step. iPhone
capability screenshots similarly use separate native simulator navigation. Neither the
build nor these screenshots verifies real cellular calls, carrier mailbox data, or
physical-device fidelity.

The additional eight Settings pages use a measured reference design, actual local preference and safe supported settings actions. Optional visual evidence now captures fourteen Android and seventeen iPhone native empty/capability screens if the corresponding preinstalled simulator environment supports it; screenshot capture is separate from APK delivery and never simulates a native live call.

The subsequent Settings visual pass sampled original image color values and normalized the two reference sizes (672×1456 and 756×1344) to 390dp/pt. It revised header anchors, card/radio/slider/toggle geometry, row typography, direct icon paths, and honest unavailable media controls. Home and dark colors are unchanged and real local/carrier boundaries remain intact. New palette regression protects that isolation. Actual native screenshots still depend on the available runner; no pixel-level device match is asserted.

The five distinct new settings pages (six original references, one byte-identical Advanced Settings duplicate) are measured at 756×1344 → 390dp/pt. Optional native visual check now requests 19 Android and 22 iPhone capability screens, without executing export, reset, network, calls or SMS. The prior exact 776c4d3 iPhone simulator run verified native launch, 2 handoff UI tests, 8 model tests and 17 capability-screen attachments; new pages require their own run.
