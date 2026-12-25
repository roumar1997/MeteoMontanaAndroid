import SwiftUI
import CoreLocation
import Shared

/// Señalar algo en el mapa de la escuela: dónde va una piedra, un parking o un sector nuevos, o a dónde hay que mover algo que
/// está mal colocado. Se mueve el mapa bajo una punta fija; solo «Seguir» avanza. Gemelo de los pasos sobre el mapa de
/// `ProposalState.kt`.
@MainActor
final class SchoolPlacing: ObservableObject {
    enum Kind: String { case stone = "BOULDER", parking = "PARKING", sector = "SECTOR" }

    struct Target {
        /// nil = la escuela entera.
        let block: Block?
        let name: String
        let from: CLLocationCoordinate2D
        /// Lo mueve quien administra, sin pasar por revisión.
        var direct = false
    }

    /// Qué dice la foto de dónde está la piedra.
    enum PhotoPlace: Equatable { case unknown, here, far(km: Int) }

    enum Step {
        case none
        case place(Kind)
        case pickTarget
        case move(Target)
    }

    /// A dónde tiene que ir el mapa: su centro es el sitio que se está señalando. `zoom` nil = el que haya.
    struct Aim: Equatable {
        let lat: Double
        let lon: Double
        let zoom: Double?
        let turn: Int
        var at: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: lat, longitude: lon) }
    }

    @Published private(set) var step: Step = .none
    /// La propuesta sigue, aunque ahora la tape una hoja: el mapa no vuelve a donde estaba hasta que se deja o se envía.
    @Published private(set) var open = false
    /// El sitio: el centro del mapa, bajo la punta. nil = aún no se sabe o, moviendo algo, sigue donde estaba.
    @Published private(set) var pin: CLLocationCoordinate2D?
    /// Se ve lo bastante cerca como para afinar.
    @Published private(set) var close = true
    /// nil = no hay foto o solo se está cambiando el sitio.
    @Published private(set) var photo: PhotoPlace?
    @Published private(set) var aim: Aim?
    @Published var busy = false
    @Published var error: String?
    /// Tocar en el mapa lo que está mal; nil = la escuela entera.
    var onPick: ((Block?) -> Void)?
    /// El mapa va de camino: su centro todavía no es el sitio elegido.
    private var travelling = false
    /// Se ha terminado enviando: el mapa se queda en lo que se acaba de poner.
    private(set) var sent = false

    var onMap: Bool { if case .none = step { return false }; return true }
    /// El sitio es el centro del mapa.
    var pinned: Bool { switch step { case .place, .move: return true; default: return false } }

    /// Qué enseña la punta: lo que se propone o lo que se mueve.
    var pinArt: PlacePin {
        switch step {
        case .place(let kind): return PlacePins.shared.of(type: kind.rawValue)
        case .move(let t): return PlacePins.shared.of(type: t.block?.type)
        case .pickTarget, .none: return .stone
        }
    }

    /// Lo que se está moviendo: su marcador se ve apagado.
    func movingId(school: String) -> String? {
        if case .move(let t) = step { return t.block?.id ?? school }
        return nil
    }

    /// `at` = por dónde empezar a buscar. `photo` = lo que dice la foto, si la hay.
    func start(_ kind: Kind, at: CLLocationCoordinate2D? = nil, photo: PhotoPlace? = nil) {
        reset()
        open = true
        step = .place(kind)
        self.photo = photo
        if let at { pin = at; aim(at) }
    }

    func correct() { reset(); open = true; step = .pickTarget }

    /// `direct` = lo mueve quien administra, sin pasar por revisión.
    func move(_ block: Block, direct: Bool = false) { move(Target(block: block, name: block.placeName, from: block.coordinate, direct: direct)) }

    func move(_ school: School) { move(Target(block: nil, name: L("pr_the_school"), from: school.coordinate)) }

    private func move(_ target: Target) {
        reset()
        open = true
        step = .move(target)
        aim(target.from)
    }

    /// Dónde está el centro del mapa. Lo llama el mapa cada vez que se para.
    func pointAt(_ at: CLLocationCoordinate2D, zoom: Double) {
        guard !travelling, !busy else { return }
        switch step {
        case .place: pin = at; close = zoom >= StonePlace.shared.PRECISE_ZOOM
        case .move(let t):
            let m = Geo.shared.haversineKm(lat1: t.from.latitude, lon1: t.from.longitude, lat2: at.latitude, lon2: at.longitude) * 1000
            pin = m >= StonePlace.shared.MOVED_M ? at : nil
        case .pickTarget, .none: return
        }
        if error != nil { error = nil }
    }

    /// Sin foto que lo diga, se empieza por donde está la persona.
    func startAt(_ at: CLLocationCoordinate2D) { if case .place = step { aim(at) } }

    func arrived() { travelling = false }

    /// Acerca el mapa a lo que hay ahora bajo la punta.
    func comeCloser() {
        guard let at = pin else { return }
        close = true
        aim(at)
    }

    /// Lleva la punta a un sitio, de cerca.
    func goTo(_ at: CLLocationCoordinate2D) { if pinned, !busy { aim(at) } }

    /// Tocar un sitio lo lleva bajo la punta.
    func tapMap(_ at: CLLocationCoordinate2D) {
        guard pinned, !busy else { return }
        pointAt(at, zoom: StonePlace.shared.PRECISE_ZOOM)
        aim(at, zoom: nil)
    }

    func tapMarker(_ block: Block?, school: School?) {
        guard case .pickTarget = step else {
            if let at = block?.coordinate ?? school?.coordinate { tapMap(at) }
            return
        }
        if block != nil || school != nil { onPick?(block) }
    }

    /// El sitio ya está puesto y se sigue en una hoja o una página.
    func leaveMap() { reset() }

    func stop(sent: Bool = false) {
        if open { self.sent = sent }
        reset()
        open = false
    }

    private func aim(_ at: CLLocationCoordinate2D, zoom: Double? = StonePlace.shared.CLOSE_LOOK) {
        travelling = true
        aim = Aim(lat: at.latitude, lon: at.longitude, zoom: zoom, turn: (aim?.turn ?? 0) + 1)
    }

    private func reset() {
        step = .none; pin = nil; close = true; photo = nil; aim = nil; travelling = false; busy = false; error = nil
    }
}

