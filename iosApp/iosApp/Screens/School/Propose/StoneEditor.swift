import CoreLocation
import Shared
import SwiftUI

/// Por qué no se puede enviar todavía.
enum StoneProblem { case noLines, photoWithoutLines, wallNotTraced }

/// Lo siguiente que falta en la foto que se está rellenando.
enum StoneGuideStep: Int, CaseIterable { case photo, data, draw, send }

/// Una piedra que se propone o que se edita: el mismo formulario para las dos. Vive fuera de la página, para no perder nada
/// mientras se cambia el sitio en el mapa. Gemelo de `StoneFacesEditor.kt`.
@MainActor
final class StoneEditor: ObservableObject {
    let schoolId: String
    /// La piedra que se edita; nil = una nueva.
    let block: Block?
    @Published var place: CLLocationCoordinate2D
    @Published var faces: [BoulderFaceForm]
    @Published var geometry = "POINT"
    @Published var direction = "LTR"
    @Published var discipline = "BOULDER"
    @Published var sectorId: String?
    @Published var orientation: String?
    /// El muro trazado ahora; vacío si no se ha tocado.
    @Published var wall: [CLLocationCoordinate2D] = []
    /// Qué foto y qué línea hay abiertas.
    @Published private(set) var face = 0
    /// La línea con su hoja de datos abierta.
    @Published var openLine: UUID?
    /// Se está dibujando sobre la foto; si no, se repasa todo lo demás.
    @Published private(set) var drawing = false
    /// La que se dibuja; nil = la primera sin dibujar.
    @Published private(set) var target: UUID?
    /// Recién añadida: si se cierra sin poner nada, no se queda.
    private var fresh: UUID?
    /// Venía con esta foto para una piedra que ya existe.
    private var extraPhoto: (image: UIImage, aspect: String?)?
    /// El sector lo ha puesto la app por lo que hay cerca.
    @Published private(set) var sectorGuessed = false
    private var original: [BoulderFaceForm] = []

    init(schoolId: String, at place: CLLocationCoordinate2D, photo: UIImage? = nil, aspect: String? = nil) {
        self.schoolId = schoolId
        self.place = place
        block = nil
        faces = [BoulderFaceForm(photo: photo, orientation: aspect)]
        orientation = aspect
        open(face: 0)
        if photo != nil { draw(nil); askFirst() }
    }

    init(editing block: Block, line: String?, photo: UIImage? = nil, aspect: String? = nil) {
        self.block = block
        schoolId = block.schoolId
        place = block.coordinate
        faces = Self.faces(of: block)
        original = faces
        geometry = block.shape
        direction = block.side
        discipline = block.discipline.isEmpty ? "BOULDER" : block.discipline
        let id = block.lineId(matching: line)
        open(face: faces.firstIndex { $0.blocks.contains { $0.existingLineId == id && id != nil } } ?? 0)
        if let id, let mine = faces[face].blocks.first(where: { $0.existingLineId == id }) { target = mine.id }
        if let photo { extraPhoto = (photo, aspect); addPhoto(photo, aspect: aspect) } else { drawing = faces[face].hasPhoto; askFirst() }
    }

    func open(face index: Int) {
        face = min(max(index, 0), max(faces.count - 1, 0))
        openLine = nil
        target = nil
    }

    // MARK: - Dibujar y repasar

    func draw(_ line: UUID?) { openLine = nil; fresh = nil; target = line; drawing = true }
    func review() { openLine = nil; drawing = false }

    /// Con una sola línea en blanco, se abre ella sola: primero los datos y luego el dibujo.
    func askFirst() {
        guard drawing, faces.indices.contains(face), faces[face].blocks.count == 1, faces[face].blocks[0].isBlank else { return }
        openLine = faces[face].blocks[0].id
    }

    /// Otra foto: se añade ya con ella puesta y se pasa a sus líneas, empezando por los datos de la primera.
    func addPhoto(_ photo: UIImage, aspect: String?) {
        if let empty = faces.firstIndex(where: { !$0.hasPhoto }) { open(face: empty) } else { faces.append(BoulderFaceForm()); open(face: faces.count - 1) }
        setPhoto(photo, aspect: aspect, on: faces[face].id)
        drawing = true
        askFirst()
    }

