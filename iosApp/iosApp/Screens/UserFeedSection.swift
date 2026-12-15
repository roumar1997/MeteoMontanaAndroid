import SwiftUI
import Shared

// Sección "PUBLICACIONES" del perfil público: posts del usuario en el feed
// (GET /api/feed?scope=user&uid=…). El backend devuelve lista vacía si el
// perfil es privado y no le sigues. Con uid = nil (perfil PROPIO, pestaña
// Perfil) usa scope=mine. Espejo de UserFeedSection.kt.

@MainActor
final class UserFeedViewModel: ObservableObject {
    @Published var posts: [FeedPost] = []
    @Published var loading = true
    @Published var endReached = false
    @Published var loadingMore = false

    private let container = AppDependencies.shared.container
    private let pageSize = 10
    /// nil = perfil propio. Siempre scope "user": el servidor solo pagina lo publicado (con "mine" venían
    /// mezcladas las piedras y vías nuevas y la página podía quedarse vacía al filtrarlas).
    let uid: String?
    private let scope = "user"

    init(uid: String?) { self.uid = uid }

    func load() async {
        do {
            let page = try await container.getFeedPage.invoke(
                scope: scope, before: nil, limit: Int32(pageSize), uid: uid)
            posts = page
            endReached = page.count < pageSize
        } catch {
            // Fallo de red: no se da el feed por terminado, para que se pueda reintentar al seguir bajando.
        }
        loading = false
    }

    func loadMore() async {
        guard !loading, !loadingMore, !endReached, let lastId = posts.last?.id else { return }
        loadingMore = true
        do {
            let page = try await container.getFeedPage.invoke(
                scope: scope, before: KotlinLong(value: lastId),
                limit: Int32(pageSize), uid: uid)
            let known = Set(posts.map { $0.id })
            posts += page.filter { !known.contains($0.id) }
            endReached = page.count < pageSize
        } catch {}
        loadingMore = false
    }

    /// Borra un post propio (optimista: lo quita de la lista y llama al server).
    func deletePost(_ post: FeedPost) {
        let previous = posts
        posts = previous.filter { $0.id != post.id }
        Task {
            do {
                try await container.deleteFeedPost.invoke(postId: post.id)
            } catch {
                posts = previous
            }
        }
    }

    func toggleLike(_ post: FeedPost) {
        let liked = !post.likedByMe
        updatePost(post.id) {
            copyPost($0, likedByMe: liked,
                     likeCount: max($0.likeCount + (liked ? 1 : -1), 0))
        }
        Task {
            do {
                let count = liked
                    ? try await container.likeFeedPost.invoke(postId: post.id)
                    : try await container.unlikeFeedPost.invoke(postId: post.id)
                updatePost(post.id) { copyPost($0, likedByMe: liked, likeCount: count.int64Value) }
            } catch {
                updatePost(post.id) {
                    copyPost($0, likedByMe: post.likedByMe, likeCount: post.likeCount)
                }
            }
        }
    }

    private func updatePost(_ id: Int64, _ transform: (FeedPost) -> FeedPost) {
        posts = posts.map { $0.id == id ? transform($0) : $0 }
    }

    // Comentarios (para la hoja compartida).
    func loadComments(_ postId: Int64) async -> [FeedComment]? {
        try? await container.getFeedComments.invoke(postId: postId)
    }

    func addComment(_ postId: Int64, _ text: String, _ parentId: String?) async -> FeedComment? {
        guard let created = await reporting(L("No se pudo enviar el comentario"), {
            try await container.addFeedComment.invoke(
            postId: postId, text: text, parentId: parentId)
        }) else { return nil }
        updatePost(postId) { copyPost($0, commentCount: $0.commentCount + 1) }
        return created
    }

    /// Like/unlike de un comentario; devuelve el likeCount actualizado (nil si falló).
    func toggleCommentLike(_ commentId: String, _ like: Bool) async -> Int64? {
        do {
            let count = like
                ? try await container.likeFeedComment.invoke(commentId: commentId)
                : try await container.unlikeFeedComment.invoke(commentId: commentId)
            return count.int64Value
        } catch { return nil }
    }

    func deleteComment(_ postId: Int64, _ commentId: String) async -> Bool {
        do {
            try await container.deleteFeedComment.invoke(commentId: commentId)
            updatePost(postId) { copyPost($0, commentCount: max($0.commentCount - 1, 0)) }
            return true
        } catch { return false }
    }
}

struct UserFeedSection: View {
    /// nil = perfil propio (scope=mine).
    let uid: String?
    /// Título de la sección (perfil propio usa "MIS PUBLICACIONES").
    let title: String
    /// true en el perfil PROPIO: recarga al volver a primer plano (post nuevo
    /// tras marcar una vía) y permite borrar los posts propios con confirmación.
    let ownProfile: Bool
    /// false cuando la sección vive en una pantalla dedicada con su propio
    /// título (MyPostsView) — paridad con showTitle de UserFeedSection.kt.
    let showTitle: Bool
    @StateObject private var vm: UserFeedViewModel
    @ObservedObject private var moderation = ModerationStore.shared
    @Environment(\.scenePhase) private var scenePhase

    @State private var commentsPost: FeedPost? = nil
    @State private var reportPost: FeedPost? = nil
    @State private var deleteCandidate: FeedPost? = nil
    @State private var navTarget: FeedNav? = nil

