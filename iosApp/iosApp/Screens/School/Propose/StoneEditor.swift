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
    let schoolName: String?
    /// El borrador de una piedra nueva, que también la identifica al enviarla: dos envíos de lo mismo son una sola propuesta.
    let draftId: String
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
    /// Por dónde se va: qué foto, y si se rellena, se dibuja o se repasa. Lo decide `StoneTour`, común con Android.
    @Published private(set) var tour = StoneTour.companion.start(photos: 0, from: 0)
    /// La línea desplegada en la lista de la foto; nil = todas plegadas.
    @Published private(set) var openLine: UUID?
    /// La que se dibuja; nil = la primera sin dibujar.
    @Published private(set) var target: UUID?
    /// Recién añadida: si se deja sin poner nada, no se queda.
    private var fresh: UUID?
    /// Venía con estas fotos para una piedra que ya existe.
    private var extraPhotos: [StoneShot] = []
    /// El sector lo ha puesto la app por lo que hay cerca.
    @Published private(set) var sectorGuessed = false
    private var original: [BoulderFaceForm] = []
    /// Cambios de esta piedra que se dejaron a medias otro día. Se miran una vez, al abrirla: mirarlo más tarde encontraría lo que se
    /// acaba de guardar ahora. Mientras no se conteste no se guarda nada encima.
    @Published private(set) var unsent: StoneDraftStore.Draft?

    init(schoolId: String, schoolName: String? = nil, at place: CLLocationCoordinate2D, photos: [StoneShot] = [], draftId: String = UUID().uuidString.lowercased()) {
        self.schoolId = schoolId
        self.schoolName = schoolName
        self.draftId = draftId
        self.place = place
        block = nil
        faces = photos.isEmpty ? [BoulderFaceForm()] : photos.map { BoulderFaceForm(photo: $0.image, orientation: $0.aspect) }
        orientation = photos.lazy.compactMap(\.aspect).first
        tour = StoneTour.companion.start(photos: Int32(photos.count), from: 0)
        askFirst()
    }

    /// Se entra por el repaso, con la foto de `line` elegida; con fotos nuevas, por la primera de ellas.
    /// `resuming` = se ha pedido seguir con lo que quedó a medias: no hace falta preguntarlo.
    init(editing block: Block, schoolName: String? = nil, line: String?, photos: [StoneShot] = [], resuming: Bool = false) {
        self.block = block
        self.schoolName = schoolName
        schoolId = block.schoolId
        draftId = ""
        place = block.coordinate
        faces = Self.faces(of: block)
        original = faces
        geometry = block.shape
        direction = block.side
        discipline = block.discipline.isEmpty ? "BOULDER" : block.discipline
        if let id = block.lineId(matching: line) { open(face: faces.firstIndex { $0.blocks.contains { $0.existingLineId == id } } ?? 0) }
        extraPhotos = photos
        addExtraPhotos()
        let kept = StoneDraftStore.load(draftKey)
        if resuming, let kept { resume(kept) } else { unsent = kept }
    }

    /// Qué hacer con lo que quedó a medias otro día.
    func answer(keepUnsent: Bool) {
        guard let kept = unsent else { return }
        if keepUnsent { resume(kept) } else { StoneDraftStore.clear(draftKey) }
        unsent = nil
    }

    /// Deja lo escrito guardado en el móvil. false = no ha quedado entero.
    @discardableResult
    func keep() -> Bool { StoneDraftStore.save(draft, draftKey) }

    /// Lo mismo sin que nadie lo pida: al ir a segundo plano o salir sin pasar por la flecha.
    func autosave() { if unsent == nil, worthKeeping { keep() } }

    /// Las fotos que se perderían si el móvil no tuviera sitio.
    var hasNewPhotos: Bool { faces.contains { $0.photo != nil } }

    private func addExtraPhotos() {
        let added = extraPhotos.map { put($0.image, aspect: $0.aspect) }
        guard let first = added.first else { return }
        tour = StoneTour.companion.start(photos: Int32(faces.count), from: Int32(first))
        askFirst()
    }

    // MARK: - Por dónde se va

    var face: Int { Int(tour.photo) }
    var stage: StoneStage { tour.stage }

    /// Elegir una foto en el repaso.
    func open(face index: Int) {
        target = nil
        tour = tour.select(photo: Int32(min(max(index, 0), max(faces.count - 1, 0))))
    }

    /// Pasar a otra foto sin salir de las líneas.
    func visit(face index: Int) {
        guard index != face else { return }
        tidy()
        open(face: index)
        askFirst()
    }

    /// A las líneas de la foto elegida, con esta desplegada.
    func show(_ line: UUID) { openLine = line; tour = tour.lines() }
    func toggle(_ line: UUID) { openLine = openLine == line ? nil : line }
    func draw(_ line: UUID?) { target = line; tour = tour.draw() }

    /// A las líneas de la foto elegida.
    func showFirst() { tour = tour.lines(); askFirst() }

    /// Con una sola línea en blanco, se despliega ella sola.
    private func askFirst() {
        guard stage == .photo, faces.indices.contains(face), faces[face].blocks.count == 1, faces[face].blocks[0].isBlank else { return }
        openLine = faces[face].blocks[0].id
    }

    /// Qué toca al acabar con esta foto.
    var next: TourNext { tour.next(photos: Int32(faces.count), empty: faces[face].blocks.allSatisfy(\.isBlank)) }

    func advance() { tidy(); tour = tour.advance(photos: Int32(faces.count)); askFirst() }

    /// La flecha y el gesto de volver. false = no queda nada detrás: se sale del editor.
    func back() -> Bool {
        guard let before = tour.back() else { return false }
        if stage == .photo { tidy() }
        tour = before
        return true
    }

    /// Al dejar una foto: la recién añadida que se haya quedado vacía no se guarda.
    private func tidy() {
        if faces[face].blocks.count > 1 { faces[face].blocks.removeAll { $0.id == fresh && $0.isBlank } }
        // En una piedra nueva una foto sin líneas vale («aquí hay algo»), pero sin ninguna, ni en blanco, se perdería al enviar.
        else if faces[face].blocks.isEmpty, block == nil { faces[face].blocks = [BoulderBlockForm()] }
        fresh = nil
        openLine = nil
        target = nil
    }

    /// Las fotos nuevas de la piedra, para volver a la hoja donde se eligen.
    var shots: [StoneShot] { faces.compactMap { f in f.photo.map { StoneShot(image: $0, aspect: f.orientation) } } }

    func isUsed(_ photo: UIImage) -> Bool { faces.contains { $0.photo === photo && $0.blocks.contains { !$0.isBlank } } }

    /// De las fotos a la piedra: entran las nuevas, salen las quitadas y las demás siguen como estaban.
    func take(_ chosen: [StoneShot]) {
        let added = chosen.filter { shot in !faces.contains { $0.photo === shot.image } }
        faces.removeAll { f in
            if let photo = f.photo { return !chosen.contains { $0.image === photo } }
            return !f.hasPhoto && f.blocks.allSatisfy(\.isBlank)
        }
        let first = faces.count
        faces += added.map { BoulderFaceForm(photo: $0.image, orientation: $0.aspect) }
        if faces.isEmpty { faces = [BoulderFaceForm()] }
        if orientation == nil { orientation = added.lazy.compactMap(\.aspect).first }
        guard !added.isEmpty else { return open(face: face) }
        openLine = nil
        target = nil
        tour = StoneTour.companion.start(photos: Int32(faces.count), from: Int32(first))
        askFirst()
    }

    /// Otra foto: se añade ya con ella puesta y se pasa a sus líneas.
    func addPhoto(_ photo: UIImage, aspect: String?) {
        open(face: put(photo, aspect: aspect))
        showFirst()
    }

    /// En la que estuviera sin foto o, si no hay, en una más. Devuelve cuál.
    private func put(_ photo: UIImage, aspect: String?) -> Int {
        let empty = faces.firstIndex { !$0.hasPhoto }
        if empty == nil { faces.append(BoulderFaceForm()) }
        let at = empty ?? faces.count - 1
        setPhoto(photo, aspect: aspect, on: faces[at].id)
        return at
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
        show(added.id)
    }

    /// «Otra línea» en la lista: pliega la que había. Si ya queda una sin rellenar, se abre esa en vez de amontonar vacías.
    func another() { if let blank = faces[face].blocks.first(where: \.isBlank) { show(blank.id) } else { addLine() } }

    func delete(_ line: BoulderBlockForm) {
        faces[face].blocks.removeAll { $0.id == line.id }
        if openLine == line.id { openLine = nil }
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

    /// Qué fotos quedan por dibujar; nil si no falta ninguna. Se puede enviar así, pero sabiéndolo.
    var undrawnNote: String? {
        let left = undrawnPhotos
        if left.isEmpty { return nil }
        if faces.count == 1 { return L("pr_undrawn_lines") }
        return left.count == 1 ? L("pr_undrawn_photo", left[0]) : L("pr_undrawn_photos", left.map(String.init).joined(separator: ", "))
    }

    /// Las fotos a las que les falta dibujo, contando desde 1.
    var undrawnPhotos: [Int] { faces.indices.filter { faces[$0].undrawn }.map { $0 + 1 } }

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

    var draftKey: StoneDraftStore.Key { block.map { .edit(blockId: $0.id) } ?? .new(id: draftId) }

    var draft: StoneDraftStore.Draft {
        StoneDraftStore.Draft(lat: place.latitude, lon: place.longitude, discipline: discipline, geometry: geometry, direction: direction,
                              sectorId: sectorId, orientation: orientation, path: wall.map { [$0.latitude, $0.longitude] }, faces: faces,
                              photo: tour.resumeAt?.intValue, schoolId: schoolId, schoolName: schoolName, blockName: block?.name)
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
        // Una edición se retoma en el repaso; una piedra nueva, en la foto por la que se iba.
        let at = block == nil ? d.photo.map { KotlinInt(int: Int32($0)) } : nil
        tour = StoneTour.companion.resume(at: at, photos: Int32(faces.count))
        openLine = nil
        target = nil
        askFirst()
        // Lo guardado no sabía nada de las fotos con las que se ha entrado ahora.
        addExtraPhotos()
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

extension BoulderFaceForm {
    /// Tiene foto y le falta dibujo: no tiene líneas o alguna está sin dibujar encima.
    var undrawn: Bool { hasPhoto && (blocks.isEmpty || blocks.contains { $0.line.count < 2 }) }
}

private extension Block {
    var shape: String { geometry.isEmpty ? "POINT" : geometry.uppercased() }
    var side: String { direction.isEmpty ? "LTR" : direction.uppercased() }
}
