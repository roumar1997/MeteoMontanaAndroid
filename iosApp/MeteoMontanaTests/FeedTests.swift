import Shared
import XCTest
@testable import MeteoMontana

/// Lo que se lee en una publicación y cómo se cargan las páginas del Feed.
final class FeedTests: XCTestCase {
    func testAStoneHasItsNumberAndALineItsName() {
        XCTAssertEqual(post(1, kind: "NEW_BLOCK", block: "6").title, L("fl_stone_n", "6"))
        XCTAssertEqual(post(1, block: "6", line: "El mundo al revés").title, "El mundo al revés")
    }

    func testARouteAndAProblemAreNotTheSame() {
        XCTAssertEqual(post(1, kind: "NEW_LINE", line: "A", discipline: "route").kindLabel, L("fd_kind_route"))
        XCTAssertEqual(post(1, kind: "NEW_LINE", line: "A", discipline: "BOULDER").kindLabel, L("fd_kind_boulder"))
        XCTAssertEqual(post(1, line: "A").kindLabel, L("fd_kind_ascent"))
    }

    func testThePlaceSaysHowItWasDoneOnlyInAnAscent() {
        XCTAssertTrue(post(1, line: "A", flash: true).place.contains(L("fd_flash")))
        XCTAssertFalse(post(1, kind: "NEW_LINE", line: "A", flash: true).place.contains(L("fd_flash")))
    }

    func testTheRankingGoesBackSixMonthsAcrossTheYear() throws {
        let february = try XCTUnwrap(Calendar(identifier: .gregorian).date(from: DateComponents(year: 2027, month: 2, day: 10)))
        let options = RankingScope.options(now: february)
        XCTAssertEqual(options.first, RankingScope())
        XCTAssertEqual(options.dropFirst().map(\.month), [2, 1, 12, 11, 10, 9])
        XCTAssertEqual(options.last?.year, 2026)
    }

    @MainActor func testAFailedPageKeepsWhatWasLoaded() async {
        var answers: [Result<[FeedPost], Error>] = [.success([post(3, line: "A"), post(2, line: "B")]), .failure(URLError(.badServerResponse))]
        let pager = FeedPager(pageSize: 2) { _ in try answers.removeFirst().get() }
        await pager.load()
        await pager.loadMore()
        XCTAssertEqual(pager.posts.map(\.id), [3, 2])
        XCTAssertTrue(pager.moreFailed)
        XCTAssertFalse(pager.endReached)
    }

    @MainActor func testWithoutNetworkAndNothingLoadedItSaysSo() async {
        let pager = FeedPager(pageSize: 2) { _ in throw URLError(.notConnectedToInternet) }
        await pager.load()
        XCTAssertEqual(pager.failure, .offline)
        XCTAssertFalse(pager.loading)
    }

    private func post(_ id: Int64, kind: String = "TICK", block: String? = nil, line: String? = nil, discipline: String? = nil, flash: Bool = false) -> FeedPost {
        FeedPost(id: id, kind: kind, createdAt: "2026-12-24T10:00:00", author: FeedAuthor(uid: "u", username: "ana", displayName: nil, photoUrl: nil, isPublic: true),
                 schoolId: "z", schoolName: "Zarzalejo", blockId: "b", blockName: block, lineId: line.map { "l-" + $0 }, lineName: line, grade: nil,
                 discipline: discipline, rockType: nil, photoPath: nil, linePath: nil, likeCount: 0, likedByMe: false, commentCount: 0, mine: false,
                 startType: nil, caption: nil, photoUrl: nil, blockLines: nil, otherFacesLines: 0, sectorName: nil, onsight: false, flash: flash, attempts: nil)
    }
}
