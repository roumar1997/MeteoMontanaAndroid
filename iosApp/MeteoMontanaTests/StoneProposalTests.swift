import CoreLocation
import Shared
import UIKit
import XCTest
@testable import MeteoMontana

private func photo() -> UIImage {
    UIGraphicsImageRenderer(size: CGSize(width: 8, height: 8)).image { c in UIColor.brown.setFill(); c.fill(CGRect(x: 0, y: 0, width: 8, height: 8)) }
}

/// El orden de proponer una piedra. Gemelo de `ProposalStateTest.kt`.
@MainActor
final class StoneProposalTests: XCTestCase {
    private let here = CLLocationCoordinate2D(latitude: 40.5, longitude: -4.1)
    private func proposal() -> StoneProposal { StoneProposal(schoolId: "prueba-propuesta", schoolName: "Prueba") }
    private func name(_ next: StoneProposal.Next) -> String {
        switch next {
        case .photo: return "photo"
        case .photos: return "photos"
        case .form: return "form"
        case .placeByHand: return "place"
        case .same: return "same"
        }
    }

    func testAPhotoThatKnowsItsPlaceIsConfirmedOnTheMap() {
        let p = proposal()
        XCTAssertEqual(name(p.start()), "photo")
        guard case .placeByHand(let at, let place) = p.add(StoneShot(image: photo(), at: here)) else { return XCTFail("tenía que ir al mapa") }
        XCTAssertEqual(at?.latitude, here.latitude)
        XCTAssertEqual(place, .here)
        XCTAssertEqual(name(p.placed(here, blocks: [])), "photos")
        XCTAssertEqual(name(p.withPhotos(blocks: [])), "form")
        XCTAssertEqual(p.editor?.place.latitude, here.latitude)
        XCTAssertEqual(p.editor?.faces.count, 1)
    }

    func testAPhotoFromFarAwayIsPlacedByHand() {
        guard case .placeByHand(let at, let place) = proposal().start(with: StoneShot(image: photo(), farKm: 25)) else { return XCTFail("tenía que ir al mapa") }
        XCTAssertNil(at)
        XCTAssertEqual(place, .far(km: 25))
    }

    func testWithoutPlaceTheMapComesFirstAndOnlyOnce() {
        let p = proposal()
        XCTAssertEqual(name(p.start(with: StoneShot(image: photo()))), "place")
        XCTAssertEqual(name(p.placed(here, blocks: [])), "photos")
        XCTAssertEqual(name(p.add(StoneShot(image: photo()))), "photos")
        XCTAssertEqual(name(p.withPhotos(blocks: [])), "form")
        XCTAssertEqual(p.editor?.faces.count, 2)
    }

    func testGoingBackToThePhotosAddsAnotherWithoutLosingAnything() {
        let p = proposal()
        _ = p.start(with: StoneShot(image: photo()))
        _ = p.placed(here, blocks: [])
        _ = p.withPhotos(blocks: [])
        let stone = p.editor
        stone?.faces[0].blocks[0].name = "Escrita"
        XCTAssertEqual(name(p.backToPhotos()), "photos")
        XCTAssertEqual(p.shotsInUse, [0], "con líneas no se quita desde ahí")
        XCTAssertEqual(name(p.add(StoneShot(image: photo()))), "photos")
        XCTAssertEqual(name(p.withPhotos(blocks: [])), "form")
        XCTAssertTrue(p.editor === stone)
        XCTAssertEqual(stone?.faces.map { $0.blocks[0].name }, ["Escrita", ""])
        XCTAssertEqual(stone?.face, 1, "se va a la nueva")
        XCTAssertEqual(name(p.backToPhotos()), "photos")
        p.remove(1)
        XCTAssertEqual(name(p.withPhotos(blocks: [])), "form")
        XCTAssertEqual(stone?.faces.count, 1)
        XCTAssertEqual(stone?.face, 0)
    }

