import SwiftUI
import Shared

/// Lo del rocódromo en el perfil, propio o de otra persona. Espejo de `ProfileClimbViewModel` (Android): el cálculo vive
/// en shared (`GymBreakdown`, `GymOrder`); aquí solo se junta y se guarda el orden elegido.
@MainActor
final class ProfileClimbModel: ObservableObject {
    private static let empty = GymSummary(sessions: 0, gyms: 0, ascents: 0, maxGrade: nil, byGym: [], items: [], byMonth: [],
                                          homeGym: nil, ascentOrder: nil, gymOrder: nil, boardProblems: [], boardAscents: [])
    @Published var summary = ProfileClimbModel.empty
    /// `summary.byGym` ya ordenado (favoritos primero o el orden elegido).
    @Published var byGym: [GymSummaryGym] = []
    @Published var homeGym: HomeGym?
    @Published var ascentOrder: String?
    @Published var gymOrder: String?
    @Published var favorites = Set<Int64>()
    @Published var loaded = false
    /// false = aún no ha llegado, o sin red y sin copia guardada del resumen de rocódromo: la pantalla enseña «—», nunca un 0 falso.
    @Published var summaryKnown = false
    /// Uid de la persona (nil = perfil propio).
    private(set) var uid: String?

    /// De quién es lo que se ve.
    private var shown: String?
    private let c = AppDependencies.shared.container
    private var prefs: MyGymPreferences { c.gyms.myPreferences }
    private var gyms: [Int64: Gym] { Dictionary(c.gyms.getCachedGyms.invoke().map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a }) }

    var own: Bool { uid == nil }

    func load(uid: String?) async {
        self.uid = uid
        let me = AppDependencies.shared.authBridge.currentUid()
        let gymsById = gyms
        // De otra persona no vale ni lo que se veía ni que ya se supiera.
        let person = own ? me : uid
        if person != shown {
            shown = person
            summaryKnown = false
            loaded = false
            apply(Self.empty, gymsById)
        }
        if own {
            let first = me.map { c.gyms.getGymSummary.offline(uidOrUsername: $0, name: { gymsById[$0.int64Value]?.name }) }
                ?? c.gyms.getGymSummary.local(name: { gymsById[$0.int64Value]?.name })
            apply(first, gymsById)
        }
        if let ids = try? await c.gyms.getGymFavorites.execute() { favorites = Set(ids.map { $0.int64Value }) }
        if own {
            try? await c.gyms.getGymSummary.refresh()
        }
        let target = own ? me : uid
        var remote: GymSummary?
        if let target { remote = try? await c.gyms.getGymSummary.remote(uidOrUsername: target) }
        if own, let remote { try? await prefs.sync(remote: remote) }
        guard uid == self.uid else { return }
        let fallback: GymSummary
        if own {
            fallback = target.map { c.gyms.getGymSummary.offline(uidOrUsername: $0, name: { gymsById[$0.int64Value]?.name }) }
                ?? c.gyms.getGymSummary.local(name: { gymsById[$0.int64Value]?.name })
        } else {
            fallback = summary
        }
        // Perfil ajeno sin respuesta: se queda lo que ya se sabía de esa persona, si se sabía algo.
        summaryKnown = remote != nil || (!own && summaryKnown) || fallback.sessions > 0
            || (own && target.map { c.gyms.getGymSummary.hasOfflineCopy(uidOrUsername: $0) } ?? false)
        apply(remote ?? fallback, gymsById)
        loaded = true
    }

    private func apply(_ s: GymSummary, _ gyms: [Int64: Gym]) {
        summary = s
        gymOrder = own ? (prefs.gymOrder() ?? s.gymOrder) : s.gymOrder
        sortGyms()
        homeGym = s.homeGym ?? (own ? prefs.homeGymId().flatMap { gyms[$0.int64Value] }.map { HomeGym(id: $0.id, name: $0.name, city: $0.city) } : nil)
        ascentOrder = own ? (prefs.ascentOrder() ?? s.ascentOrder) : s.ascentOrder
    }

    private func sortGyms() {
        let ids = GymOrder.shared.parse(saved: gymOrder)
        byGym = GymOrder.shared.sort(gyms: summary.byGym.map { g in
            g.name != nil ? g : GymSummaryGym(gymId: g.gymId, name: gyms[g.gymId]?.name, sessions: g.sessions, ascents: g.ascents,
                                              maxGrade: g.maxGrade, items: g.items, days: g.days)
        }, saved: ids, favorites: Set(favorites.map { KotlinLong(value: $0) }))
    }

    private func colorHex(_ key: String, _ gyms: [Int64: Gym]) -> String? {
        for g in gyms.values { if let s = g.scale, s.isColors, let lv = s.levelNamed(key: key) { return lv.hex } }
        return nil
    }

    /// Color (hex) de un nivel de la escala de ESE rocódromo; si no se conoce, el de cualquiera con ese nombre.
    func colorHexFor(gymId: Int64, key: String) -> String? {
        let all = gyms
        if let s = all[gymId]?.scale, s.isColors, let lv = s.levelNamed(key: key) { return lv.hex }
        return colorHex(key, all)
    }

    func gym(_ id: Int64) -> Gym? { gyms[id] }

    func setAscentOrder(_ order: String) {
        ascentOrder = order
        Task { try? await prefs.saveAscentOrder(order: order) }
    }

    func setGymOrder(_ ids: [Int64]) {
        let order = GymOrder.shared.serialize(ids: ids.map { KotlinLong(value: $0) })
        gymOrder = order
        sortGyms()
        Task { try? await prefs.saveGymOrder(order: order) }
    }
}