extension Block {
    /// Su nombre, o lo que es si no tiene.
    var placeName: String {
        if !name.trimmingCharacters(in: .whitespaces).isEmpty { return isStone ? stoneName(name) : name }
        switch type.uppercased() {
        case "PARKING": return L("school_map_view_parking_fallback")
        case "ZONE": return L("school_map_view_sector_fallback")
        default: return stoneName(name)
        }
    }
}

/// Lo que ocupa el sitio de las barras mientras se señala algo: qué hay que hacer, y seguir o dejarlo.
struct PlacingBar: View {
    @ObservedObject var placing: SchoolPlacing
    let school: School
    /// Dónde está la persona, para llevar la punta ahí.
    let user: CLLocationCoordinate2D?
    let onCancel: () -> Void
    let onNext: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
                    Text(placing.error ?? note).font(.system(size: 13.5)).foregroundStyle(placing.error == nil ? Cumbre.ink2 : Cumbre.bad)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if placing.pinned, let user { FloatingHeaderIcon(icon: "location", label: L("fl_my_location")) { placing.goTo(user) }.frame(width: 44) }
            }
            if case .pickTarget = placing.step {
                WideButton(L("pr_pick_school"), look: .soft, icon: "pencil") { placing.onPick?(nil) }
            }
            WeightedRow(spacing: 8) {
                WideButton(L("common_cancel"), look: .soft, enabled: !placing.busy, action: onCancel).rowWeight(1)
                if let next {
                    WideButton(placing.busy ? L("pr_sending") : next, enabled: placing.pin != nil && !placing.busy) {
                        if placing.close { onNext() } else { placing.comeCloser() }
                    }.rowWeight(1.4)
                }
            }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }

    private var title: String {
        switch placing.step {
        case .none: return ""
        case .place(let kind):
            switch kind {
            case .stone: return L("pr_place_stone")
            case .parking: return L("pr_place_parking")
            case .sector: return L("pr_place_sector")
            }
        case .pickTarget: return L("pr_pick_title")
        case .move(let t): return L("pr_move_title", t.name)
        }
    }

    private var note: String {
        switch placing.step {
        case .none: return ""
        case .place:
            if !placing.close { return L("pr_zoom_in") }
            switch placing.photo {
            case nil: return L("pr_place_note")
            case .here: return L("pp_place_photo_here")
            case .unknown: return L("pp_place_photo_unknown")
            case .far(let km): return L("pp_place_photo_far", String(km), school.name)
            }
        case .pickTarget: return L("pr_pick_note")
        case .move(let t):
            guard let to = placing.pin else { return L("pr_move_note") }
            return L("pr_moved", Int(StonePlace.shared.meters(fromLat: t.from.latitude, fromLon: t.from.longitude, lat: to.latitude, lon: to.longitude)))
        }
    }

    private var next: String? {
        switch placing.step {
        case .none, .pickTarget: return nil
        case .place: return L(placing.close ? "pr_go_on" : "pr_closer")
        case .move: return L("pr_send")
        }
    }
}
