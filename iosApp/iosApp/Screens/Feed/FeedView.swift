import Shared
import SwiftUI

/// Las vistas del Feed. En la clasificación no hay publicaciones.
enum FeedTab: String, CaseIterable {
    case all, following, mine, ranking

    var label: String {
        switch self {
        case .all: return "feed_tab_explore"
        case .following: return "feed_tab_following"
        case .mine: return "feed_tab_mine"
        case .ranking: return "feed_tab_ranking"
        }
    }

    var scope: String? {
        switch self {
        case .all: return FeedScope.shared.ALL
        case .following: return FeedScope.shared.FOLLOWING
        case .mine: return FeedScope.shared.MINE
        case .ranking: return nil
        }
    }
}

extension FeedFilter {
    func label(all: String) -> String {
        switch self {
        case .sends: return L("feed_filter_sends")
        case .newBlocks: return L("feed_filter_new")
        default: return L(all)
        }
    }
}

/// Qué se está viendo del Feed; se recuerda la última vista y el último filtro.
@MainActor
final class FeedViewModel: ObservableObject {
    @Published private(set) var tab: FeedTab
    @Published private(set) var filter: FeedFilter
    /// Las vistas que ya se han abierto: siguen vivas para no perder por dónde ibas.
    @Published private(set) var opened: Set<FeedTab>
    private let pagers: [FeedTab: FeedPager]
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        let tab = FeedTab(rawValue: defaults.string(forKey: "feed_tab") ?? "") ?? .all
        self.tab = tab
        opened = [tab]
        let saved = defaults.string(forKey: "feed_filter")
        filter = FeedFilter.allCases.first { String(describing: $0) == saved } ?? .all
        var pagers: [FeedTab: FeedPager] = [:]
        for t in FeedTab.allCases { if let scope = t.scope { pagers[t] = FeedPager(scope: scope, pageSize: 20) } }
        self.pagers = pagers
    }

    /// La lista de una vista; nil en la clasificación.
    func pager(_ tab: FeedTab) -> FeedPager? { pagers[tab] }

    func select(_ tab: FeedTab) {
        guard tab != self.tab else { return }
        defaults.set(tab.rawValue, forKey: "feed_tab")
        self.tab = tab
        opened.insert(tab)
        Task { await refresh() }
    }

    func select(_ filter: FeedFilter) {
        defaults.set(String(describing: filter), forKey: "feed_filter")
        self.filter = filter
    }

    /// Pone al día la vista actual sin vaciar lo que ya se ve.
    func refresh() async { await pagers[tab]?.load() }
}

/// Pestaña Feed: lo que hace todo el mundo, la gente que sigues, lo tuyo y la clasificación de quien más aporta. Gemela de `FeedScreen.kt`.
struct FeedView: View {
    @StateObject private var vm = FeedViewModel()
    @Environment(\.scenePhase) private var scenePhase
    @State private var ask: FeedAsk?
    @State private var nav: FeedNav?
    @State private var filtering = false
    @State private var searching = false