    func closeLine() {
        let id = openLine
        openLine = nil
        // «Listo» en la única línea sin rellenar vale: es «aquí hay algo».
        if let id, id == fresh, faces[face].blocks.count > 1 { faces[face].blocks.removeAll { $0.id == id && $0.isBlank } }
        fresh = nil
    }

    // MARK: - Sector

    func pick(sector: String?) { sectorId = sector; sectorGuessed = false }

    /// Lo pone por lo que hay cerca, salvo que ya se haya elegido a mano.
    func guess(sector: String?) {
        guard sectorId == nil || sectorGuessed else { return }
        sectorId = sector
        sectorGuessed = sector != nil
    }

    // MARK: - Fotos y líneas

    /// `aspect` = hacia dónde mira la pared, si la cámara lo apuntó en la foto.
    func setPhoto(_ photo: UIImage, aspect: String?, on id: UUID) {
        guard let i = faces.firstIndex(where: { $0.id == id }) else { return }
        faces[i].photo = photo
        if faces[i].orientation == nil { faces[i].orientation = aspect }
        if orientation == nil { orientation = aspect }
    }

    /// Cómo estaba una línea ya publicada, para enseñar qué ha cambiado.
    func before(_ line: BoulderBlockForm) -> BoulderBlockForm? {
        guard let id = line.existingLineId else { return nil }
        return original.lazy.flatMap(\.blocks).first { $0.existingLineId == id }
    }

    func removeFace() {
        guard faces.count > 1 else { return }
        faces.remove(at: face)
        open(face: face - 1)
    }

    func moveFace(by step: Int) {
        guard faces.indices.contains(face + step) else { return }
        faces.swapAt(face, face + step)
        open(face: face + step)
    }

    func addLine() {
        let added = BoulderBlockForm()
        faces[face].blocks.append(added)
        fresh = added.id
        openLine = added.id
    }

    func delete(_ line: BoulderBlockForm) {
        faces[face].blocks.removeAll { $0.id == line.id }
        openLine = nil
    }

    // MARK: - Números y muro

    var isWall: Bool { geometry == "LINE" }
    var descending: Bool { LineNumbering.shared.descends(geometry: geometry, direction: direction) }

    /// El número de una línea, el mismo que tendrá en la ficha de la piedra.
    func number(_ index: Int) -> Int {
        let counts = faces.map { KotlinInt(int: Int32($0.blocks.count)) }
        return Int(LineNumbering.shared.number(counts: counts, face: Int32(face), index: Int32(index), descending: descending))
    }

    var wallPoints: Int { wall.isEmpty ? parseWallPath(block?.path).count : wall.count }
    /// El trazado que se manda; nil si no es un muro.
    var wallJson: String? { isWall ? (wall.isEmpty ? block?.path : buildPathJson(wall)) : nil }

    // MARK: - ¿Se puede enviar?

    /// Una foto solo se guarda con sus líneas: sin ninguna se perdería al enviar, y hay que decirlo antes.
    var problem: StoneProblem? {
        // Al crear, una línea en blanco vale («aquí hay algo»); al editar, las que se dejan en blanco no se añaden.
        func empty(_ f: BoulderFaceForm) -> Bool { block == nil ? f.blocks.isEmpty : f.blocks.allSatisfy(\.isBlank) }
        if isWall, wallPoints < 2 { return .wallNotTraced }
        if faces.allSatisfy(empty) { return .noLines }
        return faces.contains { $0.hasPhoto && empty($0) } ? .photoWithoutLines : nil
    }

    /// Hay algo distinto de lo que tiene la piedra. Las líneas en blanco no cuentan.
    var changed: Bool {
        guard let block else { return true }
        return Self.withoutBlanks(faces) != Self.withoutBlanks(original) || geometry != block.shape || direction != block.side
            || discipline != (block.discipline.isEmpty ? "BOULDER" : block.discipline) || !wall.isEmpty
    }

    /// Hay algo que daría pena perder al salir.
    var worthKeeping: Bool {
        block != nil ? changed : faces.contains { f in f.photo != nil || f.blocks.contains { !$0.isBlank } } || !wall.isEmpty
    }

    var guideStep: StoneGuideStep {
        guard faces.indices.contains(face), faces[face].hasPhoto else { return .photo }
        let lines = faces[face].blocks
        if lines.isEmpty || lines.contains(where: { $0.name.trimmingCharacters(in: .whitespaces).isEmpty && $0.grade == nil }) { return .data }
        return lines.contains { $0.line.count < 2 } ? .draw : .send
    }

