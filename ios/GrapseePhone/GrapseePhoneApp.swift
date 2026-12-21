import SwiftUI

@main
struct GrapseePhoneApp: App {
    var body: some Scene {
        WindowGroup {
            #if DEBUG && targetEnvironment(simulator)
            if PhoneHandoffFixture.isEnabled {
                PhoneHandoffFixture()
            } else {
                PhoneHome()
            }
            #else
            PhoneHome()
            #endif
        }
    }
}

#if DEBUG && targetEnvironment(simulator)
/// Local-only sink, injected instead of the system URL handler on an explicitly opted-in simulator.
struct PhoneHandoffFixture: View {
    static var isEnabled: Bool { ProcessInfo.processInfo.arguments.contains("--synthetic-handoff-ui") }
    @State private var accepted = 0
    @State private var unexpected = 0
    var body: some View {
        VStack(spacing: 0) {
            Text("Accepted: \(accepted), unexpected: \(unexpected)")
                .accessibilityIdentifier("syntheticHandoffReceipt")
            PhoneHome()
                .environment(\.openURL, OpenURLAction { url in
                    // Reserved fictional NANP number. Nothing, including unexpected input, is forwarded.
                    guard url.absoluteString == "tel:+12025550142" else {
                        unexpected += 1
                        return .discarded
                    }
                    accepted += 1
                    return .handled
                })
        }
    }
}
#endif
