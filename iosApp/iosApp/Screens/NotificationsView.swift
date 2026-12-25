import Shared
import SwiftUI

/// La bandeja de avisos. Lo que se borra se quita al momento y, si el servidor no lo borra, vuelve a salir y se cuenta.
@MainActor
final class NotificationsViewModel: ObservableObject {
    @Published private(set) var items: [Shared.Notification] = []
    @Published private(set) var loading = true
    /// No se ha podido traer la bandeja.
    @Published private(set) var error: String?
    /// Algo que no se ha podido borrar.
    @Published var failure: String?
    private let c = AppDependencies.shared.container

    /// Varios me gusta de lo mismo van en uno, y repartidos en hoy, esta semana y antes.
    var groups: [NotificationGroup] { NotificationGrouping.shared.group(items: items) }
    var anyUnread: Bool { items.contains { $0.readAt == nil } }

    func load(_ follow: FollowModel) async {
        loading = items.isEmpty
        error = nil
        do {
            let inbox = try await c.getMyNotifications.invoke(limit: 50)
            for n in inbox.items { if let uid = n.actorUid { follow.know(uid, n.iFollowActor ? .following : n.followRequested ? .requested : .none) } }
            items = inbox.items
        } catch { self.error = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
        loading = false
    }

    /// Al tocar un aviso (o un grupo de me gusta) queda leído.
    func open(_ group: NotificationGroup) {
        let unread = group.members.filter { $0.readAt == nil }.map(\.id)
        guard !unread.isEmpty else { return }
        seen(Set(unread))
        Task { for id in unread { try? await c.markNotificationRead.invoke(id: id) } }
    }

    func readAll() {
        guard anyUnread else { return }
        seen(Set(items.map(\.id)))
        Task { try? await c.markAllNotificationsRead.invoke() }
    }

    func delete(_ group: NotificationGroup) {
        let gone = group.members
        remove(gone) { [c] in for n in gone { try await c.deleteNotification.invoke(id: n.id) } }
    }

    func deleteAll() { remove(items) { [c] in try await c.deleteAllNotifications.invoke() } }

    private func remove(_ gone: [Shared.Notification], onServer: @escaping () async throws -> Void) {
        let ids = Set(gone.map(\.id))
        items.removeAll { ids.contains($0.id) }
        Task {
            do { try await onServer() } catch {
                let here = Set(items.map(\.id))
                items = (items + gone.filter { !here.contains($0.id) }).sorted { $0.createdAt > $1.createdAt }
                failure = ErrorPresenter.friendly(error, fallback: L("error_unknown"))
            }
        }
    }

    private func seen(_ ids: Set<String>) {
        let now = ISO8601DateFormatter().string(from: Date())
        items = items.map { $0.readAt == nil && ids.contains($0.id) ? $0.read(at: now) : $0 }
    }
}

/// A dónde lleva un aviso.
struct NotificationRoute: Identifiable, Hashable {
    let place: NotificationPlace
    let targetId: String
    let title: String
    var id: String { "\(place)-\(targetId)" }

    init?(_ n: Shared.Notification) {
        guard let t = NotificationTarget.companion.of(n: n) else { return nil }
        place = t.place; targetId = t.id ?? ""; title = n.title
    }

