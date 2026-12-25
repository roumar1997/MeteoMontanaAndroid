import SwiftUI
import Shared

/// El mapa del perfil visto desde fuera: qué se ha tocado y si se está lejos del encuadre de todas las escuelas.
@MainActor
final class ProfileMapState: ObservableObject {
    /// Acercarse menos de esto no separa nada: se enseña la lista.
    private static let usefulZoom = 0.4
    /// Más cerca que esto del encuadre general, sale el botón de volver a verlas todas.
    static let zoomedIn = 0.6

    let pins = PinMapState()
    /// Lo que queda libre entre las tarjetas.
    fileprivate var room = CGSize.zero
    @Published fileprivate(set) var homeZoom: Double?
    @Published var picked: PickedSchools?

    struct PickedSchools: Identifiable {
        let schools: [ClimbedSchool]
        var id: String { schools.map { $0.id }.joined(separator: ",") }
    }

    func showAll(_ schools: [ClimbedSchool]) {
        guard let all = ProfileMap.frame(schools, in: room) else { return }
        homeZoom = pins.zoomFor(all) ?? homeZoom
        pins.fit(all)
    }

    fileprivate func tap(_ schools: [ClimbedSchool]) {
        guard let frame = ProfileMap.frame(schools, in: room) else { return }
        let gain = (pins.zoomFor(frame) ?? pins.zoom) - pins.zoom
        if schools.count == 1 || SchoolBubbles.shared.sameSpot(schools: schools) || gain < Self.usefulZoom {
            picked = PickedSchools(schools: schools)
        } else { pins.fit(frame) }
    }
}

/// Las escuelas donde ha escalado: círculos con cuántos ascensos y el color del grado más duro. Gemelo de `ProfileMap.kt`.
struct ProfileMap: View {
    let schools: [ClimbedSchool]
    @ObservedObject var state: ProfileMapState
    @ObservedObject private var pins: PinMapState
    /// Todo lo que mide el mapa, con lo que tapan las tarjetas.
    let size: CGSize
    let top: CGFloat
    let bottom: CGFloat
    let ready: Bool

    init(schools: [ClimbedSchool], state: ProfileMapState, size: CGSize, top: CGFloat, bottom: CGFloat, ready: Bool) {
        self.schools = schools; self.state = state; self.pins = state.pins; self.size = size; self.top = top; self.bottom = bottom; self.ready = ready
    }

    var body: some View {
        let room = CGSize(width: max(0, size.width - Self.side * 2), height: max(0, size.height - top - bottom - Self.breath * 2))
        let bubbles = SchoolBubbles.shared.group(schools: schools, zoom: pins.zoom) { Self.label($0) }
        let frame = Self.frame(schools, in: room)
        let key = schools.map { $0.id }.joined(separator: ",")
        PinMap(
            pins: bubbles.map(Self.pin), paint: PinImages.paint, state: pins, frame: ready ? frame : nil, frameKey: key,
            padding: PinMapPadding(top: top, bottom: bottom, sides: Self.side, breath: Self.breath),
            onSelect: { id in if let b = bubbles.first(where: { $0.main.id == id }) { state.tap(b.schools) } }
        )
        // Otra persona u otras escuelas, o el sitio libre cambia: el encuadre general es otro.
        .task(id: "\(key)|\(ready)|\(Int(room.width))|\(Int(top))|\(Int(bottom))") {
            state.room = room
            guard ready, let frame else { return }
            try? await Task.sleep(for: .milliseconds(400))
            if !Task.isCancelled, let zoom = pins.zoomFor(frame) { state.homeZoom = zoom }
        }
    }

    /// A los lados se libran los botones del mapa; arriba y abajo, un poco de aire con las tarjetas.
    private static let side: CGFloat = 56, breath: CGFloat = 8

    fileprivate static func frame(_ schools: [ClimbedSchool], in room: CGSize) -> GeoFrame? {
        SchoolBubbles.shared.frameIn(schools: schools, width: room.width, height: room.height) { label($0) }
    }

    /// «Zarzalejo» o «Zarzalejo y 3 más».
    static func label(_ schools: [ClimbedSchool]) -> String {
        guard let first = schools.first else { return "" }
        return schools.count == 1 ? first.name : L("pf_bubble_more", first.name, schools.count - 1)
    }

    private static func pin(_ b: SchoolBubble) -> MapPin {
        MapPin(id: b.main.id, lat: b.main.lat, lon: b.main.lon,
               image: PinKey.bubble(Int(b.ascents), grade: b.maxGrade, size: b.size, side: b.side, label: label(b.schools)), order: Int(b.ascents))
    }
}

/// Ver solo el mapa, encuadrar todas y, si se ha acercado, volver a verlas todas.
struct ProfileMapButtons: View {
    let schools: [ClimbedSchool]
    @ObservedObject var state: ProfileMapState
    @ObservedObject private var pins: PinMapState
    let onlyMap: Bool
    let onExpand: () -> Void

    init(schools: [ClimbedSchool], state: ProfileMapState, onlyMap: Bool, onExpand: @escaping () -> Void) {
        self.schools = schools; self.state = state; self.pins = state.pins; self.onlyMap = onlyMap; self.onExpand = onExpand
    }

    var body: some View {
        HStack(alignment: .top) {
            if let home = state.homeZoom, pins.zoom > home + ProfileMapState.zoomedIn {
                FloatingPill(L("pf_all_schools"), leading: "chevron.left") { state.showAll(schools) }
            }
            Spacer(minLength: 8)
            FloatingMapControls(controls: [
                MapControl(icon: onlyMap ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right",
                           label: L(onlyMap ? "pf_show_cards" : "pf_only_map"), action: onExpand),
                MapControl(icon: "viewfinder", label: L("pf_fit_all")) { state.showAll(schools) }
            ])
        }
        .padding(.vertical, Floating.gap).padding(.horizontal, 10)
    }
}
