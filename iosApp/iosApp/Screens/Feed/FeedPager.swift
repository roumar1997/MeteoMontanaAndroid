import Foundation
import Shared

/// Lo que se le puede hacer a una publicación.
enum FeedPostActions {
    private static var container: IosDependencyContainer { AppDependencies.shared.container }

    /// Cuántos «me gusta» tiene ahora; nil si no ha llegado (y se avisa).
    static func like(_ id: Int64, on: Bool) async -> Int64? {
        await reporting(L("No se pudo registrar el me gusta")) {
            if on { return try await container.likeFeedPost.invoke(postId: id).int64Value }
            return try await container.unlikeFeedPost.invoke(postId: id).int64Value
        }
    }

    static func delete(_ id: Int64) async -> Bool {
        let done: Bool? = await reporting(L("fd_delete_failed")) { try await container.deleteFeedPost.invoke(postId: id); return true }
        return done ?? false
    }
}

/// No hay nada que enseñar: sin conexión, o por un error que se cuenta.
enum FeedFailure: Equatable {
    case offline, error(String)

    init(_ error: Error) {
        let text = ErrorPresenter.friendly(error, fallback: L("fd_error_title"))
        self = text == L("Sin conexión. Inténtalo de nuevo.") ? .offline : .error(text)
    }
}

/// Una lista de publicaciones que se va cargando por páginas (el cursor es el id de la última). Cada pestaña del Feed y
/// cada perfil tienen la suya: así lo que llega tarde de una no se cuela en otra. Gemela de `FeedPager.kt`.
@MainActor
final class FeedPager: ObservableObject {
    @Published private(set) var posts: [FeedPost] = []
    /// Primera carga, con la lista vacía.
    @Published private(set) var loading = true
    @Published private(set) var loadingMore = false
    /// La página siguiente no ha llegado: se ofrece reintentar en vez de girar para siempre.
    @Published private(set) var moreFailed = false
    @Published private(set) var endReached = false
    @Published private(set) var failure: FeedFailure?

    private let fetch: (KotlinLong?) async throws -> [FeedPost]
    private var first: Task<Void, Never>?
    /// Se ha tirado de la lista: lo que llegue empieza de cero.
    private var fresh = false
    private let likes = LikeTaps()

    init(fetch: @escaping (KotlinLong?) async throws -> [FeedPost]) {
        self.fetch = fetch
    }

    /// Pide la primera página sin vaciar lo que ya se ve. Si ya se está pidiendo, espera a esa. `pulled`: lo ha pedido la persona
    /// tirando de la lista, y empieza de cero.
    func load(pulled: Bool = false) async {
        if pulled { fresh = true }
        if let first { return await first.value }
        let task = Task { await loadFirst() }
        first = task
        await task.value
        first = nil
    }

    private func loadFirst() async {
        loading = posts.isEmpty
        if posts.isEmpty { failure = nil }
        do {
            let since = likes.moment()
            let page = try await fetch(nil)
            set(FeedPages.shared.refreshed(old: current, page: likes.kept(posts: page, since: since), fresh: fresh))
            failure = nil
            moreFailed = false
        } catch {
            // Con algo que enseñar, un fallo no borra la lista.
            if posts.isEmpty { failure = FeedFailure(error) }
        }
        fresh = false
        loading = false
    }

    func loadMore() async {
        guard let cursor = posts.last?.id, !loading, !loadingMore, !endReached else { return }
        loadingMore = true
        moreFailed = false
        do {
            let since = likes.moment()
            let page = try await fetch(KotlinLong(value: cursor))
            if let all = FeedPages.shared.appended(old: current, cursor: cursor, page: likes.kept(posts: page, since: since)) { set(all) }
        } catch {
            moreFailed = true
        }
        loadingMore = false
    }

    /// Se ve al momento; si el servidor no lo acepta, vuelve a como estaba.
    func toggleLike(_ post: FeedPost) {
        // Lo que hay ahora, no lo pintado: dos toques en el mismo instante traen la misma publicación.
        let now = posts.first { $0.id == post.id } ?? post
        let on = !now.likedByMe
        update(post.id) { $0.withLike(on: on) }
        likes.send("\(post.id)", before: LikeState(mine: now.likedByMe, count: now.likeCount), on: on, to: { await FeedPostActions.like(post.id, on: $0) }) { like in
            self.update(post.id) { $0.withLikes(mine: like.mine, count: like.count) }
        }
    }

    /// Hasta que no se ha borrado de verdad sigue en la lista.
    func delete(_ post: FeedPost) async -> Bool {
        guard await FeedPostActions.delete(post.id) else { return false }
        posts.removeAll { $0.id == post.id }
        return true
    }

    func update(_ id: Int64, _ change: (FeedPost) -> FeedPost) {
        posts = posts.map { $0.id == id ? change($0) : $0 }
    }

    private var current: FeedPosts { FeedPosts(posts: posts, endReached: endReached) }
    private func set(_ all: FeedPosts) { posts = all.posts; endReached = all.endReached }
}

extension LikeTaps {
    /// Manda lo tocado hasta que el servidor tiene lo último; `show` recibe cómo queda. Si ya se estaba mandando, sale detrás.
    @MainActor
    func send(_ id: String, before: LikeState, on: Bool, to server: @escaping (Bool) async -> Int64?, show: @escaping (LikeState) -> Void) {
        guard tap(id: id, before: before, on: on) else { return }
        Task {
            while let wanted = next(id: id)?.boolValue {
                answered(id: id, sent: wanted, count: await server(wanted).map { KotlinLong(value: $0) })
            }
            if let like = finish(id: id) { show(like) }
        }
    }
}

extension FeedPager {
    /// Las publicaciones de un ámbito del Feed (o de una persona).
    convenience init(scope: String, uid: String? = nil, pageSize: Int32) {
        let useCase = AppDependencies.shared.container.getFeedPage
        self.init { before in try await useCase.invoke(scope: scope, before: before, limit: pageSize, uid: uid) }
    }
}