    var body: some View {
        NavigationStack {
            ZStack {
                ForEach(FeedTab.allCases.filter(vm.opened.contains), id: \.self) { t in
                    let on = t == vm.tab
                    screen(t, visible: on).opacity(on ? 1 : 0).allowsHitTesting(on).accessibilityHidden(!on)
                }
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .guideHost("community")
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(item: $nav) { $0.screen }
            .navigationDestination(isPresented: $searching) { SearchUsersView() }
            // Lo recién publicado tiene que salir al volver.
            .onAppear { Task { await vm.refresh() } }
        }
        .onTabReselect(.feed) { nav = nil; searching = false }
        .onChange(of: scenePhase) { _, phase in if phase == .active { Task { await vm.refresh() } } }
        .feedSheets($ask, onOpenUser: { nav = .user($0) }, onCommentCount: { id, total in vm.pager(vm.tab)?.update(id) { $0.withCommentCount(total: total) } },
                    onDelete: { await vm.pager(vm.tab)?.delete($0) ?? false })
        .sheet(isPresented: $filtering) {
            FloatingSheet(title: L("fd_show")) {
                FlowLayoutView(spacing: 8) {
                    ForEach(FeedFilter.allCases, id: \.self) { f in ChoicePill(f.label(all: "feed_filter_all"), f == vm.filter) { vm.select(f); filtering = false } }
                }
                .padding(.top, 6).padding(.bottom, 10)
            }
        }
    }

    @ViewBuilder private func screen(_ tab: FeedTab, visible: Bool) -> some View {
        if let pager = vm.pager(tab) {
            FeedTray(tab: tab, filter: vm.filter, visible: visible, onTab: vm.select, onFilter: { filtering = true }, onRefresh: { await pager.load(pulled: true) }) {
                FeedPosts(tab: tab, filter: vm.filter, pager: pager, visible: visible, events: FeedPostEvents(ask: $ask, nav: $nav, onLike: pager.toggleLike)) { searching = true }
            }
        } else {
            RankingList(visible: visible, onTab: vm.select) { nav = .user($0) }
        }
    }
}

/// Las publicaciones de una vista, o por qué no hay.
private struct FeedPosts: View {
    let tab: FeedTab
    let filter: FeedFilter
    @ObservedObject var pager: FeedPager
    let visible: Bool
    let events: FeedPostEvents
    let onSearchUsers: () -> Void
    @ObservedObject private var moderation = ModerationStore.shared
    @StateObject private var follow = FollowModel()

    var body: some View {
        if pager.loading {
            ForEach(0..<3, id: \.self) { _ in SkeletonFeedCard().shimmer() }
        } else if let failure = pager.failure {
            FeedProblem(failure: failure) { Task { await pager.load() } }
        } else if pager.posts.isEmpty {
            empty
        } else {
            let shown = FeedPages.shared.shown(posts: pager.posts, filter: filter, hidden: moderation.hiddenIds, gone: gone)
            ForEach(shown) { post in
                FeedPostCard(post: post, events: events).guideTarget("community.post", when: visible && post.id == shown.first?.id)
            }
            if pager.endReached {
                if shown.isEmpty, filter == .all { empty } else if shown.isEmpty { MessageCard(title: L("fd_empty_filter_title"), text: L("fd_empty_filter")) }
            } else if pager.moreFailed {
                VStack(spacing: 4) {
                    SheetNote(L("fd_more_failed"))
                    ChoicePill(L("sb_retry"), true) { Task { await pager.loadMore() } }
                }
                .padding(16)
            } else {
                // Al llegar aquí se pide la página siguiente; si con ella sigue a la vista (venía corta, o no se enseña nada de ella), otra más.
                ProgressView().frame(maxWidth: .infinity).padding(20).task(id: "\(pager.posts.last?.id ?? 0)-\(pager.loadingMore)") { await Task { await pager.loadMore() }.value }
            }
        }
    }

    /// Gente bloqueada y, en «Siguiendo», a quien se ha dejado de seguir: desaparece sin esperar a recargar.
    private var gone: Set<String> { tab == .following ? moderation.blockedNow.union(follow.now.notFollowed) : moderation.blockedNow }

    @ViewBuilder private var empty: some View {
        switch tab {
        case .following: MessageCard(title: L("fd_empty_following_title"), text: L("fd_empty_following"), action: L("feed_empty_following_cta"), onAction: onSearchUsers)
        case .mine: MessageCard(title: L("fd_empty_mine_title"), text: L("fd_empty_mine"))
        default: MessageCard(title: L("fd_empty_all_title"), text: L("fd_empty_all"))
        }
    }
}

/// Sin conexión, o el servidor no responde, y no hay nada que enseñar.
struct FeedProblem: View {
    let failure: FeedFailure
    let onRetry: () -> Void
    var body: some View {
        switch failure {
        case .offline: MessageCard(title: L("fd_offline_title"), text: L("fd_offline"), action: L("sb_retry"), onAction: onRetry)
        case .error(let text): MessageCard(title: L("fd_error_title"), text: text == L("fd_error_title") ? nil : text, action: L("sb_retry"), onAction: onRetry)
        }
    }
}
