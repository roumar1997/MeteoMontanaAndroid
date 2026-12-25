import SwiftUI
import Shared

// Pestaña «Vías y bloques»: cuántas líneas hay en cada escuela y, dentro, sector a sector. Gemelo de `LinesTab.kt` y `LineCards.kt`.

/// Qué escuelas y sectores están desplegados. Empiezan plegados: se ven todas de un vistazo.
struct LinesOpen: Equatable {
    var schools: Set<String> = []
    var sectors: Set<String> = []
}

struct LinesRows: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    @ObservedObject var tray: MapTrayState
    let catalog: [String: School]
    @Binding var open: LinesOpen
    let actions: SchoolsActions
    let onFilter: (FilterFocus) -> Void

    var body: some View {
        LineFilterChips(vm: vm, explore: explore, onFilter: onFilter)
        if vm.needsLocationPermission { LocationCard { vm.requestLocation() } }
        if !explore.hits.isEmpty { countBar }
        if explore.loading && explore.hits.isEmpty {
            TraySkeletonCards()
        } else if explore.hits.isEmpty {
            message.trayCard()
        } else {
            ForEach(rows.prefix(tray.visibleRows), id: \.key) { row in rowView(row).padding(.horizontal, Floating.side) }
        }
    }

    private var rows: [LineRow] {
        explore.grouped
            ? LineRows.shared.grouped(groups: explore.groups, openSchools: open.schools, openSectors: open.sectors,
                                      searching: !explore.query.trimmingCharacters(in: .whitespaces).isEmpty)
            : LineRows.shared.flat(hits: explore.sortedHits)
    }

    private var message: MessageCard {
        if explore.failed { return MessageCard(title: L("fl_lines_failed"), action: L("common_retry"), onAction: explore.retry) }
        let query = explore.query.trimmingCharacters(in: .whitespaces)
        return MessageCard(title: query.isEmpty ? L("fl_lines_none") : L("fl_lines_none_query", query), action: L("fl_filters_clear")) {
            explore.query = ""
            vm.clearFilters()
            explore.clearAll()
        }
    }

    /// «523 líneas en 11 escuelas» y el cambio entre verlas por escuela o seguidas.
    private var countBar: some View {
        let count = LP("fl_lines", explore.hits.count)
        let schools = explore.groups.count
        return Button { explore.grouped.toggle(); tray.resetRows() } label: {
            HStack(spacing: 4) {
                MutedText(schools == 1 ? L("fl_in_schools_one", count) : L("fl_in_schools_other", count, schools), lines: 2)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: explore.grouped ? "list.bullet" : "rectangle.grid.1x2").font(.system(size: 14)).foregroundStyle(Cumbre.terra)
                Text(L(explore.grouped ? "fl_as_list" : "fl_by_school")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.terra).lineLimit(1)
            }
            .multilineTextAlignment(.leading).padding(.horizontal, 14).padding(.vertical, 8).contentShape(Rectangle())
        }
        .buttonStyle(.plain).floatingBar(radius: 16).trayCard()
    }

    private func kind(_ schoolId: String) -> SchoolKind { SchoolKind(style: catalog[schoolId]?.style) }

    @ViewBuilder private func rowView(_ row: LineRow) -> some View {
        switch onEnum(of: row) {
        case .school(let r):
            let id = r.group.schoolId
            LineSchoolCard(row: r, kind: kind(id), score: vm.score(id), dry: vm.scores[id]?.dryRock, range: vm.rangeMode ? vm.rangeScores[id] : nil,
                           distanceKm: catalog[id].flatMap { vm.distanceKm($0) }) { toggle(\.schools, id) }
                .trayAnchor(id)
        case .sector(let r):
            LineSectorRow(row: r, kind: kind(r.schoolId)) { toggle(\.sectors, LineRows.shared.sectorKey(schoolId: r.schoolId, sector: r.bucket.name)) }
        case .line(let r):
            LineResultRow(row: r, showSchool: !explore.grouped) { actions.openLine(r.hit) }
        }
    }

    private func toggle(_ path: WritableKeyPath<LinesOpen, Set<String>>, _ id: String) {
        if open[keyPath: path].contains(id) { open[keyPath: path].remove(id) } else { open[keyPath: path].insert(id) }
    }
}

