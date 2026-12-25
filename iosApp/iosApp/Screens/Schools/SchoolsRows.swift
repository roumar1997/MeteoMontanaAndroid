import SwiftUI
import Shared

// Las tarjetas de la pestaña «Escuelas». Gemelo de `SchoolsTab.kt` y `SpotlightCard.kt`.

/// Qué hace cada toque de la lista.
struct SchoolsActions {
    let openSchool: (String) -> Void
    let openLine: (LineSearchHit) -> Void
    let openGym: (Int64) -> Void
    /// Pasa a Rocódromos; nil si están apagados.
    let showGyms: (() -> Void)?
}

struct SchoolsRows: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var tray: MapTrayState
    let actions: SchoolsActions

    var body: some View {
        let schools = vm.filtered
        if vm.needsLocationPermission { LocationCard { vm.requestLocation() } }
        if vm.query.trimmingCharacters(in: .whitespaces).count >= 2 { SpotlightCard(schools: Array(schools.prefix(5)), lines: vm.lineHits, actions: actions) }
        if vm.showMode == .favorites {
            FavoritesCompareCard(favorites: vm.favoriteIds, onOpen: actions.openSchool).trayCard()
        } else if !vm.favoriteIds.isEmpty, vm.query.trimmingCharacters(in: .whitespaces).isEmpty {
            FavoritesFold(favorites: vm.favoriteIds, onOpen: actions.openSchool).trayCard()
        }
        if let showGyms = actions.showGyms, !vm.rangeMode,
           WetRockAdvisor.shared.isMostlyWet(dryFlags: schools.map { s in vm.scores[s.id].map { KotlinBoolean(bool: $0.dryRock) } }) {
            WetRockBanner(action: showGyms).trayCard()
        }
        if vm.loading && vm.schools.isEmpty {
            TraySkeletonCards()
        } else if let error = vm.errorText {
            MessageCard(title: error, action: L("common_retry")) { Task { await vm.refresh() } }.trayCard()
        } else if schools.isEmpty {
            MessageCard(title: L("schools_empty"), action: L("fl_filters_clear"), onAction: vm.clearFilters).trayCard()
        } else {
            ForEach(Array(schools.prefix(tray.visibleRows).enumerated()), id: \.element.id) { i, school in
                card(school).guideTarget("schools.score", when: i == 0).trayCard()
            }
        }
    }

    private func card(_ school: School) -> some View {
        SchoolCardView(
            school: school, score: vm.scores[school.id], range: vm.rangeMode ? vm.rangeScores[school.id] : nil,
            distanceKm: vm.distanceKm(school), isFavorite: vm.favoriteIds.contains(school.id),
            isSelected: vm.compareSelection.contains(school.id), processionaryAlertActive: vm.processionaryAlertActive(for: school),
            onToggleFavorite: { vm.toggleFavorite(school.id) }
        )
        .modifier(SchoolTapGestures(
            // Comparando, el toque también elige.
            open: { if vm.compareSelection.isEmpty { actions.openSchool(school.id) } else { vm.toggleCompare(school.id) } },
            compare: { vm.toggleCompare(school.id) }))
    }
}

/// Tus favoritas día a día sin tener que quedarse solo con ellas: se despliega aquí y se queda como lo dejes.
private struct FavoritesFold: View {
    let favorites: Set<String>
    let onOpen: (String) -> Void
    @AppStorage("favoritesCompare") private var shown = false

    var body: some View {
        VStack(spacing: 6) {
            Button { shown.toggle() } label: {
                HStack(spacing: 8) {
                    Image(systemName: "star.fill").font(.system(size: 13)).foregroundStyle(Cumbre.terra)
                    Text(L("tc_compare_favs")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: shown ? "chevron.up" : "chevron.down").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                }
                .padding(.horizontal, 14).padding(.vertical, 8).frame(minHeight: 40).contentShape(Rectangle())
            }
            .buttonStyle(.plain).floatingBar(radius: 16)
            if shown { FavoritesCompareCard(favorites: favorites, onOpen: onOpen) }
        }
    }
}

