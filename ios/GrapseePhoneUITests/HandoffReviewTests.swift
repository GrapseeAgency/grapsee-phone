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

        assertDraftStatus("Handoff canceled. Your number is still on the keypad.")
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
