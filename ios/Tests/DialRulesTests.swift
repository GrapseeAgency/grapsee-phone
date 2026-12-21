import XCTest
@testable import PhoneCore
final class DialRulesTests: XCTestCase {
    func testNormalize() { XCTAssertEqual(DialRules.normalized("+1 (202) 555-0100"),"+12025550100"); XCTAssertEqual(DialRules.normalized("001"),"001") }
    func testRejectModifiers() { for value in ["", "+", "*1", "#21#", "1,2", "1;2", "1+23", "１２３","1/2","tel:12","12\n3",String(repeating:"1",count:16)] { XCTAssertNil(DialRules.normalized(value), value) } }
    func testReplaceAndSort() throws {
        let a=try XCTUnwrap(DialRules.saved([],raw:"200",label:" B "))
        let b=try XCTUnwrap(DialRules.saved(a,raw:"100",label:"A"))
        XCTAssertEqual(b.map(\.name),["A","B"])
        let c=try XCTUnwrap(DialRules.saved(b,raw:"2-00",label:"C"))
        XCTAssertEqual(c.map(\.name),["A","C"])
    }
    func testBounded() { let all=(1...50).map { SavedLine(number:String($0),name:"Line "+String($0)) }; XCTAssertNil(DialRules.saved(all,raw:"51",label:"Full")); XCTAssertNotNil(DialRules.saved(all,raw:"50",label:"Replace")); XCTAssertNil(DialRules.saved(all,raw:"1",label:" ")); XCTAssertNil(DialRules.saved(all,raw:"1",label:"bad\nlabel")) }
}
