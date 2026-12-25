import Shared
import SwiftUI

/// Lo que se abre encima al tocar un botón de una publicación.
enum FeedAsk: Identifiable {
    case comments(FeedPost), share(FeedPost), delete(FeedPost), report(FeedPost)

    var id: String {
        switch self {
        case .comments(let p): return "comments_\(p.id)"
        case .share(let p): return "share_\(p.id)"
        case .delete(let p): return "delete_\(p.id)"
        case .report(let p): return "report_\(p.id)"
        }
    }
}

/// A dónde se sale desde una publicación.
enum FeedNav: Hashable {
    /// La piedra se busca por su línea o por su id; por el nombre, solo si no hay otra cosa (dos líneas pueden llamarse igual).
    case school(String, String?)
    case user(String)

    init?(_ post: FeedPost) {
        guard let school = post.schoolId else { return nil }
        self = .school(school, post.lineId ?? post.blockId ?? post.lineName)
    }

    @ViewBuilder var screen: some View {
        switch self {
        case .school(let id, let via): SchoolDetailLoaderView(schoolId: id, openVia: via)
        case .user(let uid): PublicProfileView(uid: uid)
        }
    }
}

private struct FeedSheets: ViewModifier {
    @Binding var ask: FeedAsk?
    let onOpenUser: (String) -> Void
    /// Hay uno más (o uno menos) en los comentarios de esa publicación.
    let onCommentCount: (Int64, Int32) -> Void
    let onDelete: (FeedPost) async -> Bool

    func body(content: Content) -> some View {
        content.fullScreenCover(item: Binding(get: { ask.flatMap { if case .share(let p) = $0 { return p } else { return nil } } }, set: { if $0 == nil { ask = nil } })) { FeedSharePage(post: $0) }
        .sheet(item: Binding(get: { ask.flatMap { if case .share = $0 { return nil } else { return $0 } } }, set: { ask = $0 })) { ask in
            switch ask {
            case .comments(let post):
                FeedCommentsSheet(post: post, onOpenUser: { uid in
                    self.ask = nil
                    // La hoja tiene que haberse ido antes de entrar en otra pantalla.
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { onOpenUser(uid) }
                }, onCount: { onCommentCount(post.id, $0) })
            case .delete(let post):
                ConfirmSheet(title: L("fd_delete_title"), text: L(post.isAscent ? "fd_delete_text" : "fd_delete_auto_text"), confirm: L("common_delete")) {
                    Task { if await onDelete(post) { ErrorPresenter.shared.show(L("fd_deleted"), error: false) } }
                }
            case .report(let post):
                ReportSheet(title: L("feed_report_post"), authorLabel: post.author.shownName) { reason, alsoBlock, details in
                    await ModerationStore.shared.report(targetType: "FEED_POST", targetId: String(post.id), reason: reason, details: details,
                                                        alsoBlockUid: alsoBlock ? post.author.uid : nil)
                }
            case .share: EmptyView()
            }
        }
    }
}

extension View {
    /// Comentarios, borrar y denunciar una publicación.
    func feedSheets(_ ask: Binding<FeedAsk?>, onOpenUser: @escaping (String) -> Void, onCommentCount: @escaping (Int64, Int32) -> Void,
                    onDelete: @escaping (FeedPost) async -> Bool) -> some View {
        modifier(FeedSheets(ask: ask, onOpenUser: onOpenUser, onCommentCount: onCommentCount, onDelete: onDelete))
    }
}

extension FeedPostEvents {
    /// Lo de siempre: entrar en la piedra o en el perfil, y abrir la hoja que toque.
    init(ask: Binding<FeedAsk?>, nav: Binding<FeedNav?>, onLike: @escaping (FeedPost) -> Void) {
        self.init(onOpenStone: { nav.wrappedValue = FeedNav($0) }, onOpenUser: { nav.wrappedValue = .user($0) }, onLike: onLike, onAsk: { ask.wrappedValue = $0 })
    }
}
