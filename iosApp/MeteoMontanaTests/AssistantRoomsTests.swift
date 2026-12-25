@testable import MeteoMontana
import XCTest

final class AssistantRoomsTests: XCTestCase {
    private let school = UUID(), stone = UUID()

    func testManagesTheLastToAppear() {
        var rooms = AssistantRooms()
        rooms.appear(school, AssistantRoom(lift: 200))
        rooms.appear(stone, AssistantRoom(hidden: true))
        XCTAssertTrue(rooms.current.hidden)
        rooms.disappear(stone)
        XCTAssertEqual(rooms.current, AssistantRoom(lift: 200))
        rooms.disappear(school)
        XCTAssertEqual(rooms.current, AssistantRoom())
    }

    /// SwiftUI avisa a veces dos veces de que algo aparece: al irse no puede quedar nada suyo.
    func testAppearingTwiceLeavesNothingBehind() {
        var rooms = AssistantRooms()
        rooms.appear(school, AssistantRoom(lift: 300))
        rooms.appear(school, AssistantRoom(lift: 120))
        XCTAssertEqual(rooms.current.lift, 120)
        rooms.disappear(school)
        XCTAssertEqual(rooms.current.lift, 0)
    }

    func testChangeOnlyCountsWhileShown() {
        var rooms = AssistantRooms()
        rooms.change(school, AssistantRoom(lift: 90))
        XCTAssertEqual(rooms.current.lift, 0)
        rooms.appear(school, AssistantRoom(lift: 90))
        rooms.change(school, AssistantRoom(lift: 40))
        XCTAssertEqual(rooms.current.lift, 40)
    }
}
