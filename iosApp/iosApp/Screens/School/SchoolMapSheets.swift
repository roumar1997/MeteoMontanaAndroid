import SwiftUI
import CoreLocation
import Shared

// Las hojas del mapa de una escuela. Gemelo de `SchoolMapSheets.kt` y `SchoolGradeSheet.kt`.

/// Qué se enseña en el mapa: capas y fondo.
struct SchoolLayersSheet: View {
    @ObservedObject var state: SchoolMapState
    var body: some View {
        FloatingSheet(title: L("fl_layers_title")) {
            layer("PARKING", "parkingsign", "fl_layer_parkings")
            layer("BLOCK", "mountain.2", "fl_layer_stones")
            layer("ZONE", "signpost.right", "fl_layer_sectors")
            SheetToggle(icon: "map", label: L("fl_layer_topo"), on: !state.satellite) { state.satellite.toggle() }
        }
    }
    private func layer(_ type: String, _ icon: String, _ key: String) -> some View {
        SheetToggle(icon: icon, label: L(key), on: !state.hiddenTypes.contains(type)) { state.toggleLayer(type) }
    }
}

/// Hacia dónde mira la roca.
struct SchoolAspectSheet: View {
    let counts: [String: Int]
    let selected: String?
    /// Piedras que se ven ahora con el filtro puesto.
    let shown: Int
    let onSelect: (String?) -> Void
    var body: some View {
        FloatingFilterSheet(title: L("fl_orientation"), resultLabel: selected == nil ? L("fl_see_all") : L("fl_see", LP("fl_stones", shown)),
                            canClear: selected != nil, onClear: { onSelect(nil) }) {
            FilterSection("aspect", L("fl_faces_to")) {
                ChoicePill(L("fl_all_f"), selected == nil) { onSelect(nil) }
                ForEach(Aspect.shared.ALL.filter { (counts[$0] ?? 0) > 0 }, id: \.self) { a in
                    ChoicePill("\(aspectLabel(a)) · \(counts[a] ?? 0)", a == selected) { onSelect(a) }
                }
            }
        }
    }
}

/// Lo que quien administra puede hacer con un sector o un parking.
struct PlaceAdmin {
    let onMove: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
}

/// Lo que hace falta saber de un sector o de un parking, y a dónde se puede ir desde él.
struct SchoolPlaceSheet: View {
    let place: Block
    let blocks: [Block]
    let user: CLLocationCoordinate2D?
    let hours: SectorHours?
    let approach: Approach?
    @ObservedObject var state: SchoolMapState
    let onFollow: (Approach) -> Void
    let admin: PlaceAdmin?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let stones = blocks.filter { $0.sectorBlockId == place.id && $0.isStone }
        FloatingSheet(title: place.placeName, subtitle: subtitle(stones.count)) {
            ForEach(stones, id: \.id) { b in
                SheetAction(icon: "mountain.2", label: stoneName(b.name), detail: lineCount(b.lines.count, b.discipline)) { state.tap(b, blocks: blocks) }
            }
            if let approach { SheetAction(icon: "figure.walk", label: L("map_card_follow_path")) { onFollow(approach) } }
            SheetAction(icon: "arrow.triangle.turn.up.right.diamond", label: L("map_card_directions")) {
                dismiss()
                openDirections(lat: place.lat, lon: place.lon)
            }
            if place.type.uppercased() == "PARKING" {
                ForEach(SectoresDesdeParking.shared.calcular(parking: place, todos: blocks), id: \.sector.id) { s in
                    SheetAction(icon: "signpost.right", label: s.sector.placeName, detail: distance(Double(s.metros) / 1000)) { state.tap(s.sector, blocks: blocks) }
                }
            }
            if !stones.isEmpty {
                let folded = state.collapsedSectors.contains(place.id)
                SheetAction(icon: folded ? "eye" : "eye.slash", label: L(folded ? "map_card_show_stones" : "map_card_hide_stones")) {
                    dismiss()
                    state.toggleSectorStones(place.id)
                }
            }
            if let admin {
                SheetAction(icon: "arrow.up.and.down.and.arrow.left.and.right", label: L("Mover")) { admin.onMove() }
                SheetAction(icon: "pencil", label: L("Editar")) { admin.onEdit() }
                SheetAction(icon: "trash", label: L("Borrar"), tint: Cumbre.bad) { admin.onDelete() }
            }
        }
    }

    private func subtitle(_ stones: Int) -> String {
        var parts: [String] = []
        if stones > 0 { parts.append(LP("fl_stones", stones)) }
        if let from = hours?.bestFrom?.intValue, let to = hours?.bestTo?.intValue { parts.append(L("fl_best_hours", from, to + 1)) }
        if let user { parts.append(distance(Geo.shared.haversineKm(lat1: user.latitude, lon1: user.longitude, lat2: place.lat, lon2: place.lon))) }
        return parts.joined(separator: " · ")
    }

    private func distance(_ km: Double) -> String { DecimalsKt.shortDistance(km: km, lang: LanguageManager.shared.effectiveCode) }
}