    func testStonesOnTheSameSpotAreShownApart() {
        func stone(_ id: String, _ created: String) -> Block {
            Block(id: id, schoolId: "s", type: "BLOCK", name: id, lat: 40.5, lon: -4.1, photoPath: nil, description: nil, createdByUid: "u", createdAt: created,
                  lines: [], sectorBlockId: nil, discipline: "BOULDER", geometry: "POINT", path: nil, direction: "LTR", faces: [], sectorDisciplines: nil)
        }
        let spots = StonePlace.shared.spread(blocks: [stone("2", "b"), stone("1", "a")])
        XCTAssertEqual(Array(spots.keys), ["2"], "la más antigua se queda en su sitio")
        XCTAssertGreaterThan(abs((spots["2"]?.lon ?? -4.1) + 4.1), 0.00005)
    }

    func testChangingThePlaceKeepsWhatIsWritten() {
        let p = proposal()
        _ = p.start()
        XCTAssertEqual(name(p.withoutPhoto()), "place")
        XCTAssertEqual(name(p.placed(here, blocks: [])), "form")
        let stone = p.editor
        stone?.faces[0].blocks[0].name = "Escrita"
        XCTAssertEqual(name(p.placed(.init(latitude: 41, longitude: -4), blocks: [])), "form")
        XCTAssertTrue(p.editor === stone)
        XCTAssertEqual(stone?.place.latitude, 41)
    }

    func testClosingThePhotosKeepsThemForNextTime() {
        let p = proposal()
        _ = p.start(with: StoneShot(image: photo(), at: here))
        p.close(keepingPhotos: true)
        XCTAssertTrue(p.shots.isEmpty)
        XCTAssertEqual(name(p.start()), "place")
        p.remove(0)
        XCTAssertEqual(name(p.withoutPhoto()), "place")
    }

    func testTheNextStoneStartsBesideTheLastOne() {
        let p = proposal()
        _ = p.start()
        _ = p.placed(here, blocks: [])
        p.sent()
        XCTAssertEqual(name(p.another()), "photo")
        guard case .placeByHand(let at, _) = p.withoutPhoto() else { return XCTFail("tenía que ir al mapa") }
        XCTAssertEqual(at?.latitude, here.latitude)
    }
}

