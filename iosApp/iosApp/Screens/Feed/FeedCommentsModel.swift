import Foundation
import Shared

/// Los comentarios de una publicación, lo que se está escribiendo y a quién se contesta. Se miren desde el Feed, desde un
/// perfil o desde un aviso. Gemelo de `FeedCommentsViewModel.kt`.
@MainActor
final class FeedCommentsModel: ObservableObject {
    let postId: Int64
    private let likes = LikeTaps()
    @Published private(set) var comments: [FeedComment] = []
    @Published private(set) var loading = true
    /// No han llegado: no es lo mismo que no tener ninguno.
    @Published private(set) var failed = false
    /// Cuántos hay de verdad, para la tarjeta; nil mientras no hayan llegado.
    var total: Int? { loaded ? comments.count : nil }
    private var loaded = false
    @Published var text = ""
    @Published private(set) var sending = false
    @Published private(set) var replyTo: FeedComment?

    private var container: IosDependencyContainer { AppDependencies.shared.container }

    init(postId: Int64) { self.postId = postId }

    var ready: Bool { !sending && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    func load() async {
        loading = comments.isEmpty
        failed = false
        if let list = try? await container.getFeedComments.invoke(postId: postId) { loaded = true; comments = list } else { failed = comments.isEmpty }
        loading = false
    }

    func reply(to comment: FeedComment) {
        replyTo = comment
        let mention = FeedThreads.shared.mention(comment: comment)
        if !text.hasPrefix(mention) { text = mention + text }
    }

    func cancelReply() { replyTo = nil }

    /// Si no se puede enviar, lo escrito se queda.
    func send() async -> Bool {
        guard ready else { return false }
        sending = true
        defer { sending = false }
        let body = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let parent = replyTo?.id
        guard let created = await reporting(L("fl_comment_failed"), {
            try await container.addFeedComment.invoke(postId: postId, text: body, parentId: parent, known: Set(comments.map(\.id)))
        }) else { return false }
        comments.append(created)
        failed = false
        text = ""
        replyTo = nil
        return true
    }

    /// Con el comentario caen sus respuestas.
    func delete(_ comment: FeedComment) async {
        let done: Bool? = await reporting(L("fd_delete_failed")) { try await container.deleteFeedComment.invoke(commentId: comment.id); return true }
        guard done == true else { return }
        comments = FeedThreads.shared.without(list: comments, id: comment.id)
    }

    /// Se ve al momento; si el servidor no lo acepta, vuelve a como estaba.
    func toggleLike(_ comment: FeedComment) {
        let now = comments.first { $0.id == comment.id } ?? comment
        let on = !now.likedByMe
        patch(comment.id) { $0.withLike(on: on) }
        likes.send(comment.id, before: LikeState(mine: now.likedByMe, count: now.likeCount), on: on, to: { await self.like(comment.id, on: $0) }) { like in
            self.patch(comment.id) { $0.withLikes(mine: like.mine, count: like.count) }
        }
    }

    private func like(_ id: String, on: Bool) async -> Int64? {
        await reporting(L("No se pudo registrar el me gusta")) {
            if on { return try await container.likeFeedComment.invoke(commentId: id).int64Value }
            return try await container.unlikeFeedComment.invoke(commentId: id).int64Value
        }
    }

    private func patch(_ id: String, _ change: (FeedComment) -> FeedComment) {
        comments = comments.map { $0.id == id ? change($0) : $0 }
    }
}