/// Qué piedras se ven: por grado, por bloque o vía y por si tienen vídeo.
struct SchoolGradeSheet: View {
    let blocks: [Block]
    @ObservedObject var model: SchoolBlocksExplorerModel
    let onLine: (Block, String) -> Void

    var body: some View {
        let filter = model.stoneFilter
        let active = filter.isActive || model.withBeta
        let hits = filter.hits(blocks: blocks)
        FloatingFilterSheet(title: L("fl_grade_title"),
                            resultLabel: !active ? L("fl_see_all") : hits.isEmpty ? L("fl_none_like_this") : L("fl_see", countLabel(hits)),
                            canClear: active, onClear: { model.clearStoneFilter() }) {
            if Set(blocks.filter { $0.isStone && !$0.lines.isEmpty }.map { $0.discipline.uppercased() }).count > 1 {
                FloatingSegmented(segments: [
                    FloatingSegment("", L("fl_all_m")), FloatingSegment(StoneFilter.companion.BOULDER, L("fl_only_boulders")),
                    FloatingSegment(StoneFilter.companion.ROUTE, L("fl_only_routes")),
                ], selected: filter.discipline ?? "") { model.discipline = $0.isEmpty ? nil : $0 }
                .padding(.top, 10)
            }
            gradeGrid(filter)
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(L("fl_with_beta_title")).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    Text(L("fl_with_beta_note")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                }
                Spacer(minLength: 0)
                CumbreSwitch(on: Binding(get: { model.withBeta }, set: { model.setWithBeta($0) }))
            }
            .padding(.top, 14).accessibilityElement(children: .combine)
            if active { matches(hits) }
        }
    }

    private func gradeGrid(_ filter: StoneFilter) -> some View {
        let counts = StoneFilter.companion.gradeCounts(blocks: blocks, discipline: filter.discipline)
        let rows = StoneFilter.companion.gradeRows(present: Set(counts.keys)).flatMap { $0.chunks(of: 6) }
        return VStack(spacing: 8) {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: 6) {
                    ForEach(row, id: \.self) { g in gradeCell(g, count: counts[g]?.intValue ?? 0, on: filter.grades.contains(g)) }
                    ForEach(row.count..<6, id: \.self) { _ in Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                }
            }
        }
        .padding(.top, 14)
    }

    private func gradeCell(_ grade: String, count: Int, on: Bool) -> some View {
        let color = GradeColor.color(grade)
        let enabled = count > 0 || on
        let shape = RoundedRectangle(cornerRadius: 11, style: .continuous)
        return Button { model.grades.formSymmetricDifference([grade]) } label: {
            VStack(spacing: 0) {
                Text(grade.uppercased()).font(.system(size: 14, weight: .bold))
                Text("\(count)").font(.system(size: 11)).opacity(0.75)
            }
            .foregroundStyle(on ? (GradeColor.style(grade).dark ? .black : .white) : Cumbre.ink)
            .frame(maxWidth: .infinity, minHeight: 44)
            .background(color.opacity(on ? 1 : 0.16), in: shape)
            .overlay(shape.stroke(enabled && !on ? color : .clear, lineWidth: 1))
            .opacity(enabled ? 1 : 0.38).contentShape(shape)
        }
        .buttonStyle(.plain).disabled(!enabled).accessibilityAddTraits(on ? .isSelected : [])
    }

    private func matches(_ hits: [KotlinPair<Block, BlockLine>]) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(hits.prefix(30).enumerated()), id: \.offset) { _, hit in
                if let b = hit.first, let l = hit.second {
                    Button { onLine(b, l.id) } label: {
                        VStack(spacing: 0) {
                            Rectangle().fill(Cumbre.rule).frame(height: 1)
                            HStack(spacing: 10) {
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(l.name.isEmpty ? L("fl_unnamed") : l.name).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
                                    Text(stoneName(b.name)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                                }
                                .lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
                                if let g = l.grade, !g.isEmpty { GradePill(grade: g, small: true) }
                            }
                            .padding(.vertical, 6).frame(minHeight: 48)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            if hits.count > 30 {
                Text(L("fl_more_matches", hits.count - 30)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).padding(.vertical, 10)
            }
        }
        .padding(.top, 14)
    }

    private func countLabel(_ hits: [KotlinPair<Block, BlockLine>]) -> String {
        let kinds = Set(hits.compactMap { $0.first?.discipline.uppercased() })
        return kinds.count == 1 ? lineCount(hits.count, kinds.first ?? "") : LP("fl_lines", hits.count)
    }
}

extension Array {
    func chunks(of size: Int) -> [[Element]] {
        stride(from: 0, to: count, by: size).map { Array(self[$0..<Swift.min($0 + size, count)]) }
    }
}
