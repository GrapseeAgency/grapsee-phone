import XCTest

final class HandoffReviewTests: XCTestCase {
    private var app: XCUIApplication!
    private var receipt: XCUIElement { app.staticTexts["syntheticHandoffReceipt"] }

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["--synthetic-handoff-ui", "-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        // Never tap a handoff button unless the fake is present and idle.
        XCTAssertTrue(receipt.waitForExistence(timeout: 10))
        XCTAssertEqual(receipt.label, "Accepted: 0, unexpected: 0")
    }

    private func openReview() {
        // Keypad entry, not a telephone API. All digits belong to the fictional 555-01xx block.
        let zero = app.buttons["0"]
        XCTAssertTrue(zero.waitForExistence(timeout: 5))
        if !zero.isHittable { app.swipeUp() }
        XCTAssertTrue(zero.isHittable)
        zero.press(forDuration: 0.7)
        for digit in "12025550142" {
            let key = app.buttons[String(digit)]
            if !key.isHittable { app.swipeDown() }
            if !key.isHittable { app.swipeUp() }
            XCTAssertTrue(key.isHittable)
            key.tap()
        }
        let next = app.buttons["Continue to phone"]
        if !next.isHittable { app.swipeUp() }
        XCTAssertTrue(next.isHittable)
        next.tap()
        XCTAssertTrue(app.buttons["Open phone app"].waitForExistence(timeout: 5))
    }

    func testCancelDoesNotRequestHandoff() {
        openReview()
        app.buttons["Cancel"].tap()
        XCTAssertFalse(app.buttons["Open phone app"].exists)
        XCTAssertEqual(receipt.label, "Accepted: 0, unexpected: 0")
        XCTAssertEqual(app.state, .runningForeground)

        assertDraftStatus("Handoff canceled. No call was placed by Grapsee.")
        let clear = app.buttons["Clear number"]
        if !clear.isHittable { app.swipeUp() }
        XCTAssertTrue(clear.isHittable)
        clear.tap()
        let next = app.buttons["Continue to phone"]
        XCTAssertTrue(next.exists)
        XCTAssertFalse(next.isEnabled)
        assertDraftStatus("Phone number cleared.")
        XCTAssertEqual(receipt.label, "Accepted: 0, unexpected: 0")
    }

    private func assertDraftStatus(_ expected: String) {
        let status = app.staticTexts["numberDraftStatus"]
        if !status.isHittable { app.swipeDown() }
        XCTAssertTrue(status.waitForExistence(timeout: 5))
        XCTAssertEqual(status.label, expected)
    }

    func testConfirmRequestsExactlyOneFakeHandoff() {
        openReview()
        app.buttons["Open phone app"].tap()
        let expected = NSPredicate(format: "label == %@", "Accepted: 1, unexpected: 0")
        let received = XCTNSPredicateExpectation(predicate: expected, object: receipt)
        XCTAssertEqual(XCTWaiter.wait(for: [received], timeout: 5), .completed)
        XCTAssertFalse(app.buttons["Open phone app"].exists)
        XCTAssertEqual(app.state, .runningForeground)
    }
}