    /// Las líneas que se dejaron en blanco no van, salvo que sea la única de su foto en una piedra nueva: sin ella se perdería la foto.
    var facesToSend: [BoulderFaceForm] {
        faces.map { f in
            var f = f
            let filled = f.blocks.filter { !$0.isBlank }
            f.blocks = filled.isEmpty && block == nil ? Array(f.blocks.prefix(1)) : filled
            return f
        }
    }

    /// Hacia dónde mira la piedra y, solo si tiene varias, cada foto: con una, la suya no se ve y contradiría a la de la piedra.
    var orientationsJson: String? {
        var root: [String: Any] = [:]
        root["block"] = orientation
        if faces.count > 1 {
            let each = faces.enumerated().compactMap { i, f in f.orientation.map { (String(i), $0) } }
            if !each.isEmpty { root["faces"] = Dictionary(uniqueKeysWithValues: each) }
        }
        guard !root.isEmpty, let data = try? JSONSerialization.data(withJSONObject: root) else { return nil }
        return String(decoding: data, as: UTF8.self)
    }

    // MARK: - A medias

    var draftKey: StoneDraftStore.Key { block.map { .edit(blockId: $0.id) } ?? .new(schoolId: schoolId) }

    var draft: StoneDraftStore.Draft {
        StoneDraftStore.Draft(lat: place.latitude, lon: place.longitude, discipline: discipline, geometry: geometry, direction: direction,
                              sectorId: sectorId, orientation: orientation, path: wall.map { [$0.latitude, $0.longitude] }, faces: faces)
    }

    /// Recupera lo que se dejó a medias. Las fotos ya subidas se cogen de la piedra: las direcciones guardadas caducan.
    func resume(_ d: StoneDraftStore.Draft) {
        var photos: [String: String] = [:]
        for f in original { for l in f.blocks { if let id = l.existingLineId, let photo = f.existingPhoto { photos[id] = photo } } }
        faces = d.faces.enumerated().map { i, f in
            var f = f
            guard block != nil else { return f }
            // Las fotos pueden estar en otro orden que en la piedra: manda la de sus líneas.
            f.existingPhoto = f.blocks.compactMap { $0.existingLineId.flatMap { photos[$0] } }.first
                ?? (f.existingPhoto != nil && original.indices.contains(i) ? original[i].existingPhoto : nil)
            return f
        }
        if faces.isEmpty { faces = [BoulderFaceForm()] }
        if let g = d.geometry { geometry = g }
        if let s = d.direction { direction = s }
        if let k = d.discipline { discipline = k }
        sectorId = d.sectorId
        orientation = d.orientation
        wall = d.path.filter { $0.count >= 2 }.map { CLLocationCoordinate2D(latitude: $0[0], longitude: $0[1]) }
        open(face: 0)
        // Lo guardado no sabía nada de la foto con la que se ha entrado ahora.
        if let extraPhoto { addPhoto(extraPhoto.image, aspect: extraPhoto.aspect) } else { review() }
    }

    private static func withoutBlanks(_ faces: [BoulderFaceForm]) -> [BoulderFaceForm] {
        faces.map { f in var f = f; f.blocks.removeAll(where: \.isBlank); return f }
    }

    private static func faces(of block: Block) -> [BoulderFaceForm] {
        let cover = (block.photoPath ?? "").isEmpty ? nil : block.photoPath
        let faces = block.facesOrDerived().sorted { $0.sortOrder < $1.sortOrder }
        guard !faces.isEmpty else { return [BoulderFaceForm(existingPhoto: cover)] }
        return faces.map { f in
            BoulderFaceForm(existingPhoto: (f.photoPath ?? "").isEmpty ? cover : f.photoPath, blocks: f.lines.map { l in
                BoulderBlockForm(name: l.name, grade: l.grade, startType: startTypeForUi(l.startType), line: TopoParse.points(l.linePath),
                                 existingLineId: l.id, descriptionText: l.lineDescription ?? "", variant: l.variant ?? "")
            })
        }
    }
}

private extension Block {
    var shape: String { geometry.isEmpty ? "POINT" : geometry.uppercased() }
    var side: String { direction.isEmpty ? "LTR" : direction.uppercased() }
}
