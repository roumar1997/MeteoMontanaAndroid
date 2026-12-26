import CoreLocation
import Shared
import UIKit
import XCTest
@testable import MeteoMontana

@MainActor
final class StoneEditorTests: XCTestCase {
    private let place = CLLocationCoordinate2D(latitude: 40.5, longitude: -4.1)
    private func fresh(_ school: String = "prueba-editor") -> StoneEditor { StoneEditor(schoolId: school, at: place) }

    private func withPhotos(_ count: Int) -> StoneEditor {
        StoneEditor(schoolId: "x", at: place, photos: (0..<count).map { _ in StoneShot(image: UIImage()) })
    }

    func testWithAPhotoItStartsByAskingItsFirstLineAndWithoutItGoesToTheReview() {
        let e = withPhotos(1)
        XCTAssertTrue(e.stage == .photo)
        XCTAssertEqual(e.openLine, e.faces[0].blocks[0].id)
        XCTAssertTrue(e.next == .review)
        XCTAssertTrue(fresh().stage == .review)
        XCTAssertNil(fresh().openLine)
    }

    func testItGoesPhotoByPhotoAndAPhotoCanBeSkipped() {
        let e = withPhotos(2)
        e.draw(nil)
        XCTAssertTrue(e.back(), "de dibujar se vuelve a las líneas de esa foto")
        e.delete(e.faces[0].blocks[0])
        XCTAssertTrue(e.next == .skipPhoto)
        e.advance()
        XCTAssertEqual(e.face, 1)
        XCTAssertEqual(e.openLine, e.faces[1].blocks[0].id)
        e.faces[1].blocks[0].grade = "6a"
        e.advance()
        XCTAssertTrue(e.stage == .review)
        XCTAssertNil(e.problem, "la foto saltada no se pierde al enviar")
        XCTAssertFalse(e.back())
    }

    func testAPhotoIsChosenWithoutLeavingTheLinesAndItSaysWhichIsMissing() {
        let e = withPhotos(2)
        XCTAssertEqual(e.undrawnPhotos, [1, 2])
        e.visit(face: 1)
        XCTAssertEqual(e.face, 1)
        XCTAssertEqual(e.stage, .photo)
        XCTAssertEqual(e.openLine, e.faces[1].blocks[0].id)
        e.faces[1].blocks[0].line = [CGPoint(x: 0, y: 1), CGPoint(x: 0, y: 0)]
        XCTAssertEqual(e.undrawnPhotos, [1])
        XCTAssertNotNil(e.undrawnNote)
        e.faces[0].blocks[0].line = e.faces[1].blocks[0].line
        XCTAssertNil(e.undrawnNote)
        e.delete(e.faces[1].blocks[0])
        XCTAssertEqual(e.undrawnPhotos, [2], "sin líneas tampoco está dibujada")
    }

    func testAnotherLineFoldsTheOneBeforeAndDoesNotPileUpBlanks() {
        let e = withPhotos(1)
        e.faces[0].blocks[0].grade = "6a"
        e.another()
        XCTAssertEqual(e.openLine, e.faces[0].blocks[1].id)
        e.toggle(e.faces[0].blocks[0].id)
        e.another()
        XCTAssertEqual(e.faces[0].blocks.count, 2)
        XCTAssertEqual(e.openLine, e.faces[0].blocks[1].id)
    }

    func testADraftGoesBackToThePhotoWhereItWasLeft() throws {
        let e = withPhotos(3)
        e.advance()
        var draft = e.draft
        XCTAssertEqual(draft.photo, 1)
        let back = fresh()
        back.resume(draft)
        XCTAssertEqual(back.face, 1)
        XCTAssertTrue(back.stage == .photo)
        draft.photo = nil
        back.resume(draft)
        XCTAssertTrue(back.stage == .review, "los guardados antes de haber recorrido van al repaso")
    }

    func testOnlyNeighbourGradesMakeAPair() {
        XCTAssertEqual(GradeRangeUI.toggle("6A+", "6B"), "6A+/6B")
        XCTAssertEqual(GradeRangeUI.toggle("6A+", "8B"), "8B")
    }

    func testALineAddedAndLeftBlankDoesNotStay() {
        let e = fresh()
        e.addLine()
        e.advance()
        XCTAssertEqual(e.faces[0].blocks.count, 1)
        e.addLine()
        e.faces[0].blocks[1].grade = "6a"
        e.advance()
        XCTAssertEqual(e.faces[0].blocks.count, 2)
    }

    func testTheGuessedSectorGivesWayToTheChosenOne() {
        let e = fresh()
        e.guess(sector: "a")
        e.guess(sector: "b")
        XCTAssertEqual(e.sectorId, "b")
        XCTAssertTrue(e.sectorGuessed)
        e.pick(sector: "c")
        e.guess(sector: "a")
        XCTAssertEqual(e.sectorId, "c")
    }

    func testEmptyStoneIsNotWorthKeeping() {
        let e = fresh()
        XCTAssertFalse(e.worthKeeping)
        XCTAssertNil(e.problem)
        e.faces[0].blocks[0].grade = "6a"
        XCTAssertTrue(e.worthKeeping)
    }

    func testPhotoWithoutLinesAndUntracedWallCannotBeSent() {
        let e = fresh()
        e.setPhoto(UIImage(), aspect: "N", on: e.faces[0].id)
        XCTAssertEqual(e.orientation, "N")
        e.addPhoto(UIImage(), aspect: "S")
        XCTAssertEqual(e.orientation, "N", "la segunda foto no cambia hacia dónde mira la piedra")
        e.delete(e.faces[1].blocks[0])
        XCTAssertEqual(e.problem, .photoWithoutLines)
        e.geometry = "LINE"
        XCTAssertEqual(e.problem, .wallNotTraced)
    }

    func testNumbersFollowTheWallAcrossPhotos() {
        let e = fresh()
        e.addLine()
        e.setPhoto(UIImage(), aspect: nil, on: e.faces[0].id)
        e.addPhoto(UIImage(), aspect: nil)
        XCTAssertEqual(e.number(0), 3)
        e.geometry = "LINE"
        e.direction = "RTL"
        XCTAssertEqual(e.number(0), 1)
        e.open(face: 0)
        XCTAssertEqual(e.number(0), 3)
    }

    func testOnePhotoOnlySendsTheStoneAspect() {
        let e = StoneEditor(schoolId: "x", at: place, photos: [StoneShot(image: UIImage(), aspect: "N")])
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
        back.resume(try XCTUnwrap(StoneDraftStore.load(e.draftKey)))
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
        d.joins = false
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
        d.undo()
        XCTAssertEqual(d.current.count, 2, "deshacer quita el último punto de la línea, no el trazo cancelado")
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
