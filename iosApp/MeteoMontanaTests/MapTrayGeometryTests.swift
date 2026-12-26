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

    func testFoldingShrinksOnlyTheMap() {
        XCTAssertEqual(g.progress(0), 0)
        XCTAssertEqual(g.progress(g.travel * 2), 1)
        XCTAssertEqual(g.clipTop, 200 + g.window - g.shrink)
        XCTAssertEqual(g.mapShift(1), -g.travel / 2)
    }

    func testTouchesAboveTheFirstCardBelongToTheMap() {
        XCTAssertEqual(g.touchTop(0), g.listTop)
        XCTAssertEqual(g.touchTop(10_000), g.clipTop)
    }

    func testPinCardRestsOnTheMapEdgeWithoutHidingThePin() {
        XCTAssertEqual(g.cardTop(116, minMap: 96, limit: 700), 200 + g.window - 116)
        XCTAssertEqual(g.cardTop(180, minMap: 96, limit: 700), 296)
        XCTAssertEqual(g.cardTop(180, minMap: 96, limit: 430), 250)
        XCTAssertEqual(g.cardTop(400, minMap: 96, limit: 430), 200)
    }

    func testSharedTextsWinAndListsAreComplete() {
        XCTAssertNotEqual(L("fl_filters"), "fl_filters")
        XCTAssertNotEqual(L("tab_radar"), "tab_radar")
        XCTAssertNotEqual(Cumbre.scoreLabel(90), Cumbre.scoreLabel(10))
    }

    func testWithTheKeyboardTheListGoesUpToTheControls() {
        var t = g
        t.typing = true
        XCTAssertEqual(t.listTop, t.controls + t.pill / 4)
        XCTAssertEqual(t.touchTop(0), t.listTop)
        XCTAssertEqual(t.mapShift(t.progress(0)), g.mapShift(1))
        XCTAssertEqual(t.foldedInsets(full: 844).top, g.foldedInsets(full: 844).top)
    }

    func testSearchingFramesTheWindowThatStaysVisible() {
        let insets = g.foldedInsets(full: 844)
        XCTAssertEqual(insets.top + g.mapShift(1), g.controls, accuracy: 0.01)
        XCTAssertEqual(844 - insets.bottom + g.mapShift(1), g.clipTop, accuracy: 0.01)
    }
}
