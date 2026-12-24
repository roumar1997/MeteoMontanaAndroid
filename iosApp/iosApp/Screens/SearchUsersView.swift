import SwiftUI
import Shared

/// Buscar gente por nombre o usuario.
@MainActor
final class SearchUsersViewModel: ObservableObject {
    @Published private(set) var query = ""
    /// nil = todavía no ha contestado.
    @Published private(set) var results: [PublicProfile]?
    @Published private(set) var error: String?
    /// Quienes me siguen y yo no.
    @Published private(set) var suggested: [PublicProfile] = []
    @Published private(set) var recents = RecentUser.load()
    private var search: Task<Void, Never>?
    private let c = AppDependencies.shared.container

    /// Con menos letras no se busca.
    var searching: Bool { query.trimmingCharacters(in: .whitespaces).count >= 2 }

    /// Sin saber a quién sigo no se sugiere a nadie: saldría gente a la que ya sigo.
    func suggest(_ follow: FollowModel) async {
        guard suggested.isEmpty, let me = follow.me, let following = await follow.load(), let followers = try? await c.getFollowers.invoke(uid: me) else { return }
        var seen = following.union([me])
        suggested = Array(followers.filter { seen.insert($0.uid).inserted }.prefix(5))
    }

    /// Cada búsqueda cancela la anterior: una respuesta lenta no pisa a la nueva.
    func setQuery(_ q: String) {
        search?.cancel()
        query = q
        results = nil
        error = nil
        guard searching else { return }
        search = Task {
            try? await Task.sleep(for: .milliseconds(250))
            guard !Task.isCancelled else { return }
            do {
                let found = try await c.searchUsers.invoke(query: q.trimmingCharacters(in: .whitespaces), limit: 20)
                guard !Task.isCancelled else { return }
                var seen = Set<String>()
                results = found.filter { seen.insert($0.uid).inserted }
            } catch { if !Task.isCancelled { self.error = ErrorPresenter.friendly(error) } }
        }
    }

    func remember(_ p: PublicProfile) {
        recents = RecentUser.remember(RecentUser(uid: p.uid, name: p.displayName ?? p.username ?? "", username: p.username, photoUrl: p.photoUrl))
    }
}

/// Persona abierta desde el buscador: lo justo para enseñarla en «Recientes» sin pedir nada al servidor.
struct RecentUser: Codable, Identifiable {
    let uid: String
    let name: String
    let username: String?
    let photoUrl: String?
    var id: String { uid }

    private static let key = "recent_user_searches_v1"
    private static let limit = 6

    static func load() -> [RecentUser] {
        guard let data = UserDefaults.standard.data(forKey: key), let list = try? JSONDecoder().decode([RecentUser].self, from: data) else { return [] }
        return list
    }

    static func remember(_ u: RecentUser) -> [RecentUser] {
        let list = Array(([u] + load().filter { $0.uid != u.uid }).prefix(limit))
        if let data = try? JSONEncoder().encode(list) { UserDefaults.standard.set(data, forKey: key) }
        return list
    }
}

/// Buscar gente. Antes de escribir: quienes te siguen y tú no, y las últimas personas que has abierto. Gemela de
/// `SearchUsersScreen.kt`.
struct SearchUsersView: View {
    @StateObject private var vm = SearchUsersViewModel()
    @StateObject private var follow = FollowModel()
    @State private var opened: PersonTarget?

    var body: some View {
        NavigationStack {
            FullListPage(title: L("ac_search_people")) { EmptyView() } content: {
                PeopleSearchField(text: Binding(get: { vm.query }, set: { if $0 != vm.query { vm.setQuery($0) } }))
                if vm.searching { found } else { before }
            }
            .navigationDestination(item: $opened) { PublicProfileView(uid: $0.uid) }
        }
        .task { await vm.suggest(follow) }
        .failureSheet($follow.failure)
    }

    @ViewBuilder private var found: some View {
        if let results = vm.results {
            if results.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("follow_search_empty")) } else { ListCard(rows: results, id: { $0.uid }) { row($0) } }
        } else { LoadNotice(loading: vm.error == nil, error: vm.error) { vm.setQuery(vm.query) } }
    }

    @ViewBuilder private var before: some View {
        if vm.suggested.isEmpty && vm.recents.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("search_users_screen_v3_escribe_al_menos_2_letras")) }
        if !vm.suggested.isEmpty {
            GroupTitle(title: L("search_users_suggested"), count: vm.suggested.count)
            ListCard(rows: vm.suggested, id: { $0.uid }) { row($0) }
        }
        if !vm.recents.isEmpty {
            GroupTitle(title: L("search_users_recent"), count: vm.recents.count)
            ListCard(rows: vm.recents, id: { $0.uid }) { r in
                PersonRow(uid: r.uid, name: r.name.nilIfBlank ?? L("w_user"), username: r.username, photoUrl: r.photoUrl, onTap: { open(r.uid, r.name) }) { EmptyView() }
            }
        }
    }

    private func row(_ p: PublicProfile) -> some View {
        PersonRow(p, onTap: { vm.remember(p); open(p.uid, p.shownName) }) {
            if let grade = p.topGrade?.nilIfBlank { GradePill(grade: grade) }
            FollowPill(uid: p.uid, name: p.shownName, model: follow)
        }
    }

    private func open(_ uid: String, _ name: String) {
        hideKeyboard()
        opened = PersonTarget(uid: uid, name: name)
    }
}