@MainActor
final class StoneDraftStoreTests: XCTestCase {
    private let here = CLLocationCoordinate2D(latitude: 40.5, longitude: -4.1)
    private let school = "prueba-borradores"
    private var documents: URL { FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0] }

    override func tearDown() async throws {
        for d in StoneDraftStore.all() where d.schoolId == school { StoneDraftStore.clear(d.key) }
    }

    private func mine() -> [StoneDraftStore.Summary] { StoneDraftStore.all().filter { $0.schoolId == school } }

    private func stone(_ line: String) -> StoneEditor {
        let e = StoneEditor(schoolId: school, schoolName: "Prueba", at: here, photos: [StoneShot(image: photo())])
        e.faces[0].blocks[0].name = line
        return e
    }

    func testSeveralAtOnceAndEachOneIsDroppedAlone() {
        let a = stone("Una"), b = stone("Otra")
        XCTAssertTrue(a.keep())
        XCTAssertTrue(b.keep())
        XCTAssertEqual(Set(mine().compactMap(\.firstLine)), ["Una", "Otra"])
        StoneDraftStore.clear(a.draftKey)
        XCTAssertEqual(mine().map(\.firstLine), ["Otra"])
        XCTAssertNotNil(StoneDraftStore.load(b.draftKey)?.faces.first?.photo, "borrar una no se lleva la foto de la otra")
    }

    func testKeepingAgainUpdatesTheSameOneAndLeavesNoOldPhotos() throws {
        let e = stone("Una")
        XCTAssertTrue(e.keep())
        XCTAssertTrue(e.keep())
        XCTAssertEqual(mine().count, 1)
        let files = try FileManager.default.contentsOfDirectory(atPath: documents.appendingPathComponent("borradores-piedra").path)
        XCTAssertEqual(files.filter { $0.hasPrefix(e.draftId) && $0.hasSuffix(".jpg") }.count, 1)
    }

    /// Las versiones publicadas guardaban una por escuela, con su nombre en el fichero.
    func testTheOneFromAnOldVersionStillOpens() throws {
        let folder = documents.appendingPathComponent("borradores-piedra", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try XCTUnwrap(photo().jpegData(compressionQuality: 0.8)).write(to: folder.appendingPathComponent(school + "-cara0.jpg"))
        let old: [String: Any] = ["schoolId": school, "lat": 40.5, "lon": -4.1, "name": "", "discipline": "BOULDER", "geometry": "POINT", "direction": "LTR",
                                  "path": [[Double]](), "savedAt": 1_700_000_000.0,
                                  "faces": [["photoFile": school + "-cara0.jpg", "blocks": [["name": "Vieja", "line": [[0.1, 0.2]]]]]]]
        try JSONSerialization.data(withJSONObject: old).write(to: folder.appendingPathComponent(school + ".json"))
        let found = try XCTUnwrap(mine().first)
        XCTAssertEqual(found.firstLine, "Vieja")
        XCTAssertEqual(found.savedAt.timeIntervalSince1970, 1_700_000_000)
        XCTAssertNotEqual(found.key.id, school)
        XCTAssertNotNil(StoneDraftStore.load(found.key)?.faces.first?.photo)
        XCTAssertFalse(FileManager.default.fileExists(atPath: folder.appendingPathComponent(school + ".json").path))
        XCTAssertEqual(mine().count, 1, "no se vuelve a pasar")
    }
}

/// Volver a una piedra publicada con cambios a medias.
@MainActor
final class StoneUnsentTests: XCTestCase {
    private let stone: Block = {
        let line = BlockLine(id: "l1", name: "Vieja", grade: "6a", startType: nil, linePath: nil, sortOrder: 0, photoPath: nil, faceOrder: 0, avgStars: nil,
                             myStars: nil, lineDescription: nil, variant: nil)
        return Block(id: "prueba-a-medias", schoolId: "s", type: "BLOCK", name: "1", lat: 0, lon: 0, photoPath: nil, description: nil, createdByUid: "u", createdAt: "",
                     lines: [line], sectorBlockId: nil, discipline: "BOULDER", geometry: "POINT", path: nil, direction: "LTR", faces: [], sectorDisciplines: nil)
    }()
    private let shot = StoneShot(image: photo())

    override func tearDown() async throws { StoneDraftStore.clear(.edit(blockId: stone.id)) }

    /// Entrar con fotos nuevas avisaba de cambios sin enviar que eran los de ahora mismo.
    func testWhatWasJustSavedIsNotAsked() {
        let e = StoneEditor(editing: stone, line: nil, photos: [shot])
        XCTAssertNil(e.unsent)
        e.autosave()
        XCTAssertNil(e.unsent)
    }

    func testNothingIsSavedOverItUntilAnswered() {
        let before = StoneEditor(editing: stone, line: nil)
        before.faces[0].blocks[0].name = "Cambiada"
        XCTAssertTrue(before.keep())
        let e = StoneEditor(editing: stone, line: nil, photos: [shot])
        XCTAssertNotNil(e.unsent)
        e.autosave()
        XCTAssertEqual(StoneDraftStore.load(e.draftKey)?.faces.count, before.faces.count, "lo de otro día sigue como estaba")
        e.answer(keepUnsent: true)
        XCTAssertNil(e.unsent)
        XCTAssertEqual(e.faces.filter { $0.photo != nil }.count, 1, "la foto nueva entra una sola vez")
        XCTAssertTrue(e.faces.contains { $0.blocks.contains { $0.name == "Cambiada" } })
    }

