import XCTest
@testable import MeteoMontana

/// Mismas cuentas que `MapTrayGeometryTest.kt` de Android.
final class MapTrayGeometryTests: XCTestCase {
    private let g = MapTrayGeometry.fitting(height: 844, controls: 200)

    func testWindowIsAProportionWithLimits() {
        XCTAssertEqual(g.window, 844 * 0.268, accuracy: 0.01)
        XCTAssertEqual(MapTrayGeometry.fitting(height: 400, controls: 0).window, 150)
        XCTAssertEqual(MapTrayGeometry.fitting(height: 2000, controls: 0).window, 280)
    }

    func testFoldingMovesHeaderAndWindow() {
        XCTAssertEqual(g.progress(0), 0)
        XCTAssertEqual(g.progress(g.travel * 2), 1)
        XCTAssertEqual(g.controlsBottom(1), 200 - g.header)
        XCTAssertEqual(g.mapShift(1), -g.travel / 2)
    }

    func testTouchesAboveTheFirstCardBelongToTheMap() {
        XCTAssertEqual(g.touchTop(0), g.listTop)
        XCTAssertEqual(g.touchTop(10_000), g.clipTop(1))
    }

    func testSharedTextsWinAndListsAreComplete() {
        XCTAssertNotEqual(L("fl_filters"), "fl_filters")
        XCTAssertNotEqual(L("tab_radar"), "tab_radar")
        XCTAssertNotEqual(Cumbre.scoreLabel(90), Cumbre.scoreLabel(10))
    }
}