/// Aviso de que falta el permiso de ubicación, con el botón que lo arregla.
struct LocationCard: View {
    let onRequest: () -> Void
    var body: some View {
        Button(action: onRequest) {
            HStack(spacing: 10) {
                Image(systemName: "location").font(.system(size: 17)).foregroundStyle(Cumbre.terra)
                Text(L("explore_no_location")).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                Text(L("explore_activate")).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.terra)
            }
            .multilineTextAlignment(.leading).padding(.horizontal, 14).padding(.vertical, 16).contentShape(Rectangle())
        }
        .buttonStyle(.plain).floatingCard().trayCard()
    }
}

/// Lo que encuentra el buscador (a partir de dos letras): escuelas y, debajo, vías y bloques sueltos.
struct SpotlightCard: View {
    let schools: [School]
    let lines: [LineSearchHit]
    let actions: SchoolsActions

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            title(L("school_list_screen_v2_escuelas"), empty: schools.isEmpty)
            ForEach(schools, id: \.id) { s in
                row(s.name, s.region.map(regionLabel) ?? "", hit: nil) { actions.openSchool(s.id) }
            }
            Divider().overlay(Cumbre.rule).padding(.top, 4)
            title(L("school_list_screen_vias_y_bloques"), empty: lines.isEmpty)
            ForEach(lines, id: \.stableId) { h in
                row(h.lineName ?? stoneName(h.blockName), h.place(school: true, sector: true), hit: h) { actions.openLine(h) }
            }
        }
        .padding(.vertical, 6).floatingCard().trayCard()
    }

    private func title(_ text: String, empty: Bool) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(text).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            if empty { MutedText(L("school_list_screen_v2_sin_resultados")) }
        }
        .padding(.horizontal, 12).padding(.vertical, 6)
    }

    private func row(_ title: String, _ detail: String, hit: LineSearchHit?, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if let hit { LineThumb(photoUrl: hit.photoPath, linePath: hit.linePath, grade: hit.grade) }
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).font(Cumbre.serif(15, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                    if !detail.isEmpty { MutedText(detail, lines: 2) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if let hit { SplitGradePill(grade: hit.grade, lineId: hit.lineId) }
                Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            }
            .multilineTextAlignment(.leading).padding(.horizontal, 12).padding(.vertical, 8).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Texto secundario de las tarjetas.
struct MutedText: View {
    let text: String
    var lines = 1
    init(_ text: String, lines: Int = 1) { self.text = text; self.lines = lines }
    var body: some View { Text(text).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).lineLimit(lines) }
}

/// Grado de una línea; si la altura parte la opinión, los dos grados.
struct SplitGradePill: View {
    let grade: String?
    let lineId: String?
    @ObservedObject private var splits = GradeSplitsStore.shared
    var body: some View {
        GradePill(grade: grade, split: lineId.flatMap { splits.splits[$0] }).onAppear { splits.want(lineId) }
    }
}

/// «Piedra 4» si solo tiene número; si no, su nombre.
func stoneName(_ name: String) -> String {
    let clean = name.trimmingCharacters(in: .whitespaces)
    return Int(clean) != nil ? L("fl_stone_n", clean) : name
}

extension LineSearchHit {
    /// Id estable de un resultado: con el índice, las filas se rehacían en cada letra.
    var stableId: String { (lineId ?? "") + "|" + blockName + "|" + schoolId }

    /// «Piedra 4 · Sector Norte · Zarzalejo».
    func place(school: Bool, sector: Bool, schoolFirst: Bool = false) -> String {
        let stone = lineName == nil ? nil : stoneName(blockName)
        let where_ = [stone, sector ? sectorName : nil]
        let all = schoolFirst ? [school ? schoolName : nil] + where_ : where_ + [school ? schoolName : nil]
        return all.compactMap { $0 }.filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }.joined(separator: " · ")
    }
}
