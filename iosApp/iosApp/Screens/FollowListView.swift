import SwiftUI
import Shared

@MainActor
final class FollowListViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var error: String?
    @Published private(set) var people: [PublicProfile] = []
    @Published var failure: String?
    private let c = AppDependencies.shared.container

    func load(uid: String, mode: FollowListMode, follow: FollowModel) async {
        loading = people.isEmpty
        error = nil
        let mine = uid == follow.me
        do {
            let since = follow.store.moment()
            let list = try await (mode == .followers ? c.getFollowers.invoke(uid: uid) : c.getFollowing.invoke(uid: uid))
            var seen = Set<String>()
            people = list.filter { seen.insert($0.uid).inserted }
            loading = false
            if mine && mode == .following { follow.store.knowFollowing(uids: seen, since: since) } else { await follow.load() }
        } catch {
            self.error = ErrorPresenter.friendly(error)
            loading = false
        }
    }

    /// Deja de seguirme. La fila solo se va si el servidor lo ha hecho.
    func remove(_ uid: String) async {
        do {
            _ = try await c.removeFollower.invoke(uid: uid)
            people.removeAll { $0.uid == uid }
        } catch { failure = ErrorPresenter.friendly(error) }
    }
}

/// Seguidores o seguidos de alguien, con buscador y el botón de seguir en cada fila. Gemela de `FollowListScreen.kt`.
struct FollowListView: View {
    let uid: String
    let mode: FollowListMode
    @StateObject private var vm = FollowListViewModel()
    @StateObject private var follow = FollowModel()
    @State private var query = ""
    @State private var opened: PersonTarget?
    @State private var removing: PublicProfile?

    private var shown: [PublicProfile] {
        let q = SchoolLinesExplorer.shared.fold(text: query).drop { $0 == "@" }
        return q.isEmpty ? vm.people : vm.people.filter { p in [p.displayName, p.username].contains { SchoolLinesExplorer.shared.fold(text: $0 ?? "").contains(q) } }
    }

    var body: some View {
        FullListPage(title: L(mode == .followers ? "w_followers" : "w_following"), onRefresh: { await vm.load(uid: uid, mode: mode, follow: follow) }) { EmptyView() } content: {
            if !vm.people.isEmpty { PeopleSearchField(text: $query) }
            if vm.loading || (vm.error != nil && vm.people.isEmpty) {
                LoadNotice(loading: vm.loading, error: vm.error) { await vm.load(uid: uid, mode: mode, follow: follow) }
            } else if shown.isEmpty {
                EmptyNotice(icon: "person", title: L(!query.isEmpty ? "follow_search_empty" : mode == .followers ? "ac_no_followers" : "ac_no_following"))
            } else {
                ListCard(rows: shown, id: { $0.uid }) { p in
                    PersonRow(p, onTap: { hideKeyboard(); opened = PersonTarget(uid: p.uid, name: p.shownName) }) {
                        FollowPill(uid: p.uid, name: p.shownName, model: follow)
                        // Solo puedo quitar seguidores de los míos.
                        if mode == .followers && uid == follow.me {
                            Button { removing = p } label: {
                                Image(systemName: "xmark").font(.system(size: 14)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 40).contentShape(Rectangle())
                            }
                            .buttonStyle(.plain).accessibilityLabel(L("ac_remove_follower", p.shownName))
                        }
                    }
                }
            }
        }
        .navigationDestination(item: $opened) { PublicProfileView(uid: $0.uid) }
        .task { if vm.people.isEmpty { await vm.load(uid: uid, mode: mode, follow: follow) } }
        .sheet(isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } })) {
            if let p = removing {
                ConfirmSheet(title: L("ac_remove_follower_title", p.shownName), text: L("ac_remove_follower_note"), confirm: L("ac_remove")) { Task { await vm.remove(p.uid) } }
            }
        }
        .failureSheet($vm.failure)
        .failureSheet($follow.failure)
    }
}

struct PeopleSearchField: View {
    @Binding var text: String
    @FocusState private var focused: Bool
    var body: some View { FloatingSearchField(text: $text, placeholder: L("search_users_hint"), focused: $focused).padding(.bottom, 10) }
}
