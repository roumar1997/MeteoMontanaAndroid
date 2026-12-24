import CoreLocation
import UIKit
import XCTest
@testable import MeteoMontana

@MainActor
final class StoneEditorTests: XCTestCase {
    private let place = CLLocationCoordinate2D(latitude: 40.5, longitude: -4.1)
    private func fresh(_ school: String = "prueba-editor") -> StoneEditor { StoneEditor(schoolId: school, at: place) }

    func testEmptyStoneIsNotWorthKeepingAndOpensItsOnlyLine() {
        let e = fresh()
        XCTAssertFalse(e.worthKeeping)
        XCTAssertEqual(e.openLine, e.faces[0].blocks[0].id)
        XCTAssertNil(e.problem)
        e.faces[0].blocks[0].grade = "6a"
        XCTAssertTrue(e.worthKeeping)
    }

    func testPhotoWithoutLinesAndUntracedWallCannotBeSent() {
        let e = fresh()
        e.setPhoto(UIImage(), aspect: "N", on: e.faces[0].id)
        XCTAssertEqual(e.orientation, "N")
        e.addFace()
        e.setPhoto(UIImage(), aspect: "S", on: e.faces[1].id)
        XCTAssertEqual(e.orientation, "N", "la segunda foto no cambia hacia dónde mira la piedra")
        e.delete(e.faces[1].blocks[0])
        XCTAssertEqual(e.problem, .photoWithoutLines)
        e.geometry = "LINE"
        XCTAssertEqual(e.problem, .wallNotTraced)
    }

    func testNumbersFollowTheWallAcrossPhotos() {
        let e = fresh()
        e.addLine()
        e.addFace()
        XCTAssertEqual(e.number(0), 3)
        e.geometry = "LINE"
        e.direction = "RTL"
        XCTAssertEqual(e.number(0), 1)
        e.open(face: 0)
        XCTAssertEqual(e.number(0), 3)
    }

    func testOnePhotoOnlySendsTheStoneAspect() {
        let e = StoneEditor(schoolId: "x", at: place, photo: nil, aspect: "N")
        e.orientation = "S"
        XCTAssertEqual(e.orientationsJson, #"{"block":"S"}"#)
    }

    func testDraftKeepsEverything() throws {
        let e = fresh()
        defer { StoneDraftStore.clear(e.draftKey) }
        e.faces[0].blocks[0] = BoulderBlockForm(name: "Línea", grade: "7a", startType: "SEMI", line: [CGPoint(x: 0.1, y: 0.2), CGPoint(x: 0.5, y: 0.6)],
                                                descriptionText: "regleta", variant: "directa")
        e.geometry = "LINE"
        e.wall = [place, place]
        StoneDraftStore.save(e.draft, e.draftKey)
        let back = fresh()
        back.resume(try XCTUnwrap(StoneDraftStore.load(back.draftKey)))
        let line = back.faces[0].blocks[0]
        XCTAssertEqual([line.name, line.grade, line.startType, line.descriptionText, line.variant], ["Línea", "7a", "SEMI", "regleta", "directa"])
        XCTAssertEqual(line.line.count, 2)
        XCTAssertEqual(back.wall.count, 2)
        XCTAssertTrue(back.isWall)
    }

    /// El servidor guarda SEMI: si no se reconociera, editar la piedra borraría cómo se sale.
    func testEveryStoredStartTypeSurvivesEditing() {
        XCTAssertEqual(["STAND", "SIT", "SEMI", "JUMP", "TRAV"].map(startTypeForUi), ["PIE", "SIT", "SEMI", "LANCE", "TRAV"])
    }

    func testQueuedByOldVersionsStillReads() {
        let line = BoulderBlockForm(stored: ["name": "A", "descriptionText": "vieja", "line": [[0.1, 0.2]], "grade": NSNull()])
        XCTAssertEqual(line.descriptionText, "vieja")
        XCTAssertEqual(line.line, [CGPoint(x: 0.1, y: 0.2)])
        XCTAssertNil(line.grade)
    }
}

@MainActor
final class TopoDrawingTests: XCTestCase {
    private let long = [CGPoint(x: 0.1, y: 0.9), CGPoint(x: 0.3, y: 0.5), CGPoint(x: 0.1, y: 0.1)]

    func testTapAddsAPointAndUndoTakesItBack() {
        let d = TopoDrawing([[], long], first: 0)
        d.magnet = false
        d.tap(0.8, 0.8)
        d.tap(0.8, 0.4)
        XCTAssertEqual(d.current.count, 2)
        d.undo()
        XCTAssertEqual(d.current.count, 1)
    }

    /// Entrar con el segundo dedo para ampliar no puede dejar una raya ni ocupar un paso de deshacer.
    func testCancelLeavesEverythingAsItWas() {
        let d = TopoDrawing([long], first: 0)
        _ = d.strokeStart(0.9, 0.9)
        _ = d.strokePoint(0.8, 0.8)
        d.strokeCancel()
        XCTAssertEqual(d.current, long)
        XCTAssertFalse(d.canUndo)
    }

    func testTouchingAPointMovesItInsteadOfStartingAgain() {
        let d = TopoDrawing([long], first: 0)
        _ = d.strokeStart(0.3, 0.5)
        _ = d.strokePoint(0.4, 0.5)
        d.strokeEnd()
        XCTAssertEqual(d.current.count, 3)
        XCTAssertEqual(d.current[1].x, 0.4, accuracy: 0.001)
    }

    func testClearCanBeUndone() {
        let d = TopoDrawing([long], first: 0)
        d.clear()
        XCTAssertTrue(d.current.isEmpty)
        d.undo()
        XCTAssertEqual(d.current, long)
    }
}
