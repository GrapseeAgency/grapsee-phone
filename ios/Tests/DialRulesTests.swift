import XCTest
@testable import PhoneCore
final class DialRulesTests: XCTestCase {
    func testNormalize() { XCTAssertEqual(DialRules.normalized("+1 (202) 555-0100"),"+12025550100"); XCTAssertEqual(DialRules.normalized("001"),"001") }
    func testRejectModifiers() { for value in ["", "+", "*1", "#21#", "1,2", "1;2", "1+23","1/2","tel:12","12\n3",String(repeating:"1",count:16)] { XCTAssertNil(DialRules.normalized(value), value) } }
    func testLocalizedInternationalPasteHasOneExactReviewNumber() throws {
        let formats = ["+১\u{202F}(২০২) ৫৫৫-০১০০", "+١\u{00A0}٢٠٢ ٥٥٥ ٠١٠٠", "＋１ (２０２) ５５５-０１００", "+۱ ۲۰۲ ۵۵۵ ۰۱۰۰"]
        for raw in formats { XCTAssertEqual(DialRules.normalized(raw), "+12025550100", raw) }
        XCTAssertEqual(DialRules.normalized("০০১"), "001")
        for raw in ["1\u{202E}23", "1\u{200D}23", "1⁄2", "1٢＋3", "1²2", "+১;২", "tel:+১", "＋+১২"] {
            XCTAssertNil(DialRules.normalized(raw), raw)
        }
        let saved = try XCTUnwrap(DialRules.saved([], raw: formats[0], label: "Fictional line"))
        XCTAssertEqual(DialRules.saved(saved, raw: formats[3], label: "Updated"),
                       [SavedLine(number: "+12025550100", name: "Updated")])
    }
    func testOptionalInternationalTrunkMarkerRequiresExplicitCorrection() {
        let blocked = ["+1 (0) (202) 555-0142", "＋১ ( ٠ ) (২০২) ৫৫৫-০১৪২", "+1 (.０.) 202-555-0142"]
        for raw in blocked {
            let draft = DialRules.inspect(raw)
            XCTAssertTrue(draft.requiresInternationalFormat, raw)
            XCTAssertNil(draft.number, raw)
            XCTAssertNil(DialRules.normalized(raw), raw)
            XCTAssertNil(DialRules.saved([], raw: raw, label: "Fictional line"), raw)
        }
        let corrected = DialRules.inspect("+1 (202) 555-0142")
        XCTAssertEqual(corrected.number, "+12025550142")
        XCTAssertFalse(corrected.requiresInternationalFormat)
        XCTAssertEqual(DialRules.normalized("+39 (06) 12"), "+390612")
        XCTAssertEqual(DialRules.normalized("+39 06 12"), "+390612")
        XCTAssertEqual(DialRules.normalized("(0) 12"), "012")
        XCTAssertFalse(DialRules.inspect("+1 (0) 2#").requiresInternationalFormat)
        XCTAssertNil(DialRules.normalized("+1 (0) 2#"))
    }
    func testMalformedGroupingNeverBecomesDialable() {
        for raw in ["(123", "123)", "1()23", "1((2))3", "(+1)23", "1( )23", "1(2(3)4)"] {
            XCTAssertNil(DialRules.normalized(raw), raw)
        }
        XCTAssertEqual(DialRules.normalized("(12) (34)"), "1234")
    }
    func testReplaceAndSort() throws {
        let a=try XCTUnwrap(DialRules.saved([],raw:"200",label:" B "))
        let b=try XCTUnwrap(DialRules.saved(a,raw:"100",label:"A"))
        XCTAssertEqual(b.map(\.name),["A","B"])
        let c=try XCTUnwrap(DialRules.saved(b,raw:"2-00",label:"C"))
        XCTAssertEqual(c.map(\.name),["A","C"])
    }
    func testStoredLinesRejectCorruptionInsteadOfSilentlyMergingOrNormalizing() throws {
        let saved = [SavedLine(number: "+12025550142", name: "Example"), SavedLine(number: "001", name: "Local")]
        XCTAssertEqual(try DialRules.validatedStoredLines(saved), saved)
        XCTAssertThrowsError(try DialRules.validatedStoredLines(saved + [saved[0]]))
        XCTAssertThrowsError(try DialRules.validatedStoredLines([SavedLine(number: "00-1", name: "Local")]))
        XCTAssertThrowsError(try DialRules.validatedStoredLines([SavedLine(number: "001", name: " Local ")]))
    }
    func testSnapshotAssociationsRequireExistingContactAndValidKeys() {
        let lines = [SavedLine(number: "001", name: "Local")]
        XCTAssertTrue(DialRules.validLocalAssociations(lines: lines, favorites: ["001"], assignments: ["2":"001"], notes: ["001":"Private note"]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: ["001","001"], assignments: [:], notes: [:]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: ["002"], assignments: [:], notes: [:]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: [], assignments: ["1":"001"], notes: [:]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: [], assignments: ["2":"002"], notes: [:]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: [], assignments: [:], notes: ["002":"Old note"]))
        XCTAssertFalse(DialRules.validLocalAssociations(lines: lines, favorites: [], assignments: [:], notes: ["001":String(repeating: "a", count: 2001)]))
    }
    func testBounded() { let all=(1...50).map { SavedLine(number:String($0),name:"Line "+String($0)) }; XCTAssertNil(DialRules.saved(all,raw:"51",label:"Full")); XCTAssertNotNil(DialRules.saved(all,raw:"50",label:"Replace")); XCTAssertNil(DialRules.saved(all,raw:"1",label:" ")); XCTAssertNil(DialRules.saved(all,raw:"1",label:"bad\nlabel")) }
}

final class PhonePreferencesTests: XCTestCase {
    func testLocalReplyEditsReorderDeleteAndRoundTrip() throws {
        var preferences = PhonePreferences()
        preferences.replies = []
        XCTAssertTrue(preferences.saveReply(" First ", at: nil))
        XCTAssertTrue(preferences.saveReply("Second", at: nil))
        XCTAssertTrue(preferences.moveReply(at: 1, by: -1))
        XCTAssertEqual(preferences.replies, ["Second", "First"])
        XCTAssertTrue(preferences.saveReply("Updated", at: 1))
        XCTAssertTrue(preferences.removeReply(at: 0))
        preferences.haptics = .crisp
        preferences.largeKeypad = true
        preferences.callWarningsEnabled = false
        XCTAssertEqual(try JSONDecoder().decode(PhonePreferences.self, from: JSONEncoder().encode(preferences)), preferences)
        XCTAssertTrue(preferences.isValid)
    }
    func testInvalidLocalReplyInputsDoNotMutatePreferences() {
        var preferences = PhonePreferences()
        let original = preferences
        XCTAssertFalse(preferences.saveReply(" ", at: nil))
        XCTAssertFalse(preferences.saveReply("bad\u{0000}reply", at: 0))
        XCTAssertFalse(preferences.saveReply(String(repeating: "a", count: 281), at: nil))
        XCTAssertFalse(preferences.moveReply(at: 0, by: -1))
        XCTAssertFalse(preferences.moveReply(at: 0, by: Int.max))
        XCTAssertFalse(preferences.removeReply(at: -1))
        XCTAssertEqual(preferences, original)
        preferences.replies = Array(repeating: "Valid", count: PhonePreferences.maximumReplies)
        XCTAssertFalse(preferences.saveReply("Extra", at: nil))
        preferences.replies.append("Extra")
        XCTAssertFalse(preferences.isValid)
    }
}