/// Un chip por filtro, con lo elegido a la vista; cada uno abre la hoja en su sección. «Con vídeo» se pone y se quita aquí mismo.
private struct LineFilterChips: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    let onFilter: (FilterFocus) -> Void

    var body: some View {
        FlowLayoutView(spacing: 6) {
            chip(explore.grades.label ?? L("fl_grade"), explore.grades.active, .grade)
            Button { explore.withVideo.toggle() } label: { face(L("fl_video_with"), explore.withVideo, opens: false) }
                .buttonStyle(.plain).accessibilityAddTraits(explore.withVideo ? .isSelected : [])
            chip(vm.style.map { L($0 == "Bloque" ? "w_boulder" : "w_route") } ?? L("fl_both_kinds"), vm.style != nil, .what)
            chip(rock ?? L("fl_rock_short"), rock != nil, .rock)
            chip(explore.height.map { $0 == "TALL" ? "+1,70" : "−1,70" } ?? L("fl_height_short"), explore.height != nil, .height)
            chip(explore.sortBy.label, explore.sortBy != .distance, .sort)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, Floating.side).padding(.top, 2).padding(.bottom, 8)
    }

    private var rock: String? {
        guard let first = vm.rocks.first else { return nil }
        return vm.rocks.count == 1 ? rockLabel(first) : "\(rockLabel(first)) +\(vm.rocks.count - 1)"
    }

    private func chip(_ label: String, _ active: Bool, _ focus: FilterFocus) -> some View {
        Button { onFilter(focus) } label: { face(label, active, opens: true) }.buttonStyle(.plain)
    }

    private func face(_ label: String, _ active: Bool, opens: Bool) -> some View {
        HStack(spacing: 4) {
            Text(label).font(.system(size: 12.5, weight: .semibold)).lineLimit(1)
            if opens { Image(systemName: "chevron.down").font(.system(size: 10, weight: .semibold)) }
        }
        .foregroundStyle(active ? Cumbre.bg : Cumbre.ink2).padding(.leading, 13).padding(.trailing, opens ? 10 : 13).frame(minHeight: 34)
        .background(Capsule().fill(active ? Cumbre.ink : Cumbre.cardBg).shadow(color: .black.opacity(0.18), radius: 2, y: 1))
        .contentShape(Capsule())
    }
}

// MARK: - Trozos de tarjeta

private extension View {
    /// Trozo de tarjeta: redondea arriba si es el primero y abajo si es el último. Sombra solo si es una entera: en un
    /// trozo suelto se vería la junta.
    func cardSlice(first: Bool, last: Bool) -> some View {
        let top = first ? Floating.cardRadius : 0, bottom = last ? Floating.cardRadius : 0
        let shape = UnevenRoundedRectangle(topLeadingRadius: top, bottomLeadingRadius: bottom, bottomTrailingRadius: bottom, topTrailingRadius: top, style: .continuous)
        return frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(Cumbre.cardBg).shadow(color: .black.opacity(first && last ? 0.16 : 0), radius: 5, y: 2))
            .clipShape(SliceClip(shape: shape, whole: first && last))
            .padding(.bottom, last ? 10 : 0)
    }
}

/// Recorta a la forma del trozo; la tarjeta entera deja pasar su sombra.
private struct SliceClip: Shape {
    let shape: UnevenRoundedRectangle
    let whole: Bool
    func path(in rect: CGRect) -> Path { whole ? Path(rect.insetBy(dx: -12, dy: -12)) : shape.path(in: rect) }
}

/// «4 bloques», «12 vías» o, si hay de las dos, «16 líneas».
private func linesText(_ hits: [LineSearchHit], _ kind: SchoolKind) -> String {
    let style = kind.isSingle ? (kind.hasBoulders ? "BOULDER" : "ROUTE") : nil
    if ExploreSectors.shared.allBoulders(hits: hits, schoolStyle: style) { return LP("fl_boulders", hits.count) }
    if ExploreSectors.shared.allRoutes(hits: hits, schoolStyle: style) { return LP("fl_routes", hits.count) }
    return LP("fl_lines", hits.count)
}

private func gradeSpan(_ hits: [LineSearchHit]) -> (min: String, max: String)? {
    LineResults.shared.gradeSpan(hits: hits, ladder: EXPLORE_GRADE_LADDER).flatMap { p in
        guard let a = p.first as String?, let b = p.second as String? else { return nil }
        return (a, b)
    }
}

private struct LineSchoolCard: View {
    let row: LineRow.School
    let kind: SchoolKind
    let score: Int?
    let dry: Bool?
    let range: RangeScore?
    let distanceKm: Int?
    let onToggle: () -> Void
    @Environment(\.dynamicTypeSize) private var type

    var body: some View {
        // Con la letra grande, los grados bajan a su propia línea: al lado dejaban el nombre cortado.
        let big = type > .xLarge
        Button(action: onToggle) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    ScoreRing(score: score, wet: dry == false, size: 48)
                    VStack(alignment: .leading, spacing: 1) {
                        HStack(spacing: 7) {
                            Text(row.group.schoolName).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                            SchoolKindIcons(kind: kind, height: 14)
                        }
                        MutedText([distanceKm.map { "\($0) km" }, linesText(row.group.hits, kind)].compactMap { $0 }.joined(separator: " · "), lines: 2)
                        if big { grades.padding(.top, 4) }
                        if dry == false { Text(L("schools_card_wet_rock")).font(.system(size: 12, weight: .semibold)).foregroundStyle(rainBlue) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    if !big { grades }
                    OpenChevron(open: row.open)
                }
                if let range { DayRangeRow(range: range) }
            }
            .multilineTextAlignment(.leading).padding(.horizontal, 12).padding(.vertical, 10).contentShape(Rectangle())
        }
        .buttonStyle(.plain).cardSlice(first: true, last: row.last)
    }

    /// El grado más fácil y el más difícil que hay.
    @ViewBuilder private var grades: some View {
        if let span = gradeSpan(row.group.hits) {
            HStack(spacing: 4) {
                GradePill(grade: span.min)
                if span.max != span.min { GradePill(grade: span.max) }
            }
        }
    }
}

