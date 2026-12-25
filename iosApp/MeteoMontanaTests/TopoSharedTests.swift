import XCTest
import SwiftUI
@testable import MeteoMontana

/// TopoSharedSegments.swift (tramos compartidos + abanico) es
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

    // ── Abanico de badges ──────────────────────────────────────────────────

    func testFanOffsetsSeparatesCoincidentAnchorsCentered() {
        let p = CGPoint(x: 0.5, y: 0.5)
        let offsets = TopoShared.fanOffsets([p, p, CGPoint(x: 0.9, y: 0.9)], spacing: 10)
        // Los dos que coinciden se reparten centrados: -5 y +5; el tercero 0.
        XCTAssertEqual(offsets[0], -5, accuracy: 0.001)
        XCTAssertEqual(offsets[1], 5, accuracy: 0.001)
        XCTAssertEqual(offsets[2], 0, accuracy: 0.001)
    }
}
