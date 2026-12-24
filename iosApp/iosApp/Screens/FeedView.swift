import SwiftUI
import Shared

// Pestaña Comunidad: feed social (Explorar | Siguiendo | Mías + trofeo RANKING)
// — espejo de FeedScreen.kt / FeedViewModel.kt de Android.

/// Vistas del selector superior (se persiste la última en UserDefaults).
enum FeedTab: String {
    case following, all, mine, ranking

    var scopeParam: String {
        switch self {
        case .following: return "following"
        case .mine: return "mine"
        default: return "all"
        }
    }
}

/// Filtro "Mostrar:" por tipo de post — SOLO en cliente (oculta sobre lo
/// cargado; la paginación sigue trayendo todo).
enum FeedFilter: String {
    case all, sends, newBlocks
}

/// ¿El post pasa el filtro "Mostrar:"? (Ascensos = TICK|PROJECT_DONE,
/// Piedras nuevas = NEW_BLOCK|NEW_LINE).
func feedMatchesFilter(_ post: FeedPost, _ filter: FeedFilter) -> Bool {
    switch filter {
    case .all: return true
    case .sends: return post.kind == "TICK" || post.kind == "PROJECT_DONE"
    case .newBlocks: return post.kind == "NEW_BLOCK" || post.kind == "NEW_LINE"
    }
}

/// Eyebrow del tipo de post; para TICK distingue por modalidad (paridad con
/// kindLabel de FeedScreen.kt).
func feedKindLabel(_ kind: String, _ discipline: String?) -> String {
    switch kind {
    case "PROJECT_DONE": return L("PROYECTO CONSEGUIDO")
    case "NEW_BLOCK": return L("PIEDRA NUEVA")
    case "NEW_LINE": return L("VÍA NUEVA")
    default:
        let d = (discipline ?? "").uppercased()
        if d == "BOULDER" { return L("BLOQUE HECHO") }
        if d == "ROUTE" { return L("VÍA HECHA") }
        return L("HECHO")
    }
}

/// "hace 2 h" a partir de un createdAt "yyyy-MM-ddTHH:mm:ss" (hora del servidor).
private let feedTimeFormatter: DateFormatter = {
    let df = DateFormatter()
    df.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
    df.locale = Locale(identifier: "en_US_POSIX")
    // La hora del servidor es UTC (interpretarla como local sumaba 2h en España).
    df.timeZone = TimeZone(identifier: "UTC")
    return df
}()

func feedRelativeTime(_ createdAt: String) -> String {
    let df = feedTimeFormatter
    guard let date = df.date(from: String(createdAt.prefix(19))) else { return "" }
    let minutes = max(Int(Date().timeIntervalSince(date) / 60), 0)
    if minutes < 1 { return "ahora" }
    if minutes < 60 { return L("hace %@ min", minutes) }
    if minutes < 60 * 24 { return L("hace %@ h", minutes / 60) }
    return L("hace %@ días", minutes / (60 * 24))
}

/// Tipo de inicio → etiqueta legible (mismo mapeo que StartTypeLabel.kt de
/// Android: SIT/STAND/JUMP/TRAV). nil si no se reconoce.
func feedStartTypeLabel(_ startType: String?) -> String? {
    switch startType?.uppercased() {
    case "SIT": return L("Sentado")
    case "SEMI": return "Semi-sit"
    case "STAND": return L("Pie")
    case "JUMP": return L("Lance")
    case "TRAV": return "Trav."
    default: return nil
    }
}

/// Título «vía · grado · inicio» del post (paridad con FeedPostCard de Android).
func feedPostTitle(_ post: FeedPost) -> String {
    var t = post.lineName ?? post.blockName ?? ""
    if let g = post.grade, !g.isEmpty { t += " · \(g)" }
    if let s = feedStartTypeLabel(post.startType) { t += " · \(s)" }
    return t
}

