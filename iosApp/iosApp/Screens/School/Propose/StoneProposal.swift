import CoreLocation
import Foundation
import Shared

/// Una piedra nueva, por orden: la foto, dónde está (se confirma siempre en el mapa, aunque lo diga la foto), si no será una de las que ya hay y, por
/// último, rellenarla. No abre nada: dice qué toca. Gemelo de la parte de piedras de `ProposalState.kt`.
@MainActor
final class StoneProposal: ObservableObject {
    enum Next {
        case photo, photos, form
        /// Señalar el sitio en el mapa; `at` = por dónde empezar.
        case placeByHand(at: CLLocationCoordinate2D?, photo: SchoolPlacing.PhotoPlace?)
        case same(CLLocationCoordinate2D, [Block])
    }

    private let schoolId: String
    private let schoolName: String
    /// Las fotos elegidas, antes de ir a sus líneas.
    @Published private(set) var shots: [StoneShot] = []
    /// La que se está rellenando: sigue viva mientras se vuelve al mapa a cambiar su sitio.
    @Published private(set) var editor: StoneEditor?
    /// Fotos elegidas en una hoja que se cerró: todavía no caben en un borrador.
    private var kept: [StoneShot] = []
    private var place: CLLocationCoordinate2D?
    /// Ya se ha mirado si hay otra piedra ahí mismo.
    private var asked = false
    private var sectorId: String?
    /// La última piedra enviada: la siguiente estará al lado.
    private var lastStone: CLLocationCoordinate2D?

    init(schoolId: String, schoolName: String) {
        self.schoolId = schoolId
        self.schoolName = schoolName
    }

    /// «Piedra»: con las fotos de una hoja que se cerró, si las hay.
    func start() -> Next {
        let chosen = kept
        restart()
        shots = chosen
        return chosen.isEmpty ? .photo : placeThenPhotos
    }

    /// Se llega con la foto ya hecha.
    func start(with shot: StoneShot) -> Next {
        restart()
        return add(shot)
    }

    /// «Otra piedra aquí al lado».
    func another() -> Next {
        let at = lastStone
        restart()
        lastStone = at
        return .photo
    }

    /// Una foto más. Con el sitio ya sabido, se pregunta si empezar con las líneas o añadir otra.
    func add(_ shot: StoneShot) -> Next {
        shots.append(shot)
        return placeThenPhotos
    }

    /// Desde las líneas, atrás: a las fotos, para añadir otra, sin perder nada de lo escrito.
    func backToPhotos() -> Next {
        guard let editor else { return .photo }
        place = editor.place; asked = true
        shots = editor.shots
        return shots.isEmpty ? .photo : .photos
    }

    /// Las que ya tienen algo puesto: quitarlas aquí lo perdería sin avisar.
    var shotsInUse: Set<Int> { Set(shots.indices.filter { editor?.isUsed(shots[$0].image) ?? false }) }

    func remove(_ index: Int) {
        if shots.indices.contains(index) { shots.remove(at: index) }
    }

    func withoutPhoto() -> Next { place == nil ? byHand : fill() }

    /// El sitio, señalado en el mapa. Con la piedra a medio escribir ya se ha contestado que es otra: solo se mueve.
    func placed(_ at: CLLocationCoordinate2D, blocks: [Block]) -> Next {
        guard let editor else { return settle(at, blocks) }
        place = at
        editor.place = at
        editor.guess(sector: StonePlace.shared.sectorAt(lat: at.latitude, lon: at.longitude, blocks: blocks)?.id)
        return .form
    }

    func itIsAnother() -> Next { shots.isEmpty ? fill() : .photos }

    /// «Empezar con las líneas».
    func withPhotos(blocks: [Block]) -> Next {
        guard let place else { return byHand }
        // Cuando se puso el sitio, la escuela aún estaba cargando.
        if !asked, !blocks.isEmpty, case .same(let at, let stones) = settle(place, blocks) { return .same(at, stones) }
        return fill()
    }

    /// Seguir con una que se dejó a medias. Las fotos sueltas de otra siguen guardadas.
    func resume(_ draft: StoneDraftStore.Draft, id: String) -> Next {
        let chosen = kept
        restart()
        kept = chosen
        let stone = StoneEditor(schoolId: schoolId, schoolName: schoolName, at: .init(latitude: draft.lat, longitude: draft.lon), draftId: id)
        stone.resume(draft)
        stone.pick(sector: draft.sectorId)
        place = stone.place
        editor = stone
        return .form
    }

    func sent() { lastStone = editor?.place }

    /// Se deja de proponer. La piedra sigue hasta `drop`: su página todavía se está yendo.
    func close(keepingPhotos: Bool = false) {
        if keepingPhotos { kept = shots }
        shots = []
        place = nil; asked = false; sectorId = nil
    }

    func drop(_ gone: StoneEditor?) { if editor === gone { editor = nil } }

    private func restart() {
        close()
        kept = []; editor = nil; lastStone = nil
    }

    private var byHand: Next {
        let taken = shots.lazy.compactMap(\.at).first
        let photo: SchoolPlacing.PhotoPlace? = shots.isEmpty ? nil : taken != nil ? .here : shots.lazy.compactMap(\.farKm).first.map { .far(km: $0) } ?? .unknown
        // Al lado de la anterior y no encima: sin mover la punta, una taparía a la otra.
        let next = lastStone.map { StonePlace.shared.beside(lat: $0.latitude, lon: $0.longitude, blocks: []) }
        return .placeByHand(at: taken ?? next.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }, photo: photo)
    }

    private var placeThenPhotos: Next { place == nil ? byHand : .photos }

    /// Ya se sabe dónde está: su sector, si es una de las que hay y, si no, a las fotos.
    private func settle(_ at: CLLocationCoordinate2D, _ blocks: [Block]) -> Next {
        place = at
        sectorId = StonePlace.shared.sectorAt(lat: at.latitude, lon: at.longitude, blocks: blocks)?.id
        // Con la escuela aún cargando no hay con qué comparar: se vuelve a mirar al empezar con las líneas.
        asked = !blocks.isEmpty
        let same = StonePlace.shared.sameHere(lat: at.latitude, lon: at.longitude, blocks: blocks)
        return same.isEmpty ? itIsAnother() : .same(at, same)
    }

    private func fill() -> Next {
        guard let place else { return byHand }
        // Se había vuelto a las fotos con la piedra a medio rellenar.
        if let editor { editor.take(shots); return .form }
        let stone = StoneEditor(schoolId: schoolId, schoolName: schoolName, at: place, photos: shots)
        stone.guess(sector: sectorId)
        editor = stone
        return .form
    }
}