private struct OpenChevron: View {
    let open: Bool
    var body: some View {
        Image(systemName: open ? "chevron.up" : "chevron.down").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 22)
    }
}

private struct LineSectorRow: View {
    let row: LineRow.Sector
    let kind: SchoolKind
    let onToggle: () -> Void

    var body: some View {
        let hits = row.bucket.hits
        VStack(spacing: 0) {
            Divider().overlay(Cumbre.rule)
            Button(action: onToggle) {
                HStack(spacing: 10) {
                    if let c = center(hits) { MiniSatellite(lat: c.lat, lon: c.lon) }
                    VStack(alignment: .leading, spacing: 0) {
                        Text(row.bucket.name ?? L("explore_sector_none")).font(Cumbre.serif(15, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        MutedText([linesText(hits, kind), span(hits)].compactMap { $0 }.joined(separator: " · "))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    OpenChevron(open: row.open)
                }
                .multilineTextAlignment(.leading).padding(.horizontal, 12).padding(.vertical, 9).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .cardSlice(first: false, last: row.last)
    }

    private func span(_ hits: [LineSearchHit]) -> String? {
        gradeSpan(hits).map { $0.min == $0.max ? $0.min.uppercased() : L("fl_grade_range", $0.min.uppercased(), $0.max.uppercased()) }
    }

    private func center(_ hits: [LineSearchHit]) -> (lat: Double, lon: Double)? {
        let spots = hits.compactMap { h in h.lat.flatMap { la in h.lon.map { (la.doubleValue, $0.doubleValue) } } }
        guard !spots.isEmpty else { return nil }
        let n = Double(spots.count)
        return (spots.reduce(0) { $0 + $1.0 } / n, spots.reduce(0) { $0 + $1.1 } / n)
    }
}

/// Una vía o un bloque: su miniatura, dónde está, cómo se sale y su grado.
struct LineResultRow: View {
    let row: LineRow.Line
    let showSchool: Bool
    /// false cuando el sector ya se lee encima de la lista.
    var showSector = true
    /// Lo que va detrás del grado (el ✓ de la guía).
    var trailing: AnyView?
    let onTap: () -> Void

    var body: some View {
        let h = row.hit
        VStack(spacing: 0) {
            if !row.first { Divider().overlay(Cumbre.rule).padding(.leading, row.inSector ? 24 : 12) }
            HStack(spacing: 10) {
                LineThumb(photoUrl: h.photoPath, linePath: h.linePath, grade: h.grade)
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(h.lineName ?? stoneName(h.blockName)).font(Cumbre.serif(15, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        // Cierre por nidificación y similares: el detalle se lee al abrir la escuela.
                        if let k = h.restrictionKind { RestrictionMark(kind: k, size: 14) }
                    }
                    let place = h.place(school: showSchool, sector: showSector && !row.inSector, schoolFirst: true)
                    if !place.isEmpty { MutedText(place, lines: 2) }
                    let detail = [startTypeLabel(h.startType), h.orientation.flatMap { $0.isEmpty ? nil : aspectLabel($0) }].compactMap { $0 }.joined(separator: " · ")
                    if !detail.isEmpty { MutedText(detail) }
                    // Quién la ha hecho y sus vídeos: llevan su propio toque.
                    CommunityBadgesRow(hit: h).padding(.top, 2)
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                SplitGradePill(grade: h.grade, lineId: h.lineId)
                trailing
            }
            .padding(.leading, row.inSector ? 24 : 12).padding(.trailing, 12).padding(.vertical, 9).contentShape(Rectangle())
            .onTapGesture(perform: onTap).accessibilityAddTraits(.isButton)
        }
        .cardSlice(first: row.first, last: row.last)
    }
}

/// «Sentado», «De pie»… Al proponer viajan las siglas que se dibujan en la foto; el servidor guarda su nombre inglés.
func startTypeLabel(_ type: String?) -> String? {
    switch type?.uppercased() {
    case "SIT": return L("topo_editor_start_sit")
    case "SEMI": return L("topo_editor_start_semi")
    case "STAND", "PIE": return L("topo_editor_start_stand")
    case "JUMP", "LANCE": return L("topo_editor_start_jump")
    case "TRAV": return L("topo_editor_start_trav")
    default: return nil
    }
}
