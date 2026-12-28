import Shared
import SwiftUI

@MainActor
final class FeedPostDetailModel: ObservableObject {
    @Published private(set) var post: FeedPost?
    /// Ya no existe, o no se puede ver.
    @Published private(set) var gone = false
    @Published private(set) var failure: FeedFailure?
    // Un aviso puede traer algo que no es un número: entonces no hay publicación que enseñar.
    private let postId: Int64?
    private let likes = LikeTaps()

    init(postId: Int64?) { self.postId = postId }

    func load() async {
        failure = nil
        guard let postId else { gone = true; return }
        do {
            post = try await AppDependencies.shared.container.getFeedPost.invoke(postId: postId)
        } catch {
            if String(describing: error).contains("404") { gone = true } else { failure = FeedFailure(error) }
        }
    }

    func toggleLike(_ post: FeedPost) {
        let now = self.post ?? post
        let on = !now.likedByMe
        change { $0.withLike(on: on) }
        likes.send("\(post.id)", before: LikeState(mine: now.likedByMe, count: now.likeCount), on: on, to: { await FeedPostActions.like(post.id, on: $0) }) { like in
            self.change { $0.withLikes(mine: like.mine, count: like.count) }
        }
    }

    func change(_ edit: (FeedPost) -> FeedPost) { post = post.map(edit) }
}

/// Una publicación sola, con sus comentarios: a donde llevan los avisos. Gemela de `FeedPostDetailScreen.kt`.
struct FeedPostDetailView: View {
    @StateObject private var model: FeedPostDetailModel
    @StateObject private var comments: FeedCommentsModel
    @ObservedObject private var moderation = ModerationStore.shared
    @Environment(\.dismiss) private var dismiss
    @State private var ask: FeedAsk?
    @State private var nav: FeedNav?
    @FocusState private var focused: Bool

    init(postIdString: String) {
        let id = Int64(postIdString)
        _model = StateObject(wrappedValue: FeedPostDetailModel(postId: id))
        _comments = StateObject(wrappedValue: FeedCommentsModel(postId: id ?? 0))
    }

    var body: some View {
        Group {
            if let post = model.post { page(post) } else { empty }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationDestination(item: $nav) { $0.screen }
        .feedSheets($ask, onOpenUser: { nav = .user($0) }, onCommentCount: { _, total in count(total) }, onDelete: { post in
            guard await FeedPostActions.delete(post.id) else { return false }
            dismiss()
            return true
        })
        .task { if model.post == nil { await model.load() } }
        .revealsNew(comments.comments.map(\.id))
        .task { await comments.load() }
        .onChange(of: model.gone) { _, gone in if gone { ErrorPresenter.shared.show(L("feed_post_gone")); dismiss() } }
        // Lo denunciado deja de verse: al cerrar el aviso de gracias, se vuelve atrás.
        .onChange(of: ask == nil) { _, closed in
            if closed, let id = model.post?.id, moderation.hiddenIds.contains("FEED_POST:\(id)") { dismiss() }
        }
    }

    private var empty: some View {
        FullPage(title: L("feed_post_title"), onClose: { dismiss() }) { EmptyView() } content: {
            if let failure = model.failure { FeedProblem(failure: failure) { Task { await model.load(); await comments.load() } } } else { SkeletonFeedCard().shimmer() }
        } footer: { EmptyView() }
    }

    private func page(_ post: FeedPost) -> some View {
        let all = FeedPostEvents(ask: $ask, nav: $nav, onLike: model.toggleLike)
        // Los comentarios ya están debajo: no hace falta abrirlos en una hoja.
        let events = FeedPostEvents(onOpenStone: all.onOpenStone, onOpenUser: all.onOpenUser, onLike: all.onLike) { what in
            if case .comments = what { focused = true } else { all.onAsk(what) }
        }
        return FullPage(title: L("feed_post_title"), onClose: { dismiss() }) { EmptyView() } content: {
            FeedPostCard(post: post, events: events, full: true)
            PageCard(L("feed_comments_title")) {
                FeedCommentList(model: comments, focused: $focused, onOpenUser: { nav = .user($0) }, onCount: count)
            }
        } footer: {
            FeedCommentField(model: comments, focused: $focused)
        }
    }

    private func count(_ total: Int32) { model.change { $0.withCommentCount(total: total) } }
}
