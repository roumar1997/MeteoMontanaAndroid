import XCTest
import SwiftUI
@testable import MeteoMontana

/// TopoSharedSegments.swift (tramos compartidos) es
/// un ESPEJO MANUAL de TopoRenderer.kt. Estos tests reproducen los MISMOS casos
/// que SharedSegmentsTest.kt de Android: si un espejo diverge del Kotlin, la
/// paridad del editor de topos se rompe y aquí salta en rojo.
final class TopoSharedTests: XCTestCase {

    // Vía existente: diagonal con 4 vértices (idéntico al test Kotlin).
    private let existing: [CGPoint] = [
        CGPoint(x: 0.10, y: 0.90), CGPoint(x: 0.20, y: 0.70),
        CGPoint(x: 0.30, y: 0.50), CGPoint(x: 0.40, y: 0.30)]

    // ── Tramos compartidos ─────────────────────────────────────────────────

    func testIdenticalSegmentsDetectedAsShared() {
        let a = [CGPoint(x: 0.5, y: 0.9), CGPoint(x: 0.5, y: 0.5), CGPoint(x: 0.3, y: 0.2)]
        let b = [CGPoint(x: 0.5, y: 0.9), CGPoint(x: 0.5, y: 0.5), CGPoint(x: 0.7, y: 0.2)]
        let shared = TopoShared.sharedSegmentLines([a, b])
        // El tramo (0.5,0.9)-(0.5,0.5) lo comparten la 0 y la 1; el resto no.
        XCTAssertEqual(shared.count, 1)
        XCTAssertEqual(shared.values.first, [0, 1])
    }

    func testSingleLineSharesNothing() {
        XCTAssertTrue(TopoShared.sharedSegmentLines([existing]).isEmpty)
    }

    /// Entrar y salir a mitad de un tramo de otra también es camino compartido (puente a TopoJoin.kt).
    func testAStretchInsideALongSegmentIsShared() {
        let wall = [CGPoint(x: 0.5, y: 0.9), CGPoint(x: 0.5, y: 0.1)]
        let line = [CGPoint(x: 0.1, y: 0.8), CGPoint(x: 0.5, y: 0.7), CGPoint(x: 0.5, y: 0.3), CGPoint(x: 0.9, y: 0.2)]
        XCTAssertEqual(TopoShared.sharedSegmentLines(TopoShared.withSharedVertices([wall, line])).count, 1)
    }

    // ── De arriba abajo (puente a TopoRenderer.kt) ─────────────────────────

    /// Dibujada como se escala, el número saldría abajo y «SIT» arriba.
    func testALineDrawnUpwardsIsTurnedAround() {
        let up = existing, down = Array(existing.reversed())
        XCTAssertEqual(TopoShared.fromTopToStart(up, startType: "SIT").first?.y ?? 0, 0.30, accuracy: 0.0001)
        XCTAssertEqual(TopoShared.fromTopToStart(down, startType: "SIT").first?.y ?? 0, 0.30, accuracy: 0.0001)
        XCTAssertEqual(TopoShared.fromTopToStart(up, startType: nil).last?.y ?? 0, 0.90, accuracy: 0.0001)
    }

    func testATraverseAndAnAlmostFlatLineStayAsTheyWereDrawn() {
        XCTAssertEqual(TopoShared.fromTopToStart(existing, startType: "TRAV").first?.y ?? 0, 0.90, accuracy: 0.0001)
        let flat = [CGPoint(x: 0.1, y: 0.52), CGPoint(x: 0.9, y: 0.50)]
        XCTAssertEqual(TopoShared.fromTopToStart(flat, startType: nil).first?.x ?? 0, 0.1, accuracy: 0.0001)
    }

    // ── Reparto de los círculos (puente a TopoBadges.kt) ───────────────────

    func testBadgesThatShareTheirStartAreReadSideBySide() {
        let a = [CGPoint(x: 0.5, y: 0.5), CGPoint(x: 0.2, y: 0.9)]
        let b = [CGPoint(x: 0.5, y: 0.5), CGPoint(x: 0.8, y: 0.9)]
        let places = TopoShared.badges([(points: a, number: true, start: true), (points: b, number: true, start: false)],
                                       size: CGSize(width: 300, height: 300), numberSpacing: 22, startSpacing: 25)
        let first = places[0].number!, second = places[1].number!
        XCTAssertGreaterThanOrEqual(hypot(first.x - second.x, first.y - second.y), 21)
        XCTAssertNotNil(places[0].start)
        XCTAssertNil(places[1].start)
    }
}
