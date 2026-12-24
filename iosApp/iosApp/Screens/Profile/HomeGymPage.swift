import SwiftUI
import Shared

/// Mi rocódromo. Manda el servidor; el móvil guarda una copia para tenerlo sin conexión.
@MainActor
final class HomeGymModel: ObservableObject {
    @Published private(set) var current: Gym?
    /// El mío y donde he entrenado, para no tener que buscarlo.
    @Published private(set) var options: [Gym] = []
    /// Elegido en el móvil pero sin llegar todavía al servidor: se sube la próxima vez.
    @Published private(set) var failed = false
    private let c = AppDependencies.shared.container

    static func savedName() -> String? {
        ProfilePrefs.homeGymId.flatMap { id in AppDependencies.shared.container.gyms.getCachedGyms.invoke().first { $0.id == id }?.name }
    }

    func load() async {
        show(ProfilePrefs.homeGymId)
        do {
            if let home = try await c.gyms.homeGym.mine() {
                ProfilePrefs.homeGymId = home.id
                show(home.id)
            } else if let mine = ProfilePrefs.homeGymId {
                // Elegido aquí sin conexión: se sube ahora.
                _ = try await c.gyms.homeGym.set(gymId: KotlinLong(value: mine))
            }
        } catch { /* sin red vale la copia del móvil */ }
    }

    func set(_ g: Gym?) {
        ProfilePrefs.homeGymId = g?.id
        show(g?.id, picked: g)
        Task { failed = (try? await c.gyms.homeGym.set(gymId: g.map { KotlinLong(value: $0.id) })) == nil }
    }

    private func show(_ id: Int64?, picked: Gym? = nil) {
        let gyms = Dictionary(c.gyms.getCachedGyms.invoke().map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let been = AppDependencies.shared.authBridge.currentUid().map { uid in
            c.gyms.getGymSummary.offline(uidOrUsername: uid, name: { gyms[$0.int64Value]?.name }).byGym.compactMap { gyms[$0.gymId] }
        } ?? []
        current = picked ?? id.flatMap { gyms[$0] }
        var seen = Set<Int64>()
        options = ([current].compactMap { $0 } + been).filter { seen.insert($0.id).inserted }
    }
}

/// Tu rocódromo: donde has entrenado, a un toque, o cualquier otro buscándolo. Sale en tu perfil.
struct HomeGymPage: View {
    @StateObject private var vm = HomeGymModel()
    @State private var picking = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FullPage(L("pf_home_gym"), onClose: { dismiss() }) {
            if !vm.options.isEmpty {
                MenuCard {
                    ForEach(Array(vm.options.enumerated()), id: \.element.id) { i, g in
                        if i > 0 { RowRule() }
                        MenuRow(icon: "house", label: g.name, detail: g.city, on: g.id == vm.current?.id) { vm.set(g) }
                    }
                }
            }
            WideButton(L("pf_home_gym_search"), icon: "magnifyingglass") { picking = true }
            if vm.current != nil { WideButton(L("settings_home_gym_clear"), look: .soft) { vm.set(nil) } }
            PageNote(L(vm.failed ? "pf_home_gym_pending" : "pf_home_gym_note"))
        }
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task { await vm.load() }
        .sheet(isPresented: $picking) { GymPickerSheet { g, _ in picking = false; vm.set(g) } }
    }
}