/// «piedra · escuela · roca» del post.
func feedPostPlace(_ post: FeedPost) -> String {
    var parts: [String] = []
    if let b = post.blockName, !b.isEmpty, post.lineName != nil { parts.append(b) }
    if let s = post.schoolName, !s.isEmpty { parts.append(s) }
    if let r = post.rockType, !r.isEmpty { parts.append(rockLabel(r)) }
    return parts.joined(separator: " · ")
}

// Los modelos de Kotlin ya traen `id` → conformance directa para
// sheet(item:)/ForEach.
extension FeedPost: Identifiable {}
extension FeedComment: Identifiable {}

// MARK: - ViewModel

@MainActor
final class FeedViewModel: ObservableObject {
    @Published var tab: FeedTab
    @Published var filter: FeedFilter
    @Published var posts: [FeedPost] = []
    /// Primera carga del scope actual (spinner a pantalla).
    @Published var loading = false
    @Published var loadingMore = false
    @Published var endReached = false
    /// Fallo de carga sin contenido previo → estado offline/error estándar.
    @Published var failed = false

    private let container = AppDependencies.shared.container
    private let pageSize = 20
    /// Token para descartar respuestas de un scope ya abandonado.
    private var loadGeneration = 0

    init() {
        let d = UserDefaults.standard
        tab = FeedTab(rawValue: d.string(forKey: "feed_tab") ?? "") ?? .all
        filter = FeedFilter(rawValue: d.string(forKey: "feed_filter") ?? "") ?? .all
    }

    func selectTab(_ t: FeedTab) {
        guard t != tab else { return }
        UserDefaults.standard.set(t.rawValue, forKey: "feed_tab")
        tab = t
        // RANKING pinta CommunityView (su propio VM); el feed no recarga.
        if t != .ranking {
            Task { await load(initial: posts.isEmpty) }
        }
    }

    func selectFilter(_ f: FeedFilter) {
        guard f != filter else { return }
        UserDefaults.standard.set(f.rawValue, forKey: "feed_filter")
        filter = f
    }

    /// Recarga silenciosa (al volver a primer plano / reintentar): primera
    /// página sin spinner si ya había contenido.
    func refreshSilent() async {
        guard tab != .ranking else { return }
        await load(initial: posts.isEmpty)
    }

    func load(initial: Bool) async {
        let t = tab
        loadGeneration += 1
        let gen = loadGeneration
        if initial { loading = true; failed = false }
        do {
            let page = try await container.getFeedPage.invoke(
                scope: t.scopeParam, before: nil, limit: Int32(pageSize), uid: nil)
            guard gen == loadGeneration, tab == t else { return }
            posts = page
            loading = false
            failed = false
            endReached = page.count < pageSize
        } catch {
            guard gen == loadGeneration, tab == t else { return }
            loading = false
            // Con contenido previo el error no borra la lista.
            if posts.isEmpty { failed = true }
        }
    }

    /// Página siguiente (cursor = id del último post visible).
    func loadMore() async {
        guard !loading, !loadingMore, !endReached, tab != .ranking else { return }
        guard let lastId = posts.last?.id else { return }
        loadingMore = true
        do {
            let page = try await container.getFeedPage.invoke(
                scope: tab.scopeParam, before: KotlinLong(value: lastId),
                limit: Int32(pageSize), uid: nil)
            let known = Set(posts.map { $0.id })
            posts += page.filter { !known.contains($0.id) }
            endReached = page.count < pageSize
        } catch {}
        loadingMore = false
    }

