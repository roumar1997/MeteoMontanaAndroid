import SwiftUI
import CoreLocation
import Shared

/// Señalar algo en el mapa de la escuela: dónde va una piedra, un parking o un sector nuevos, o a dónde hay que mover
/// algo que está mal colocado. Cada toque cambia el sitio; solo «Seguir» avanza. Gemelo de los pasos sobre el mapa de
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

    enum Step {
        case none
        case place(Kind)
        case pickTarget
        case move(Target)
    }

    @Published private(set) var step: Step = .none
    @Published private(set) var pin: CLLocationCoordinate2D?
    /// El sitio lo ha dicho la foto y nadie lo ha tocado todavía.
    @Published private(set) var fromPhoto = false
    /// La foto no decía dónde se hizo.
    @Published private(set) var unknownPlace = false
    @Published private(set) var photoPlace: CLLocationCoordinate2D?
    @Published var busy = false
    @Published var error: String?

    var onMap: Bool { if case .none = step { return false }; return true }

    var movingId: String? {
        if case .move(let t) = step { return t.block?.id ?? schoolId }
        return nil
    }
    private var schoolId: String?

    func start(_ kind: Kind, at: CLLocationCoordinate2D? = nil) { reset(); step = .place(kind); pin = at }

    func startFromPhoto(at: CLLocationCoordinate2D, known: Bool) {
        reset()
        step = .place(.stone)
        unknownPlace = !known
        fromPhoto = known
        if known { pin = at; photoPlace = at }
    }

    func correctPosition() { reset(); step = .pickTarget }

    func move(_ block: Block) {
        reset()
        step = .move(Target(block: block, name: block.placeName, from: block.coordinate, direct: true))
    }

    func tapMap(_ at: CLLocationCoordinate2D) {
        guard !busy else { return }
        switch step {
        case .place, .move: pin = at; fromPhoto = false; unknownPlace = false; error = nil
        case .pickTarget, .none: break
        }
    }

    func tapMarker(_ block: Block?, school: School?) {
        guard case .pickTarget = step else {
            if let at = block?.coordinate ?? school?.coordinate { tapMap(at) }
            return
        }
        if let block { step = .move(Target(block: block, name: block.placeName, from: block.coordinate)) }
        else if let school {
            schoolId = school.id
            step = .move(Target(block: nil, name: L("pr_the_school"), from: school.coordinate))
        }
    }

    func close() { reset() }

    private func reset() {
        step = .none; pin = nil; fromPhoto = false; unknownPlace = false; photoPlace = nil; busy = false; error = nil; schoolId = nil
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
    let onCancel: () -> Void
    let onNext: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
            Text(placing.error ?? note).font(.system(size: 13.5)).foregroundStyle(placing.error == nil ? Cumbre.ink2 : Cumbre.bad)
                .fixedSize(horizontal: false, vertical: true)
            WeightedRow(spacing: 8) {
                WideButton(L("common_cancel"), look: .soft, enabled: !placing.busy, action: onCancel).rowWeight(1)
                if let next {
                    WideButton(placing.busy ? L("pr_sending") : next, enabled: placing.pin != nil && !placing.busy, action: onNext).rowWeight(1.4)
                }
            }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }

    private var title: String {
        switch placing.step {
        case .none: return ""
        case .place(let kind):
            if placing.fromPhoto { return L("pr_place_photo") }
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
            if placing.unknownPlace { return L("pr_place_photo_unknown") }
            if placing.fromPhoto { return L("pr_place_photo_note") }
            return L(placing.pin == nil ? "pr_place_note" : "pr_place_adjust")
        case .pickTarget: return L("pr_pick_note")
        case .move(let t):
            guard let to = placing.pin else { return L("pr_move_note") }
            let km = Geo.shared.haversineKm(lat1: t.from.latitude, lon1: t.from.longitude, lat2: to.latitude, lon2: to.longitude)
            return L("pr_moved", Int(km * 1000))
        }
    }

    private var next: String? {
        switch placing.step {
        case .none, .pickTarget: return nil
        case .place: return L("pr_go_on")
        case .move: return L("pr_send")
        }
    }
}
