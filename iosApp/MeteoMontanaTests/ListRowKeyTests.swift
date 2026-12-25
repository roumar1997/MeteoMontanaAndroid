import XCTest
@testable import MeteoMontana

final class ListRowKeyTests: XCTestCase {
    func testARepeatedItemIsAnotherRow() {
        let rows = ListRowKey.of(["ana", "luis", "ana"], id: { $0 })
        XCTAssertEqual(Set(rows.map(\.id)).count, 3)
        XCTAssertEqual(rows.map(\.index), [0, 1, 2])
        XCTAssertEqual(rows.map(\.row), ["ana", "luis", "ana"])
    }

    func testTheKeyDoesNotDependOnThePosition() {
        let before = ListRowKey.of(["ana", "luis"], id: { $0 })
        let after = ListRowKey.of(["eva", "ana", "luis"], id: { $0 })
        XCTAssertEqual(before[1].id, after[2].id)
    }
}
