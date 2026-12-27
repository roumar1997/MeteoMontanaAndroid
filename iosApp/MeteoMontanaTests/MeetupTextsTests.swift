import XCTest
@testable import MeteoMontana

final class MeetupTextsTests: XCTestCase {
    private let today = MeetupDays.date("2026-12-24")!

    func testNextDaysCrossTheYear() {
        XCTAssertEqual(MeetupDays.next(3, from: MeetupDays.date("2026-12-30")!), ["2026-12-30", "2026-12-31", "2027-01-01"])
    }

    func testFarDaysSayTheMonth() {
        XCTAssertTrue(MeetupDays.label("2026-12-26", today: today).hasSuffix(" 26"))
        XCTAssertFalse(MeetupDays.label("2027-03-26", today: today).hasSuffix(" 26"))
        XCTAssertEqual(MeetupDays.label("roto", today: today), "roto")
    }

    func testDaysLeft() {
        XCTAssertEqual(MeetupDays.left("2026-12-24", today: today), L("fl_today"))
        XCTAssertEqual(MeetupDays.left("2026-12-25", today: today), L("fl_meetup_tomorrow"))
        XCTAssertEqual(MeetupDays.left("2027-01-02", today: today), L("fl_meetup_in_days", 9))
        XCTAssertNil(MeetupDays.left("2026-12-23", today: today))
        XCTAssertEqual(MeetupDays.full("roto"), "roto")
    }

    func testGradeRange() {
        XCTAssertEqual(gradeRange("6a", "6c"), "6A–6C")
        XCTAssertEqual(gradeRange("6a", nil), "6A")
        XCTAssertNil(gradeRange(nil, "7a"))
    }
}

final class MeetupGearTests: XCTestCase {
    func testOldGearWithTrueStillCounts() {
        XCTAssertEqual(parseGear("{\"cuerda\":true,\"grigri\":false,\"cintas\":12}"), ["cuerda": 1, "cintas": 12])
    }

    func testBoulderMeetupsDoNotListRopes() {
        let text = gearSummaryText("{\"cuerda\":1,\"crashpads\":2}", discipline: "BOULDER", gym: false)
        XCTAssertTrue(text.hasPrefix("2 "))
        XCTAssertFalse(text.contains("·"))
    }

    func testGearRoundTrip() {
        XCTAssertEqual(parseGear(buildGearJson(["cintas": 10, "cuerda": 0])), ["cintas": 10])
    }
}
