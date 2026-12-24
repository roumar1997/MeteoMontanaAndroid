import Shared
import SwiftUI

/// La guía de la escuela: buscar y filtrar arriba; debajo, las destacadas, los sectores y lo que se puede llevar.
/// Con algún filtro puesto, solo las líneas que encajan. Gemela de `GuidePage.kt`.
struct GuidePage: View {
    let school: School
    @ObservedObject var model: SchoolBlocksExplorerModel
    let hours: (GuideSector) -> SectorHours?
    let actions: GuideActions
    @State private var filtersOpen = false
    @FocusState private var searching: Bool

    var body: some View {
        VStack(spacing: 0) { content }
            .padding(.horizontal, Floating.side)
            .task { await model.loadIfNeeded(schoolId: school.id, schoolName: school.name) }
            .task(id: model.betaTaskKey) { await model.loadBetaIfNeeded(schoolId: school.id) }
            .task { await model.loadOverview(schoolId: school.id) }
            .onAppear { model.refreshJournal(schoolId: school.id) }
            .sheet(isPresented: $filtersOpen) { GuideFilterSheet(model: model) }
    }

    @ViewBuilder private var content: some View {
        if model.loading, !model.hasLines {
            SkeletonList(count: 6) { SkeletonGradeRow() }.floatingCard()
        } else if model.failed, !model.hasLines {
            GuideMessage(text: L("blocks_load_failed"), action: L("common_retry")) {
                Task { await model.loadIfNeeded(schoolId: school.id, schoolName: school.name, force: true) }
            }
        } else if !model.hasLines {
            GuideMessage(text: L("blocks_none_drawn"))
        } else {
            VStack(spacing: 10) {
                filters
                results
            }
        }
    }

    // MARK: - Buscar y filtrar

    private var filters: some View {
        VStack(alignment: .leading, spacing: 8) {
            FloatingSearchField(text: $model.query, placeholder: L("fl_guide_search"), focused: $searching).guideTarget("detail_blocks.search")
            FlowLayoutView(spacing: 6) {
                FloatingPill(gradeLabel, active: !model.grades.isEmpty || model.discipline != nil, leading: "slider.horizontal.3", minHeight: 36, action: actions.onGrade)
                FloatingPill(L("fl_with_beta"), active: model.withBeta, leading: "play.circle", minHeight: 36) { model.setWithBeta(!model.withBeta) }
                FloatingRoundButton(icon: "ellipsis", label: L("fl_more_filters"), count: model.moreFilters) { filtersOpen = true }
            }
            .guideTarget("detail_blocks.filters")
            if let g = model.guideView {
                MutedText([LP("fl_stones", Int(g.blockCount)), LP("fl_lines", Int(g.lineCount))].joined(separator: " · ")).padding(.leading, 4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var gradeLabel: String {
        let picked = model.gradeOptions.filter { model.grades.contains($0) }
        if picked.count > 2 { return L("fl_grades_n", picked.count) }
        if !picked.isEmpty { return picked.map { $0.uppercased() }.joined(separator: " · ") }
        if model.discipline == StoneFilter.companion.BOULDER { return L("fl_only_boulders") }
        if model.discipline == StoneFilter.companion.ROUTE { return L("fl_only_routes") }
        return L("fl_grade")
    }

    // MARK: - Lo que sale

    @ViewBuilder private var results: some View {
        if let g = model.guideView {
            if g.sectors.isEmpty {
                GuideMessage(text: L("blocks_none_match"), action: L("fl_filters_clear"), onAction: model.clearFilters)
            } else if model.isFiltering {
                ForEach(g.sectors, id: \.key) { SectorHits(sector: $0, model: model, actions: actions) }
            } else {
                if let top = model.highlights, !top.isEmpty {
                    GuidePodium(lines: top, rated: model.order == .rated, onToggle: { model.order = model.order == .rated ? .repeated : .rated }) {
                        actions.onOpen($0.lineId, $0.blockId)
                    }
                }
                GuideSectorsCard(sectors: g.sectors, doneIds: model.doneIds, hours: hours) { s in
                    hideKeyboard()
                    withAnimation(.easeInOut(duration: 0.2)) { model.openSector = s.key }
                }
                GuideExtras(school: school, model: model)
            }
        } else {
            // Bajando qué líneas tienen vídeo.
            SkeletonList(count: 3) { SkeletonGradeRow() }.floatingCard()
        }
    }
}

/// Las líneas de un sector que encajan con lo buscado.
private struct SectorHits: View {
    let sector: GuideSector
    @ObservedObject var model: SchoolBlocksExplorerModel
    let actions: GuideActions

    var body: some View {
        let hits = sector.blocks.flatMap(\.lines)
        VStack(alignment: .leading, spacing: 6) {
            Text(sectorTitle(sector)).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink).padding(.leading, 4).padding(.top, 4)
                .accessibilityAddTraits(.isHeader)
            LazyVStack(spacing: 0) {
                ForEach(Array(hits.enumerated()), id: \.offset) { i, h in
                    LineResultRow(row: LineRow.Line(hit: h, inSector: false, first: i == 0, last: i == hits.count - 1), showSchool: false, showSector: false,
                                  trailing: AnyView(TickButton(hit: h, model: model, actions: actions))) { actions.onOpen(h.lineId, h.blockId) }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Una frase en medio de la página y, si hace falta, qué hacer.
private struct GuideMessage: View {
    let text: String
    var action: String?
    var onAction: () -> Void = {}
    var body: some View {
        VStack(spacing: 8) {
            Text(text).font(.system(size: 14)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
            if let action { FloatingTextButton(action, action: onAction) }
        }
        .frame(maxWidth: .infinity).padding(.vertical, 40).padding(.horizontal, 16)
    }
}
