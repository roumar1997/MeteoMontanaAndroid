import CoreLocation
import Foundation
import Shared

/// Una piedra nueva, por orden: la foto, dónde está (lo dice la foto o se señala en el mapa), si no será una de las que ya hay y, por
/// último, rellenarla. No abre nada: dice qué toca. Gemelo de la parte de piedras de `ProposalState.kt`.
@MainActor
final class StoneProposal: ObservableObject {
    enum Next {
        case photo, photos, form
        /// Señalar el sitio en el mapa; `at` = por dónde empezar.
        case placeByHand(at: CLLocationCoordinate2D?)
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
    private var placedByPhoto = false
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
    func start(blocks: [Block]) -> Next {
        let chosen = kept
        restart()
        shots = chosen
        return chosen.isEmpty ? .photo : placeThenPhotos(blocks)
    }

    /// Se llega con la foto ya hecha.
    func start(with shot: StoneShot, blocks: [Block]) -> Next {
        restart()
        return add(shot, blocks: blocks)
    }

    /// «Otra piedra aquí al lado».
    func another() -> Next {
        let at = lastStone
        restart()
        lastStone = at
        return .photo
    }

    /// Una foto más. Con el sitio ya sabido, se pregunta si empezar con las líneas o añadir otra.
    func add(_ shot: StoneShot, blocks: [Block]) -> Next {
        shots.append(shot)
        return placeThenPhotos(blocks)
    }

    func remove(_ index: Int) {
        guard shots.indices.contains(index) else { return }
        shots.remove(at: index)
        // El sitio lo había dicho una foto que ya no está.
        if shots.isEmpty, placedByPhoto { place = nil; placedByPhoto = false; asked = false }
    }

    func withoutPhoto(blocks: [Block]) -> Next { place == nil ? byHand : fill() }

    /// El sitio, señalado en el mapa. Con la piedra a medio escribir ya se ha contestado que es otra: solo se mueve.
    func placed(_ at: CLLocationCoordinate2D, blocks: [Block]) -> Next {
        placedByPhoto = false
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
        place = nil; placedByPhoto = false; asked = false; sectorId = nil
    }

    func drop(_ gone: StoneEditor?) { if editor === gone { editor = nil } }

    private func restart() {
        close()
        kept = []; editor = nil; lastStone = nil
    }

    private var byHand: Next { .placeByHand(at: lastStone) }

    private func placeThenPhotos(_ blocks: [Block]) -> Next {
        if place != nil { return .photos }
        guard let taken = shots.lazy.compactMap(\.at).first else { return byHand }
        placedByPhoto = true
        return settle(taken, blocks)
    }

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
        let stone = StoneEditor(schoolId: schoolId, schoolName: schoolName, at: place, photos: shots)
        stone.guess(sector: sectorId)
        editor = stone
        return .form
    }
}
