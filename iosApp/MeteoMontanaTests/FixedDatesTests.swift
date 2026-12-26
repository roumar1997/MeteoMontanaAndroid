import XCTest
import Shared
@testable import MeteoMontana

/// Lo que se guarda y se envía no depende del calendario ni de las cifras del iPhone.
final class FixedDatesTests: XCTestCase {

    /// 26 de diciembre de 2026 a mediodía, en la zona del móvil.
    private func day() throws -> Date {
        try XCTUnwrap(Calendar(identifier: .gregorian).date(from: DateComponents(year: 2026, month: 12, day: 26, hour: 12)))
    }

    func testElFormatoUsaSiempreElCalendarioGregoriano() throws {
        let f = FixedDates.formatter("yyyy-MM-dd")
        XCTAssertEqual(f.calendar.identifier, .gregorian)
        XCTAssertEqual(f.locale.identifier, "en_US_POSIX")
        XCTAssertEqual(f.string(from: try day()), "2026-12-26")
    }

    func testRocaYRocodromoApuntanElMismoDia() throws {
        let day = try day()
        XCTAssertEqual(todayIso(day), "2026-12-26")
        XCTAssertEqual(IsoDay.text(day), "2026-12-26")
        XCTAssertEqual(SchoolDays.iso(day), "2026-12-26")
        let gym = GymDates.local(day)
        XCTAssertEqual([gym.year, gym.monthNumber, gym.dayOfMonth], [2026, 12, 26])
        XCTAssertEqual(IsoDay.text(GymDates.date(gym)), "2026-12-26")
    }
}