    /// Dejar un cambio a medias y seguirlo después no puede llevarse la línea que otra persona añadió mientras.
    func testALineAddedByAnotherPersonIsStillThereWhenGoingOn() {
        let before = StoneEditor(editing: stone, line: nil)
        before.faces[0].blocks[0].grade = "7a"
        before.keep()
        let theirs = BlockLine(id: "l2", name: "De otro", grade: "6b", startType: nil, linePath: nil, sortOrder: 1, photoPath: nil, faceOrder: 0, avgStars: nil,
                               myStars: nil, lineDescription: nil, variant: nil)
        let now = Block(id: stone.id, schoolId: "s", type: "BLOCK", name: "1", lat: 0, lon: 0, photoPath: nil, description: nil, createdByUid: "u", createdAt: "",
                        lines: stone.lines + [theirs], sectorBlockId: nil, discipline: "BOULDER", geometry: "POINT", path: nil, direction: "LTR", faces: [],
                        sectorDisciplines: nil)
        let e = StoneEditor(editing: now, line: nil, resuming: true)
        XCTAssertEqual(e.faces.flatMap(\.blocks).map(\.name), ["Vieja", "De otro"])
        XCTAssertEqual(e.faces[0].blocks[0].grade, "7a")
        XCTAssertEqual(e.baseLines.compactMap(\.existingLineId), ["l1", "l2"])
        XCTAssertEqual(e.draftId, before.draftId, "retomarlo es la misma propuesta")
    }

    /// Lo que ya va de camino no sigue a medias; otro cambio empezado después, sí.
    func testSendingClearsOnlyItsOwnDraft() {
        let e = StoneEditor(editing: stone, line: nil)
        e.faces[0].blocks[0].grade = "7a"
        e.keep()
        PhoneDrafts().clear(clientKey: "otra")
        XCTAssertNotNil(StoneDraftStore.load(e.draftKey))
        PhoneDrafts().clear(clientKey: e.draftId)
        XCTAssertNil(StoneDraftStore.load(e.draftKey))
    }

    /// Al aprobar con cambios, vaciar un texto lo borra; el que la propuesta no traía sigue sin tocarse.
    func testApprovingWithAnEmptiedTextErasesIt() throws {
        let sent = #"[{"name":"A","targetLineId":"l1","description":"beta","variant":null}]"#
        var forms = AdminEditApprove.parseForms(sent)
        forms[0].descriptionText = ""
        let out = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(buildBloquesJson(forms, sent: sent).utf8)) as? [[String: Any]])
        XCTAssertEqual(out[0]["description"] as? String, "")
        XCTAssertTrue(out[0]["variant"] is NSNull)
    }

    func testComingFromMyProposalsDoesNotAsk() {
        let before = StoneEditor(editing: stone, line: nil)
        before.faces[0].blocks[0].name = "Cambiada"
        before.keep()
        let e = StoneEditor(editing: stone, line: nil, resuming: true)
        XCTAssertNil(e.unsent)
        XCTAssertEqual(e.faces[0].blocks[0].name, "Cambiada")
    }
}

final class OutboxPhotosTests: XCTestCase {
    /// iOS cambia la carpeta de la app en cada actualización.
    func testAPathFromBeforeAnUpdateStillFindsItsPhoto() throws {
        let kept = try XCTUnwrap(OutboxPhotos.keep(photo()))
        let name = (kept as NSString).lastPathComponent
        let old = "/var/mobile/Containers/Data/Application/OTRA/Documents/outbox-photos/" + name
        XCTAssertTrue(OutboxPhotos.isLocal(kept))
        XCTAssertTrue(OutboxPhotos.isLocal(old))
        XCTAssertNotNil(OutboxPhotos().read(path: old))
        OutboxPhotos().delete(path: old)
        XCTAssertNil(OutboxPhotos().read(path: kept))
    }
}