    /// Toggle like con actualización optimista; el server devuelve el contador real.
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
                // Revertir el optimismo si falló + avisar (antes fallaba en silencio).
                updatePost(post.id) {
                    copyPost($0, likedByMe: post.likedByMe, likeCount: post.likeCount)
                }
                ErrorPresenter.shared.show(
                    ErrorPresenter.friendly(error, fallback: L("No se pudo registrar el me gusta")))
            }
        }
    }

    func deletePost(_ post: FeedPost) {
        Task {
            do {
                try await container.deleteFeedPost.invoke(postId: post.id)
                posts.removeAll { $0.id == post.id }
            } catch {
                ErrorPresenter.shared.show(
                    ErrorPresenter.friendly(error, fallback: L("No se pudo borrar la publicación")))
            }
        }
    }

    private func updatePost(_ id: Int64, _ transform: (FeedPost) -> FeedPost) {
        posts = posts.map { $0.id == id ? transform($0) : $0 }
    }

    // ── Comentarios (hoja compartida) ──────────────────────────────────────

    func loadComments(_ postId: Int64) async -> [FeedComment]? {
        try? await container.getFeedComments.invoke(postId: postId)
    }

    func addComment(_ postId: Int64, _ text: String, _ parentId: String?) async -> FeedComment? {
        guard let created = await reporting(L("No se pudo enviar el comentario"), {
            try await container.addFeedComment.invoke(postId: postId, text: text, parentId: parentId)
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

/// Copia de un FeedPost con campos cambiados (los data class de Kotlin no
/// exponen copy() con defaults en Swift → se pasan TODOS los argumentos).
func copyPost(_ p: FeedPost, likedByMe: Bool? = nil, likeCount: Int64? = nil,
              commentCount: Int64? = nil) -> FeedPost {
    FeedPost(
        id: p.id, kind: p.kind, createdAt: p.createdAt, author: p.author,
        schoolId: p.schoolId, schoolName: p.schoolName,
        blockId: p.blockId, blockName: p.blockName,
        lineId: p.lineId, lineName: p.lineName, grade: p.grade,
        discipline: p.discipline, rockType: p.rockType,
        photoPath: p.photoPath, linePath: p.linePath,
        likeCount: likeCount ?? p.likeCount,
        likedByMe: likedByMe ?? p.likedByMe,
        commentCount: commentCount ?? p.commentCount,
        mine: p.mine,
        startType: p.startType, caption: p.caption, photoUrl: p.photoUrl,
        blockLines: p.blockLines, otherFacesLines: p.otherFacesLines,
        sectorName: p.sectorName, onsight: p.onsight, flash: p.flash, attempts: p.attempts)
}

// MARK: - Vista principal

/// Destino de navegación desde una tarjeta del feed.
enum FeedNav: Identifiable, Hashable {
    case school(String, String?)   // (schoolId, lineName para abrir su piedra)
    case user(String)
    var id: String {
        switch self {
        case .school(let s, let v): return "school-\(s)-\(v ?? "")"
        case .user(let u): return "user-\(u)"
        }
    }
}

struct FeedView: View {
    @StateObject private var vm = FeedViewModel()
    @ObservedObject private var moderation = ModerationStore.shared
    @Environment(\.scenePhase) private var scenePhase
    /// Vuelve a subir la lista arriba del todo — sube cada vez que se pulsa
    /// la pestaña "Feed" estando YA en Feed (MainTabView lo incrementa).
    var scrollToTopSignal: Int = 0

    @State private var commentsPost: FeedPost? = nil
    @State private var deleteCandidate: FeedPost? = nil
    @State private var reportPost: FeedPost? = nil
    @State private var showSearchUsers = false
    @State private var navTarget: FeedNav? = nil

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                header
                tabsRow
                Divider().overlay(Cumbre.rule)
                if vm.tab != .ranking {
                    filterRow
                    Divider().overlay(Cumbre.rule)
                }
                if vm.tab == .ranking {
                    // Ranking de contribuidores: la pantalla existente, embebida.
                    CommunityView()
                        .navigationTitle("")
                } else {
                    feedList
                        .animatesLoading(vm.loading)
                }
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .guideHost("community")
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(item: $navTarget) { t in
                switch t {
                case .school(let id, let via): SchoolLoaderView(schoolId: id, openVia: via)
                case .user(let uid): PublicProfileView(uid: uid)
                }
            }
        }
        .task {
            if vm.tab != .ranking { await vm.load(initial: vm.posts.isEmpty) }
        }
        // Frescura: recarga silenciosa al volver la app a primer plano
        // (patrón ON_RESUME de Android).
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await vm.refreshSilent() } }
        }
        .sheet(item: $commentsPost) { post in
            FeedCommentsSheet(
                post: post,
                loadComments: { await vm.loadComments($0) },
                addComment: { await vm.addComment($0, $1, $2) },
                deleteComment: { await vm.deleteComment($0, $1) },
                toggleCommentLike: { await vm.toggleCommentLike($0, $1) },
                onOpenUser: { uid in
                    commentsPost = nil
                    navTarget = .user(uid)
                })
        }
        // Hoja de denuncia de un post ajeno (target FEED_POST; mismo endpoint
        // /api/reports, 409 idempotente lo traga KtorModerationApi).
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
        .sheet(isPresented: $showSearchUsers) { SearchUsersView() }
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
    }

    private var header: some View {
        HStack {
            Text("Feed")
                .font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.ink)
            Spacer()
            GuideHelpButton(topicKey: "community")
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
    }

    /// Pestañas como celdas planas — mismo estilo "mochila" de las celdas de
    /// estadísticas del perfil (bloque con borde fino, radio 8, activa con
    /// borde interior terra), en vez del subrayado de antes.
    private var tabsRow: some View {
        HStack(spacing: 8) {
            feedCardTab(L("Explorar"), selected: vm.tab == .all) { vm.selectTab(.all) }
            feedCardTab(L("Siguiendo"), selected: vm.tab == .following) { vm.selectTab(.following) }
            feedCardTab(L("Mías"), selected: vm.tab == .mine) { vm.selectTab(.mine) }
            Button { vm.selectTab(.ranking) } label: {
                Image(systemName: "trophy")
                    .font(.system(size: 16))
                    .foregroundStyle(vm.tab == .ranking ? Cumbre.terra : Cumbre.ink)
                    .frame(maxWidth: .infinity)
                    .frame(height: 40)
                    .background(Cumbre.paper)
                    .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius).stroke(
                        vm.tab == .ranking ? Cumbre.terra : Cumbre.rule,
                        lineWidth: vm.tab == .ranking ? 1.5 : 0.5))
                    .clipShape(RoundedRectangle(cornerRadius: Cumbre.pillRadius))
            }
            .buttonStyle(.plain)
            .guideTarget("community.ranking")
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .guideTarget("community.tabs")
    }

    private func feedCardTab(_ label: String, selected: Bool,
                             action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(selected ? Cumbre.terra : Cumbre.ink)
                .frame(maxWidth: .infinity)
                .frame(height: 40)
                .background(Cumbre.paper)
                .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius).stroke(
                    selected ? Cumbre.terra : Cumbre.rule,
                    lineWidth: selected ? 1.5 : 0.5))
                .clipShape(RoundedRectangle(cornerRadius: Cumbre.pillRadius))
        }
        .buttonStyle(.plain)
    }

    /// Fila "Mostrar:" — mismo estilo "mochila" que las pestañas de arriba
    /// (celda plana, borde fino, activa con borde interior terra).
    private var filterRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Text("Mostrar:").font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                filterPill(L("Todo"), selected: vm.filter == .all) { vm.selectFilter(.all) }
                filterPill(L("Ascensos"), selected: vm.filter == .sends) { vm.selectFilter(.sends) }
                filterPill(L("Piedras nuevas"), selected: vm.filter == .newBlocks) { vm.selectFilter(.newBlocks) }
            }
            .padding(.horizontal, 16).padding(.vertical, 8)
        }
    }

    private func filterPill(_ label: String, selected: Bool,
                            action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(Cumbre.mono(11, .bold)).tracking(0.4)
                .foregroundStyle(selected ? Cumbre.terra : Cumbre.ink)
                .padding(.horizontal, 12).padding(.vertical, 8)
                .background(Cumbre.paper)
                .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius).stroke(
                    selected ? Cumbre.terra : Cumbre.rule,
                    lineWidth: selected ? 1.5 : 0.5))
                .clipShape(RoundedRectangle(cornerRadius: Cumbre.pillRadius))
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder private var feedList: some View {
        // Lo denunciado desaparece al instante para quien denuncia (Apple 1.2)
        // y el filtro "Mostrar:" solo OCULTA en cliente.
        let visible = vm.posts
            .filter { !moderation.hiddenIds.contains("FEED_POST:\($0.id)") }
            .filter { feedMatchesFilter($0, vm.filter) }
        if vm.loading {
            SkeletonList(count: 3, dividers: false) { SkeletonFeedCard() }
            Spacer(minLength: 0)
        } else if vm.failed {
            // Sin conexión / error sin contenido previo: estado estándar.
            Spacer()
            VStack(spacing: 10) {
                Image(systemName: "icloud.slash")
                    .font(.system(size: 34)).foregroundStyle(Cumbre.ink3)
                Text("Sin conexión.\nEl feed necesita internet.")
                    .font(.system(size: 14)).foregroundStyle(Cumbre.ink3)
                    .multilineTextAlignment(.center)
                Button("REINTENTAR") { Task { await vm.refreshSilent() } }
                    .font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.terra)
                    .buttonStyle(.plain)
                    .padding(.top, 4)
            }
            Spacer()
        } else if vm.posts.isEmpty {
            ScrollView {
                VStack(spacing: 16) {
                    Text(emptyText)
                        .font(.system(size: 14)).foregroundStyle(Cumbre.ink3)
                        .multilineTextAlignment(.center)
                    if vm.tab == .following {
                        Button("BUSCAR USUARIOS") { showSearchUsers = true }
                            .font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.terra)
                            .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 32).padding(.vertical, 80)
                .frame(maxWidth: .infinity)
            }
            .refreshable { await Task { await vm.refreshSilent() }.value }
        } else {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 12) {
                        Color.clear.frame(height: 0).id("feedTop")
                        if visible.isEmpty {
                            Text("No hay publicaciones con este filtro.")
                                .font(.system(size: 14)).foregroundStyle(Cumbre.ink3)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 40)
                        }
                        ForEach(visible, id: \.id) { post in
                            FeedPostCard(
                                post: post,
                                onOpenSchool: { id, lineId, lineName, blockId in
                                    // Prioridad: lineId (único, sin ambigüedad) >
                                    // blockId (único) > lineName (busca por texto
                                    // en TODA la escuela — con nombres autonumerados
                                    // tipo "4" puede coincidir con la vía de OTRA
                                    // piedra distinta y abrir la equivocada; pasó de
                                    // verdad, Rodrigo, 2026-08-18: se descartaba
                                    // lineId aquí mismo con "_" pese a tenerlo).
                                    navTarget = .school(id, lineId ?? blockId ?? lineName)
                                },
                                onOpenUser: { navTarget = .user($0) },
                                onToggleLike: { vm.toggleLike(post) },
                                onOpenComments: { commentsPost = post },
                                onDelete: { deleteCandidate = post },
                                onReport: post.mine ? nil : { reportPost = post })
                                .guideTarget("community.post", when: post.id == visible.first?.id)
                        }
                        if !vm.endReached {
                            // Sentinel: al aparecer (final de la lista) pide otra página.
                            ProgressView()
                                .frame(maxWidth: .infinity)
                                .padding(16)
                                .onAppear { Task { await vm.loadMore() } }
                        }
                    }
                    .padding(.horizontal, 12).padding(.vertical, 12)
                }
                .refreshable { await Task { await vm.refreshSilent() }.value }
                .onChange(of: scrollToTopSignal) { _, _ in
                    withAnimation { proxy.scrollTo("feedTop", anchor: .top) }
                }
            }
        }
    }

    private var emptyText: String {
        switch vm.tab {
        case .following:
            return L("Aún no sigues a nadie.\nSigue a otros escaladores para ver su actividad aquí.")
        case .mine:
            return L("Aún no has publicado ningún ascenso.")
        default:
            return L("Todavía no hay actividad.\nMarca un ascenso como hecho y estrena el feed.")
        }
    }
}