    static func == (a: NotificationRoute, b: NotificationRoute) -> Bool { a.id == b.id }
    func hash(into hasher: inout Hasher) { hasher.combine(id) }
}

/// Avisos de hoy, de esta semana y de antes. Al salir quedan todos leídos. Gemela de `NotificationsScreen.kt`.
struct NotificationsView: View {
    @StateObject private var vm = NotificationsViewModel()
    @StateObject private var follow = FollowModel()
    @Environment(\.dismiss) private var dismiss
    @State private var route: NotificationRoute?
    @State private var deletingAll = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                header
                list
            }
            .background(Cumbre.bg.ignoresSafeArea()).toolbar(.hidden, for: .navigationBar)
            .navigationDestination(item: $route, destination: page)
        }
        .task { await vm.load(follow) }
        .sheet(isPresented: $deletingAll) {
            ConfirmSheet(title: L("notifications_screen_borrar_todas"), text: L("notifications_screen_se_eliminaran_todas_tus"), confirm: L("notifications_delete_all"), onConfirm: vm.deleteAll)
        }
        .failureSheet($vm.failure)
        .failureSheet($follow.failure)
        .onDisappear { vm.readAll() }
    }

    private var header: some View {
        HStack(spacing: 0) {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), tint: Cumbre.ink) { dismiss() }.frame(width: 44)
            Text(L("notifications_title")).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            if vm.anyUnread { FloatingHeaderIcon(icon: "checkmark.circle", label: L("notifications_mark_read")) { vm.readAll() }.frame(width: 44) }
            if !vm.items.isEmpty { FloatingHeaderIcon(icon: "trash", label: L("notifications_delete_all")) { deletingAll = true }.frame(width: 44) }
        }
        .padding(.horizontal, 6).frame(minHeight: 52)
    }

    /// Una lista del sistema: es la que trae el gesto de borrar.
    private var list: some View {
        let groups = vm.groups
        return List {
            if vm.items.isEmpty {
                Group {
                    if vm.loading || vm.error != nil { LoadNotice(loading: vm.loading, error: vm.error) { await vm.load(follow) } } else {
                        EmptyNotice(icon: "bell", title: L("notifications_empty"), note: L("notifications_screen_v3_aqui_te_avisaremos_de_nuevos"))
                    }
                }
                .listRowInsets(EdgeInsets(top: 4, leading: Floating.side, bottom: 4, trailing: Floating.side)).listRowSeparator(.hidden).listRowBackground(Color.clear)
            }
            ForEach(NotificationSection.allCases, id: \.self) { section in
                let rows = groups.filter { $0.section == section }
                if !rows.isEmpty {
                    Text(notificationSectionTitle(section)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).accessibilityAddTraits(.isHeader)
                        .listRowInsets(EdgeInsets(top: 12, leading: Floating.side + 14, bottom: 6, trailing: Floating.side)).listRowSeparator(.hidden).listRowBackground(Color.clear)
                    ForEach(Array(rows.enumerated()), id: \.element.id) { i, group in
                        NotificationRowView(g: group, first: i == 0, follow: follow) { vm.open(group); route = NotificationRoute(group.lead) }
                            .listRowInsets(EdgeInsets()).listRowSeparator(.hidden)
                            .listRowBackground(UnevenRoundedRectangle(topLeadingRadius: i == 0 ? 20 : 0, bottomLeadingRadius: i == rows.count - 1 ? 20 : 0,
                                                                      bottomTrailingRadius: i == rows.count - 1 ? 20 : 0, topTrailingRadius: i == 0 ? 20 : 0)
                                .fill(Cumbre.cardBg).padding(.horizontal, Floating.side))
                            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                Button { vm.delete(group) } label: { Label(L("notifications_screen_v2_borrar"), systemImage: "trash") }.tint(Color(hex: 0xB3261E))
                            }
                    }
                }
            }
        }
        .listStyle(.plain).scrollContentBackground(.hidden).environment(\.defaultMinListRowHeight, 1).contentMargins(.bottom, 24, for: .scrollContent)
        .refreshable { await Task { await vm.load(follow) }.value }
    }

    @ViewBuilder private func page(_ r: NotificationRoute) -> some View {
        switch r.place {
        case .school: SchoolDetailLoaderView(schoolId: r.targetId)
        case .user: PublicProfileView(uid: r.targetId)
        case .chat: ChatView(otherUid: r.targetId, otherName: r.title)
        case .meetup: MeetupDetailView(meetupId: r.targetId)
        case .feedPost: FeedPostDetailView(postIdString: r.targetId)
        case .submissions: MyProposalsView()
        default: FollowRequestsView()
        }
    }
}

func notificationSectionTitle(_ s: NotificationSection) -> String {
    switch s {
    case .today: return L("notif_section_today")
    case .thisWeek: return L("notif_section_week")
    default: return L("notif_section_earlier")
    }
}
