import Shared
import XCTest
@testable import MeteoMontana

/// El panel de administración: qué es un fallo y qué no, y cómo se dicen las cosas.
@MainActor
final class AdminTests: XCTestCase {
    private struct Broken: Error {}

    func testACancelledTaskIsNotAFailure() {
        XCTAssertTrue(CancellationError().isCancellation)
        XCTAssertTrue(URLError(.cancelled).isCancellation)
        XCTAssertFalse(URLError(.timedOut).isCancellation)
        XCTAssertFalse(Broken().isCancellation)
    }

    /// Denuncias decía a la vez «Algo ha fallado» y «Sin denuncias pendientes».
    func testAFailedReadIsNotAnEmptyList() async {
        let loader = AdminLoader<[Int]> { throw Broken() }
        await loader.load()
        XCTAssertNil(loader.value)
        guard case .failed = loader.state else { return XCTFail("tenía que decir que ha fallado") }
    }

    func testAFailedReloadKeepsWhatWasThere() async {
        var fails = false
        let loader = AdminLoader<[Int]> { if fails { throw Broken() } else { return [1, 2] } }
        await loader.load()
        fails = true
        await loader.load()
        XCTAssertEqual(loader.value, [1, 2])
    }

    /// Al abrir otra pantalla encima, SwiftUI corta la tarea de la de abajo: la lectura tiene que acabar igual.
    func testCancellingTheScreenDoesNotCutTheRead() async {
        let loader = AdminLoader<Int> { try await Task.sleep(nanoseconds: 50_000_000); return 7 }
        let screen = Task { await loader.load() }
        screen.cancel()
        await screen.value
        XCTAssertEqual(loader.value, 7)
    }

    func testDatesAreSaidInWords() throws {
        let now = try XCTUnwrap(adminDate("2026-12-25T12:00:00"))
        XCTAssertEqual(adminAgo("2026-12-25T11:59:40.123456", now: now), "ahora mismo")
        XCTAssertEqual(adminAgo("2026-12-25T11:20:00Z", now: now), "hace 40 min")
        XCTAssertEqual(adminAgo("2026-12-25T09:30:00", now: now), "hace 2 h")
        XCTAssertEqual(adminAgo("2026-12-22T12:00:00", now: now), "hace 3 días")
        XCTAssertEqual(adminAgo("2026-10-12T12:00:00", now: now), "el 12 de octubre")
        XCTAssertEqual(adminAgo(nil, now: now), "")
        XCTAssertEqual(adminAgo("roto", now: now), "")
    }

    func testNobodyIsShownByTheirIdentifier() {
        XCTAssertEqual(AdminPeople.shared.name("Xk29fjQ81aZ"), "Alguien")
        XCTAssertEqual(AdminPeople.shared.name("Xk29fjQ81aZ", fallback: "Nora"), "Nora")
        XCTAssertEqual(AdminPeople.shared.name("system:backfill"), "Automático")
    }

    /// Una piedra nueva no tiene con qué compararse.
    func testANewStoneHasNothingToCompare() throws {
        let vias = TopoParse.proposedVias(#"[{"name":"Techo","grade":"7a","photoUrl":"https://x/a.jpg","linePath":"[{\"x\":0.1,\"y\":0.9},{\"x\":0.2,\"y\":0.3}]"}]"#)
        let faces = AdminFace.all(vias: vias, cover: nil, target: nil)
        XCTAssertEqual(faces.count, 1)
        let face = try XCTUnwrap(faces.first)
        XCTAssertFalse(face.comparable)
        XCTAssertEqual(face.lines.first?.name, "Techo")
        XCTAssertEqual(face.newPhoto, "https://x/a.jpg")
    }
}
