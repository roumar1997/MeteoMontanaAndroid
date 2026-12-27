import SwiftUI
import CoreLocation
import Shared

// Lo que flota sobre el mapa de una escuela: chips, sectores y parkings, controles y la piedra señalada. Gemelo de
// `SchoolMapChrome.kt`.

private let chipHeight: CGFloat = 38

/// Fila de chips del mapa y, siempre a la vista, «Proponer».
struct SchoolMapChips: View {
    let filter: StoneFilter
    let withBeta: Bool
    let grades: [String]
    let people: Int
    let wind: Current?
    @Binding var windOn: Bool
    /// nil = nadie ha dicho hacia dónde miran las piedras.
    let aspects: Bool
    let aspect: String?
    let onSheet: (SchoolSheet) -> Void
    @Environment(\.schoolRestrictions) private var restrictions

    var body: some View {
        HStack(spacing: 6) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    if let restrictions, !restrictions.restrictions.active.isEmpty { RestrictionsPill(ui: restrictions) { onSheet(.restrictions) } }
                    if people > 0 { FloatingPill(L("fl_here_now", people), leading: "person.2", minHeight: chipHeight) { onSheet(.people) } }
                    FloatingPill(gradeLabel, active: filter.isActive || withBeta, minHeight: chipHeight) { onSheet(.grade) }
                    if let wind, let from = wind.windDirection?.intValue {
                        FloatingPill(label: L("fl_kmh", Int(wind.windSpeed.rounded())), active: windOn, minHeight: chipHeight) { windOn.toggle() } badge: {
                            Image(systemName: "arrow.up").font(.system(size: 13, weight: .bold)).rotationEffect(.degrees(Double(from) + 180))
                        }
                        .accessibilityLabel(L("wind_map_toggle")).accessibilityAddTraits(windOn ? .isSelected : [])
                    }
                    if aspects {
                        FloatingPill(aspect.map { L("esc_orientation_of", aspectLabel($0)) } ?? L("fl_orientation"), active: aspect != nil, minHeight: chipHeight) { onSheet(.aspect) }
                            .guideTarget("detail_map.orientation")
                    }
                }
                .padding(.vertical, 3).padding(.leading, Floating.side)
            }
            FloatingAction(label: L("fl_propose"), icon: "plus") { onSheet(.propose) }
                .shadow(color: .black.opacity(0.22), radius: 3, y: 1.5)
                .guideTarget("detail_map.propose").padding(.trailing, Floating.side)
        }
    }

    private var gradeLabel: String {
        let picked = grades.filter { filter.grades.contains($0) }
        if picked.count > 2 { return L("fl_grades_n", picked.count) }
        if !picked.isEmpty { return picked.map { $0.uppercased() }.joined(separator: " · ") }
        if filter.discipline == StoneFilter.companion.BOULDER { return L("fl_only_boulders") }
        if filter.discipline == StoneFilter.companion.ROUTE { return L("fl_only_routes") }
        return L(withBeta ? "fl_with_beta" : "fl_grade")
    }
}

/// Parkings y sectores, cada uno en su fila para buscar el que se quiere (Álvaro, 2026-12-23): tocar uno solo lleva el mapa allí. Cerca de la escuela van por cercanía; si no, por nombre.
struct SchoolPlacesRows: View {
    let blocks: [Block]
    let user: CLLocationCoordinate2D?
    let lit: String?
    let onPlace: (Block) -> Void
    @Environment(\.schoolRestrictions) private var restrictions

    var body: some View {
        let sectors = ordered("ZONE"), parkings = ordered("PARKING")
        if !sectors.isEmpty || !parkings.isEmpty {
            VStack(spacing: 0) {
                row(sectors) { sector($0) }
                row(parkings) { p in pill(p, letter: "P", color: Color(red: 0.102, green: 0.337, blue: 0.859), radius: 5, text: p.placeName) }
            }
            .guideTarget("detail_map.places")
        }
    }

    @ViewBuilder private func row(_ places: [Block], @ViewBuilder pill: @escaping (Block) -> some View) -> some View {
        if !places.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) { ForEach(places, id: \.id) { pill($0) } }
                    .padding(.horizontal, Floating.side).padding(.vertical, 3)
            }
        }
    }

    private func ordered(_ type: String) -> [Block] {
        PlaceOrder.shared.byProximity(items: blocks.filter { $0.type.uppercased() == type },
                                      userLat: user.map { KotlinDouble(double: $0.latitude) }, userLon: user.map { KotlinDouble(double: $0.longitude) })
    }

    private func sector(_ s: Block) -> some View {
        let count = blocks.filter { $0.sectorBlockId == s.id }.count
        return HStack(spacing: 3) {
            pill(s, letter: "S", color: Color(red: 0.247, green: 0.42, blue: 0.29), radius: 10, text: s.placeName + (count > 0 ? " · \(count)" : ""))
            if let marks = restrictions?.allInSector(s.id), !marks.isEmpty { RestrictionMarkButton(items: marks) }
        }
    }

    private func pill(_ b: Block, letter: String, color: Color, radius: CGFloat, text: String) -> some View {
        FloatingPill(label: text, active: lit == b.id, minHeight: 34) { onPlace(b) } badge: {
            Text(letter).font(.system(size: 11, weight: .bold)).foregroundStyle(.white)
                .frame(width: 20, height: 20).background(color, in: RoundedRectangle(cornerRadius: radius))
        }
    }
}

/// Capas, la escuela entera y dónde estoy.
struct SchoolMapControls: View {
    @ObservedObject var state: SchoolMapState
    let school: School
    let blocks: [Block]
    let user: CLLocationCoordinate2D?
    let onLayers: () -> Void
    var body: some View {
        HStack(alignment: .top, spacing: 6) {
            // Con el mapa acercado o movido, cómo volver a verlo entero. A la izquierda queda sitio para la brújula.
            Group {
                if state.away { FloatingPill(L("fl_whole_school"), leading: "viewfinder", minHeight: chipHeight, action: wholeSchool) }
            }
            .padding(.leading, 58).frame(maxWidth: .infinity)
            FloatingMapControls(controls: [
                MapControl(icon: "square.3.layers.3d", label: L("fl_layers_title"), action: onLayers),
                MapControl(icon: "viewfinder", label: L("fl_whole_school"), action: wholeSchool),
            ] + (user.map { at in [MapControl(icon: "location", label: L("fl_my_location")) { state.flyTo(at, zoom: 16) }] } ?? []))
        }
    }

    private func wholeSchool() { state.frameSchool(blocks, school: school.coordinate) }
}

/// La piedra que se ha venido a ver desde la guía: nombrarla, sin abrir nada.
struct PointedStoneCard: View {
    let stone: Block
    let onOpen: () -> Void
    let onClose: () -> Void
    var body: some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 1) {
                Text(stoneName(stone.name)).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                Text(lineCount(stone.lines.count, stone.discipline)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            FloatingPill(L("map_card_open_stone"), active: true, action: onOpen)
            Button(action: onClose) {
                Image(systemName: "xmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                    .frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L("common_close"))
        }
        .padding(.leading, 14).padding(.trailing, 4).padding(.vertical, 6).floatingCard()
    }
}