    init(uid: String?, title: String = L("PUBLICACIONES"), ownProfile: Bool = false,
         showTitle: Bool = true) {
        self.uid = uid
        self.title = title
        self.ownProfile = ownProfile
        self.showTitle = showTitle
        _vm = StateObject(wrappedValue: UserFeedViewModel(uid: uid))
    }

    var body: some View {
        // OJO: el Group SIEMPRE debe tener un hijo real. Antes era
        // `if !vm.loading { sectionBody }`, que con loading=true (estado inicial)
        // dejaba el Group VACÍO → el `.task` de abajo se anclaba a nada y NO se
        // disparaba → load() nunca corría → pantalla permanentemente en blanco
        // (sin spinner ni "sin publicaciones"). El spinner mantiene la vista viva.
        Group {
            if vm.loading {
                SkeletonList(count: 2, dividers: false) { SkeletonFeedCard() }
                    .frame(maxWidth: .infinity, minHeight: 320, alignment: .top)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
            } else {
                sectionBody
            }
        }
        .task { await vm.load() }
        // Perfil propio: refresca al volver a primer plano (patrón ON_RESUME
        // de Android — el post nuevo aparece tras marcar una vía).
        .onChange(of: scenePhase) { _, phase in
            if ownProfile, phase == .active { Task { await vm.load() } }
        }
        .alert("Eliminar publicación", isPresented: Binding(
            get: { deleteCandidate != nil },
            set: { if !$0 { deleteCandidate = nil } })) {
            Button("Cancelar", role: .cancel) { deleteCandidate = nil }
            Button("Eliminar", role: .destructive) {
                if let p = deleteCandidate { vm.deletePost(p) }
                deleteCandidate = nil
            }
        } message: {
            Text("¿Eliminar esta publicación del feed?")
        }
        .navigationDestination(item: $navTarget) { t in
            switch t {
            case .school(let id, let via): SchoolLoaderView(schoolId: id, openVia: via)
            case .user(let u): PublicProfileView(uid: u)
            }
        }
        .sheet(item: $commentsPost) { post in
            FeedCommentsSheet(
                post: post,
                loadComments: { await vm.loadComments($0) },
                addComment: { await vm.addComment($0, $1, $2) },
                deleteComment: { await vm.deleteComment($0, $1) },
                toggleCommentLike: { await vm.toggleCommentLike($0, $1) },
                onOpenUser: { u in
                    commentsPost = nil
                    navTarget = .user(u)
                })
        }
        .sheet(item: $reportPost) { post in
            ReportSheet(
                title: L("DENUNCIAR PUBLICACIÓN"),
                authorLabel: feedAuthorLabel(post.author)
            ) { reason, alsoBlock, details in
                moderation.report(
                    targetType: "FEED_POST", targetId: String(post.id), reason: reason, details: details,
                    alsoBlockUid: alsoBlock ? post.author.uid : nil)
            }
        }
    }

    @ViewBuilder private var sectionBody: some View {
        // "Mis publicaciones" = solo lo que el usuario ELIGE publicar (TICK /
        // PROJECT_DONE). Las de piedra/vía nueva (NEW_BLOCK/NEW_LINE) son
        // automáticas al aprobar una propuesta → no van aquí ni en el perfil
        // público. (La pestaña "Mías" del feed sí las muestra, no se toca.)
        let visible = vm.posts
            .filter { $0.kind != "NEW_BLOCK" && $0.kind != "NEW_LINE" }
            .filter { !moderation.hiddenIds.contains("FEED_POST:\($0.id)") }
        VStack(alignment: .leading, spacing: 12) {
            if showTitle {
                Text(title).eyebrow()
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if visible.isEmpty {
                Text("Sin publicaciones todavía.")
                    .font(.system(size: 14)).foregroundStyle(Cumbre.ink3)
            } else {
                ForEach(visible, id: \.id) { post in
                    FeedPostCard(
                        post: post,
                        onOpenSchool: { id, lineId, lineName, blockId in
                            // Prioridad: lineId (único) > blockId (único) > lineName
                            // (busca por texto en toda la escuela — puede chocar con
                            // otra piedra que tenga una vía con el mismo nombre).
                            navTarget = .school(id, lineId ?? blockId ?? lineName)
                        },
                        onOpenUser: { navTarget = .user($0) },
                        onToggleLike: { vm.toggleLike(post) },
                        onOpenComments: { commentsPost = post },
                        onDelete: { if post.mine { deleteCandidate = post } },
                        onReport: post.mine ? nil : { reportPost = post })
                }
                if !vm.endReached {
                    Button {
                        Task { await vm.loadMore() }
                    } label: {
                        Text("CARGAR MÁS")
                            .font(Cumbre.mono(11, .bold)).tracking(1.2)
                            .foregroundStyle(Cumbre.terra)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.plain)
                    .disabled(vm.loadingMore)
                }
            }
        }
    }
}

/// Pantalla dedicada "Mis publicaciones" (perfil propio): tus posts del feed
/// (scope=mine) con likes/comentarios/borrar y CARGAR MÁS. Reutiliza
/// UserFeedSection; se abre desde la fila del perfil. Espejo de
/// MyPostsScreen.kt de Android.
struct MyPostsView: View {
    /// H: nil = las mías; uid = las de OTRO usuario (misma pantalla).
    var uid: String? = nil
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                UserFeedSection(uid: uid, ownProfile: uid == nil, showTitle: false)
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .navigationTitle(uid == nil ? L("Mis publicaciones") : L("Publicaciones"))
        .navigationBarTitleDisplayMode(.inline)
    }
}
