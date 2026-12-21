# Native build checks

These checks are a candidate addition to the Grapsee Phone source preview. No hosted green run is recorded. The workflow makes no release and publishes no artifact.

**Android (Ubuntu 24.04).** A preinstalled JDK 17, Android API 35 and Build Tools 35.0.0 are required. The repository's Gradle wrapper runs `:app:testDebugUnitTest :app:assembleDebug`. A follow-up checks the debug APK's ZIP integrity, manifest and bytecode, and requires at least four passing, unskipped tests in the actual DialRules suite. Missing SDK components fail the job rather than silently agreeing to terms. This lane does not run the Compose instrumentation tests.

**iOS (macOS 15, Xcode 16+).** The job builds and installs the actual app on a freshly created iPhone simulator. It launches the app, checks its process is still alive after three seconds, then closes it. The app scheme then runs two XCUITests with a fake URL handler: one cancels the review and expects zero handoff requests, and one confirms once and expects exactly one synthetic receipt. The fixture accepts only the reserved fictional 202-555-0142; nothing is forwarded to the system. It is compiled only into Debug simulators, and only a launch argument enables it. Tests require the fixture marker before interacting. Both cases must pass without skips. The UI suite does not read saved lines. A separate package scheme runs the original four rule tests on the same simulator. The suite must pass without skips. Nothing uses signing credentials or a personal simulator; the script removes its temporary simulator on exit.

**What a pass would mean:** one Android debug build with domain tests, one Apple-SDK build with launch smoke, synthetic handoff UI tests and simulator domain tests. It would not establish a signed release, real phone handoff, TalkBack/VoiceOver acceptance, instrumented Android UI behavior or store publication.

To reproduce from this repository root, use `bash ci/phone-android.sh` on a provisioned Linux host or `bash ci/phone-ios.sh` on a Mac with Xcode and an installed iPhone simulator runtime. CI uses a fresh standard hosted machine; building may fetch declared dependencies. The iOS script keeps build/results beneath its temporary directory. Only run CI on a repository authorized for these jobs.

References: [GitHub-hosted environments](https://github.com/actions/runner-images), [Apple's standalone package schemes](https://developer.apple.com/documentation/xcode/creating-a-standalone-swift-package-with-xcode), [Apple's test result tooling](https://developer.apple.com/documentation/xcode-release-notes/xcode-16_3-release-notes).

The private UI-test candidate has not run under Xcode. Linux project checks and synthetic result-gate fixtures do not establish an Apple SDK build or a UI pass.
