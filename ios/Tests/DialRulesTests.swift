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
    func testReplaceAndSort() throws {
        let a=try XCTUnwrap(DialRules.saved([],raw:"200",label:" B "))
        let b=try XCTUnwrap(DialRules.saved(a,raw:"100",label:"A"))
        XCTAssertEqual(b.map(\.name),["A","B"])
        let c=try XCTUnwrap(DialRules.saved(b,raw:"2-00",label:"C"))
        XCTAssertEqual(c.map(\.name),["A","C"])
    }
    func testBounded() { let all=(1...50).map { SavedLine(number:String($0),name:"Line "+String($0)) }; XCTAssertNil(DialRules.saved(all,raw:"51",label:"Full")); XCTAssertNotNil(DialRules.saved(all,raw:"50",label:"Replace")); XCTAssertNil(DialRules.saved(all,raw:"1",label:" ")); XCTAssertNil(DialRules.saved(all,raw:"1",label:"bad\nlabel")) }
}
