import Shared
import SwiftUI

/// «Mis publicaciones», o las de otra persona. Si su perfil es privado y no se le sigue, llega vacío. Gemela de `UserPostsScreen.kt`.
struct MyPostsView: View {
    /// nil = las mías.
    let uid: String?
    // Siempre el ámbito «user»: con «mine» venían mezcladas las piedras nuevas y una página podía quedarse vacía al quitarlas.
    @StateObject private var pager: FeedPager
    @ObservedObject private var moderation = ModerationStore.shared
    @Environment(\.dismiss) private var dismiss
    @State private var ask: FeedAsk?
    @State private var nav: FeedNav?

    init(uid: String? = nil) {
        self.uid = uid
        _pager = StateObject(wrappedValue: FeedPager(scope: FeedScope.shared.USER, uid: uid, pageSize: 10))
    }

    var body: some View {
        FullPage(title: L(uid == nil ? "feed_my_posts_section" : "feed_posts_section"), onClose: { dismiss() }) { EmptyView() } content: {
            posts
        } footer: { EmptyView() }
        .toolbar(.hidden, for: .navigationBar)
        .navigationDestination(item: $nav) { $0.screen }
        .feedSheets($ask, onOpenUser: { nav = .user($0) }, onCommentCount: { id, total in pager.update(id) { $0.withCommentCount(total: total) } },
                    onDelete: { await pager.delete($0) })
        .onAppear { Task { await pager.load() } }
    }

    @ViewBuilder private var posts: some View {
        let shown = FeedPages.shared.shown(posts: pager.posts, filter: .sends, hidden: moderation.hiddenIds, gone: moderation.blockedNow)
        if pager.loading {
            ForEach(0..<2, id: \.self) { _ in SkeletonFeedCard().shimmer() }
        } else if let failure = pager.failure {
            FeedProblem(failure: failure) { Task { await pager.load() } }
        } else if shown.isEmpty && pager.endReached {
            if uid == nil { MessageCard(title: L("fd_empty_mine_title"), text: L("fd_empty_mine")) } else { MessageCard(title: L("feed_posts_empty")) }
        } else {
            LazyVStack(spacing: 12) {
                ForEach(shown) { FeedPostCard(post: $0, events: FeedPostEvents(ask: $ask, nav: $nav, onLike: pager.toggleLike)) }
                if pager.loadingMore {
                    ProgressView().padding(12)
                } else if !pager.endReached {
                    ChoicePill(L(pager.moreFailed ? "sb_retry" : "feed_load_more"), false) { Task { await pager.loadMore() } }.padding(12)
                }
            }
        }
    }
}