/// Native simulator captures of actual availability states. Never requests a device handoff.
final class VisualReferenceTests: XCTestCase {
    private var app: XCUIApplication!
    private var receipt: XCUIElement { app.staticTexts["syntheticHandoffReceipt"] }

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        XCTAssertTrue(app.buttons["Profile"].waitForExistence(timeout: 10))
        assertNoHandoff()
    }

    private func assertNoHandoff(file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertEqual(app.state, .runningForeground, file: file, line: line)
        XCTAssertFalse(receipt.exists, "Normal visual captures must not use the fake handoff receipt", file: file, line: line)
    }

    private func tapButton(_ prefix: String) {
        let element = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", prefix)).firstMatch
        for _ in 0..<12 {
            if element.exists && element.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(element.waitForExistence(timeout: 5), "Missing button: " + prefix)
        XCTAssertTrue(element.isHittable, "Button not visible: " + prefix)
        element.tap()
    }

    private func capture(_ title: String, _ filename: String) {
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 5))
        assertNoHandoff()
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = filename
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    func testAccountAndSettingsUsesDedicatedPages() {
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Profile")
        capture("Account & Settings", "23-Account-and-Settings")
        XCTAssertTrue(app.staticTexts["Guest · Local Phone"].exists)
        XCTAssertFalse(app.buttons["phoneBottomTab_Home"].exists)
        tapButton("Default Phone & Permissions")
        capture("Default Phone & Permissions", "24-Default-Phone-and-Permissions")
        app.buttons["Back"].tap()
        XCTAssertTrue(app.staticTexts["Account & Settings"].exists)
        tapButton("Local-First Policy")
        capture("Privacy Policy", "25-Local-First-Privacy")
        app.buttons["Back"].tap()
        XCTAssertTrue(app.staticTexts["Account & Settings"].exists)
        app.buttons["Back"].tap()
        XCTAssertTrue(app.buttons["Profile"].waitForExistence(timeout: 5))
        assertNoHandoff()
    }

    func testAccountLargeDynamicTypeKeepsPrivacyReachable() {
        app.terminate()
        app.launchArguments += ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
        app.launch()
        XCTAssertTrue(app.buttons["Profile"].waitForExistence(timeout: 10))
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Profile")
        capture("Account & Settings", "26-Account-Large-Text")
        tapButton("Local-First Policy")
        XCTAssertTrue(app.staticTexts["Privacy Policy"].waitForExistence(timeout: 5))
        app.buttons["Back"].tap()
        XCTAssertTrue(app.staticTexts["Account & Settings"].exists)
        assertNoHandoff()
    }

    // Fresh CI simulator only: inspect the actual local editor without using a
    // call/handoff fixture or persisting any profile data.
    func testLocalMyCardReturnsToAccountWithoutWriting() {
        app.terminate()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Profile")
        let card=app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Edit My Card")).firstMatch
        XCTAssertTrue(card.waitForExistence(timeout: 10))
        let ready=XCTNSPredicateExpectation(predicate:NSPredicate(format:"enabled == true"),object:card)
        XCTAssertEqual(XCTWaiter.wait(for:[ready],timeout:8),.completed)
        card.tap()
        XCTAssertTrue(app.staticTexts["My Card"].waitForExistence(timeout:5))
        let attachment=XCTAttachment(screenshot:XCUIScreen.main.screenshot())
        attachment.name="27-Local-My-Card"
        attachment.lifetime = .keepAlways
        add(attachment)
        app.buttons["Back"].tap()
        XCTAssertTrue(app.staticTexts["Account & Settings"].exists)
    }

    func testSoftNavigationRetainsSelectionAndReturnsToOpenedRow() {
        app.buttons["phoneBottomTab_Home"].tap()
        // Missed intentionally opens Recents; Contacts is an in-place Home filter.
        // Select the actual filter, not the same-named bottom tab.
        let contactsFilter = app.buttons["phoneHomeFilter_Contacts"]
        XCTAssertTrue(contactsFilter.waitForExistence(timeout: 5))
        contactsFilter.tap()
        XCTAssertTrue(app.staticTexts["Saved numbers"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["No matching saved numbers."].exists)
        XCTAssertTrue(contactsFilter.isSelected)
        let favorites = app.buttons["phoneHomeFavoritesToggle"]
        XCTAssertTrue(favorites.exists)
        favorites.tap()
        XCTAssertEqual(favorites.value as? String, "Collapsed")
        tapButton("Profile")
        tapButton("Local-First Policy")
        XCTAssertTrue(app.staticTexts["Privacy Policy"].waitForExistence(timeout: 5))
        app.buttons["Back"].tap()
        let previous = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Local-First Policy")).firstMatch
        let visible = XCTNSPredicateExpectation(predicate: NSPredicate(format: "hittable == true"), object: previous)
        XCTAssertEqual(XCTWaiter.wait(for: [visible], timeout: 5), .completed)
        app.buttons["Back"].tap()
        XCTAssertTrue(app.staticTexts["Saved numbers"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["No matching saved numbers."].exists)
        XCTAssertTrue(contactsFilter.isSelected)
        XCTAssertEqual(favorites.value as? String, "Collapsed")
        assertNoHandoff()
    }

    func testCaptureNormalCoreRoutesWithoutReadingOrWritingRecords() {
        app.buttons["phoneBottomTab_Home"].tap()
        capture("Call history unavailable", "30-Home-Empty")
        tapButton("Manage")
        capture("Favorites & Speed Dial", "31-Favorites-Empty")
        app.buttons["Back"].tap()
        app.buttons["phoneBottomTab_Contacts"].tap()
        capture("Contacts", "32-Contacts-Empty")
        app.buttons["phoneBottomTab_Keypad"].tap()
        XCTAssertTrue(app.textFields["Phone number"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["Continue to phone"].isEnabled)
        assertNoHandoff()
        let keypad = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        keypad.name = "33-Keypad-Empty"
        keypad.lifetime = .keepAlways
        add(keypad)
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Recent Calls")
        capture("Recent Calls", "34-Recents-Unavailable")
        app.buttons["Back"].tap()
        tapButton("Phone Search")
        capture("Enter a name or number.", "35-Search-Empty")
        app.buttons["Back"].tap()
        assertNoHandoff()
    }

    func testCaptureNinePhoneToolPages() {
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Phone menu")
        capture("Phone", "28-Phone-Menu")
        XCTAssertFalse(app.buttons["Close"].exists)
        tapButton("Phone tools")
        let pages: [(String, String)] = [
            ("Incoming Call", "01-Incoming-Call"),
            ("Outgoing Call", "02-Outgoing-Call"),
            ("Active Call", "03-Active-Call"),
            ("Voicemail", "04-Voicemail"),
            ("Conference Call", "05-Conference-Call"),
            ("SIM & Calling Line", "07-SIM-Calling-Line"),
            ("Blocked Numbers", "08-Blocked-Numbers"),
            ("Caller ID & Spam", "09-Caller-ID-Spam")
        ]
        for (title, filename) in pages {
            tapButton(title)
            capture(title, filename)
            if title == "Voicemail" {
                tapButton("Voicemail Detail")
                capture("Voicemail Detail", "06-Voicemail-Detail")
                app.buttons["Back"].tap()
            }
            app.buttons["Back"].tap()
        }
        assertNoHandoff()
    }
    func testCaptureEightPhoneSettingsPages() {
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Phone menu")
        tapButton("Phone Settings")
        capture("Phone Settings", "10-Phone-Settings")
        let pages: [(String, String, String)] = [
            ("Call Recordings", "Call Recordings", "11-Call-Recordings"),
            ("Call Forwarding & Waiting", "Call Forwarding & Waiting", "12-Call-Forwarding-Waiting"),
            ("Quick Responses", "Quick Responses", "13-Quick-Responses"),
            ("Sounds & Vibration", "Sounds & Vibration", "14-Sounds-Vibration"),
            ("Accessibility", "Accessibility", "15-Accessibility"),
            ("Wi-Fi Calling", "Wi-Fi Calling", "16-WiFi-Calling"),
            ("Caller ID & Spam Protection", "Caller ID & Spam", "17-Caller-ID-Spam-Settings")
        ]
        for (button, title, filename) in pages {
            tapButton(button)
            capture(title, filename)
            if title == "Quick Responses" {
                tapButton("Add custom response")
                capture("Add Custom Response", "29-Quick-Response-Editor")
                app.buttons["Back"].tap()
            }
            app.buttons["Back"].tap()
        }
        assertNoHandoff()
    }

    func testCaptureFiveAdvancedPhoneSettingsPages() {
        app.buttons["phoneBottomTab_Home"].tap()
        tapButton("Phone menu")
        tapButton("Phone Settings")
        tapButton("Blocked Numbers")
        capture("Blocked Numbers", "18-Blocked-Numbers-Settings")
        app.buttons["Back"].tap()
        tapButton("SIM & Network")
        capture("SIM & Network", "19-SIM-Network")
        app.buttons["Back"].tap()
        tapButton("Advanced / Diagnostics")
        capture("Advanced Settings", "20-Advanced-Settings")
        tapButton("SIP / Internet Calling Accounts")
        capture("SIP & Internet Calling", "21-SIP-Internet-Calling")
        app.buttons["Back"].tap()
        app.buttons["Back"].tap()
        tapButton("About Grapsee Phone")
        capture("About Grapsee Phone", "22-About-Grapsee-Phone")
        app.buttons["Back"].tap()
        assertNoHandoff()
    }

}
