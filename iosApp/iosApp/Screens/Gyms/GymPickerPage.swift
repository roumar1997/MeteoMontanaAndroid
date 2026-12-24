import SwiftUI
import Shared

/// Un rocódromo del selector con lo que se enseña debajo del nombre (distancia, «tu rocódromo» o «hace 2 semanas»).
struct GymPickerEntry: Identifiable {
    let gym: Gym
    let distanceKm: Double?
    var daysAgo: Int?
    var isTop = false
    var id: Int64 { gym.id }
}

/// Selector de rocódromo para apuntar un entreno: favoritos, recientes y cercanos arriba; con texto, los que coinciden.
/// Espejo de `GymPickerViewModel` (Android); el filtro y el orden (favoritos primero) salen de shared.
@MainActor
final class GymPickerViewModel: ObservableObject {
    @Published var query = "" { didSet { recompute() } }
    @Published private(set) var results: [GymPickerEntry] = []
    @Published private(set) var favorites: [GymPickerEntry] = []
    @Published private(set) var recents: [GymPickerEntry] = []
    @Published private(set) var nearby: [GymPickerEntry] = []
    private let c = AppDependencies.shared.container.gyms
    private var all: [Gym]
    private var origin: GymOrigin?
    private var favoriteIds = Set<Int64>()

    init() {
        all = c.getCachedGyms.invoke()
        recompute()
        Task {
            if let list = try? await c.getGyms.execute() { all = list; recompute() }
            if let ids = try? await c.getGymFavorites.execute() { favoriteIds = Set(ids.map { $0.int64Value }); recompute() }
        }
    }

    func setOrigin(lat: Double, lon: Double) {
        origin = GymOrigin(lat: lat, lon: lon)
        recompute()
    }

    private func recompute() {
        let f = GymFilters(onlyFree: false, boulder: false, rope: false, openNow: false, onlyFavorites: false,
                           onlyStreet: false, showClosed: false, chain: nil, maxDistanceKm: nil, query: query, sort: .distance)
        let items = c.filterGyms.filterNow(gyms: all, filters: f, origin: origin,
                                           favoriteIds: Set(favoriteIds.map { KotlinLong(value: $0) }))
        if !query.trimmingCharacters(in: .whitespaces).isEmpty {
            results = items.prefix(20).map { entry($0) }
            return
        }
        results = []
        let byId = Dictionary(items.map { ($0.gym.id, $0) }, uniquingKeysWith: { a, _ in a })
        let today = c.gymTraining.today()
        let sessions = c.gymTraining.summary(period: .year, date: today).sessions
        var counts: [Int64: Int] = [:]
        for s in sessions { counts[s.gymId, default: 0] += 1 }
        let topId = counts.max { $0.value < $1.value }?.key
        let favs = favoriteIds.compactMap { byId[$0] }.sorted { ($0.distanceKm?.doubleValue ?? .greatestFiniteMagnitude) < ($1.distanceKm?.doubleValue ?? .greatestFiniteMagnitude) }
        var seen = Set<Int64>()
        let todayDate = GymDates.date(today)
        let recentSessions = sessions.sorted { GymDates.date($0.date) > GymDates.date($1.date) }
            .filter { seen.insert($0.gymId).inserted && !favoriteIds.contains($0.gymId) }.prefix(4)
        recents = recentSessions.compactMap { s in
            byId[s.gymId].map { item in
                let days = Calendar.current.dateComponents([.day], from: GymDates.date(s.date), to: todayDate).day ?? 0
                return GymPickerEntry(gym: item.gym, distanceKm: item.distanceKm?.doubleValue, daysAgo: days, isTop: item.gym.id == topId)
            }
        }
        favorites = favs.map { entry($0, top: $0.gym.id == topId) }
        let used = Set(favorites.map { $0.gym.id } + recents.map { $0.gym.id })
        nearby = items.filter { !used.contains($0.gym.id) }.prefix(6).map { entry($0) }
    }

    private func entry(_ i: GymListItem, top: Bool = false) -> GymPickerEntry {
        GymPickerEntry(gym: i.gym, distanceKm: i.distanceKm?.doubleValue, isTop: top)
    }
}

/// Elegir un rocódromo: los favoritos, los últimos y los de cerca a un toque, o cualquiera buscándolo. Gemela de
/// `GymPickerPage.kt`. Se abre con `fullScreenCover` y se cierra sola al elegir.
struct GymPickerPage: View {
    let onPick: (Gym) -> Void
    /// Si se pasa, arriba sale «Boards», para apuntar sin rocódromo.
    var onSoloBoard: (() -> Void)?
    @StateObject private var vm = GymPickerViewModel()
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FullPage(L("wk_pick_title"), onClose: { dismiss() }) {
            GymSearchInput(hint: L("gym_search_hint"), text: $vm.query)
            if !vm.query.trimmingCharacters(in: .whitespaces).isEmpty {
                if vm.results.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("wk_pick_none")) } else { card(nil, vm.results) }
            } else {
                if let onSoloBoard {
                    MenuCard { MenuRow(icon: "square.grid.2x2", label: L("wk_solo"), detail: L("wk_solo_detail")) { onSoloBoard(); dismiss() } }
                }
                card(L("gym_pick_favorites"), vm.favorites)
                card(L("gym_pick_recent"), vm.recents)
                card(L("gym_pick_near"), vm.nearby)
            }
        }
        .task {
            guard AppDependencies.shared.locationBridge.hasPermission(), let at = try? await AppDependencies.shared.container.locationProvider?.current() else { return }
            vm.setOrigin(lat: at.lat, lon: at.lon)
        }
    }

    @ViewBuilder private func card(_ title: String?, _ entries: [GymPickerEntry]) -> some View {
        if !entries.isEmpty {
            VStack(spacing: 6) {
                if let title { MenuTitle(title) }
                MenuCard {
                    ForEach(Array(entries.enumerated()), id: \.element.id) { i, e in
                        if i > 0 { RowRule() }
                        MenuRow(icon: "house", label: e.gym.name, detail: detail(e)) { onPick(e.gym); dismiss() }
                    }
                }
            }
        }
    }

    private func detail(_ e: GymPickerEntry) -> String? {
        var parts = [GymPresentation.distanceText(e.distanceKm), e.isTop ? L("gym_pick_yours") : nil, e.daysAgo.map { ago($0) }].compactMap { $0 }
        if e.distanceKm == nil && e.daysAgo == nil {
            let places = [e.gym.city, e.gym.province].filter { !$0.isEmpty }
            parts.append((places.first == places.last ? Array(places.prefix(1)) : places).joined(separator: ", "))
        }
        return parts.filter { !$0.isEmpty }.joined(separator: " · ").nilIfBlank
    }

    private func ago(_ days: Int) -> String {
        if days <= 0 { return L("gym_pick_today").lowercased() }
        if days < 14 { return LP("gym_pick_ago_days", days) }
        return days < 60 ? LP("gym_pick_ago_weeks", days / 7) : LP("gym_pick_ago_months", days / 30)
    }
}
