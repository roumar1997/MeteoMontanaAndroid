import SwiftUI
import Shared

/// Quién me ha pedido seguirme. Una solicitud solo desaparece cuando el servidor la ha resuelto.
@MainActor
final class FollowRequestsViewModel: ObservableObject {
    enum Answer { case acceptAndFollow, accept, reject }

    @Published private(set) var loading = true
    @Published private(set) var error: String?
    @Published private(set) var people: [PublicProfile] = []
    @Published private(set) var busy = Set<String>()
    @Published var failure: String?
    private let c = AppDependencies.shared.container

    func load() async {
        loading = people.isEmpty
        error = nil
        do { people = try await c.getMyFollowRequests.invoke() } catch { self.error = ErrorPresenter.friendly(error) }
        loading = false
    }

    func answer(_ uid: String, _ answer: Answer) async {
        guard !busy.contains(uid) else { return }
        busy.insert(uid)
        defer { busy.remove(uid) }
        do {
            if answer == .reject { _ = try await c.rejectFollowRequest.invoke(requesterUid: uid) } else { _ = try await c.acceptFollowRequest.invoke(requesterUid: uid) }
            people.removeAll { $0.uid == uid }
        } catch {
            failure = ErrorPresenter.friendly(error)
            return
        }
        // Ya está aceptada: si seguirle falla, se dice solo eso.
        if answer == .acceptAndFollow, (try? await c.follows.follow(uid: uid)) == nil { failure = L("ac_accepted_not_followed") }
    }
}

/// Solicitudes para seguirme: aceptar (y seguir también), aceptar o rechazar. Gemela de `FollowRequestsScreen.kt`.
struct FollowRequestsView: View {
    @StateObject private var vm = FollowRequestsViewModel()
    @StateObject private var follow = FollowModel()
    @State private var opened: PersonTarget?

    var body: some View {
        FullListPage(title: L("profile_follow_requests"), onRefresh: { await vm.load() }) { EmptyView() } content: {
            if vm.loading || (vm.error != nil && vm.people.isEmpty) { LoadNotice(loading: vm.loading, error: vm.error) { await vm.load() } } else if vm.people.isEmpty {
                EmptyNotice(icon: "person.badge.plus", title: L("follow_requests_screen_v2_no_tienes_solicitudes_pendientes"))
            } else { ListCard(rows: vm.people, id: { $0.uid }) { row($0) } }
        }
        .navigationDestination(item: $opened) { PublicProfileView(uid: $0.uid) }
        .task { await vm.load() }
        .task { await follow.load() }
        .failureSheet($vm.failure)
    }

    /// A quien ya sigo solo queda aceptarle.
    private func row(_ p: PublicProfile) -> some View {
        let followed = follow.now.markOf(uid: p.uid) == .following
        return VStack(alignment: .leading, spacing: 0) {
            PersonRow(p, detail: L(vm.busy.contains(p.uid) ? "ac_sending" : "ac_wants_to_follow"), onTap: { opened = PersonTarget(uid: p.uid, name: p.shownName) }) { EmptyView() }
            FlowLayoutView(spacing: 6) {
                if !followed { ChoicePill(L("ac_accept_and_follow"), true) { Task { await vm.answer(p.uid, .acceptAndFollow) } } }
                ChoicePill(L("ac_accept"), followed) { Task { await vm.answer(p.uid, .accept) } }
                ChoicePill(L("ac_reject"), false) { Task { await vm.answer(p.uid, .reject) } }
            }
            .disabled(vm.busy.contains(p.uid))
        }
        .padding(.bottom, 10)
    }
}
