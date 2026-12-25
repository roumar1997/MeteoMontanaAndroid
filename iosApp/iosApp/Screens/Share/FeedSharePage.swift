import Shared
import SwiftUI

/// Compartir una publicación: la misma imagen que desde la piedra, con el nombre de quien la ha hecho si su perfil es público.
/// Gemela de `FeedSharePage.kt`.
struct FeedSharePage: View {
    let post: FeedPost
    @Environment(\.dismiss) private var dismiss
    @State private var item: StoneToShare?
    @State private var problem: String?

    var body: some View {
        if let item { StoneSharePage(item) { dismiss() } } else {
            FullPage(L("fl_share_title"), onClose: { dismiss() }) {
                if let problem { PageNote(problem).padding(.top, 40) } else { ProgressView().padding(60) }
            }
            .task { await prepare() }
        }
    }

    private func prepare() async {
        guard let school = post.schoolId else { problem = L("fd_share_gone"); return }
        guard let blocks = try? await AppDependencies.shared.container.getBlocks.invoke(schoolId: school) else { problem = L("fd_share_failed"); return }
        guard let block = blocks.first(where: { $0.id == post.blockId }) else { problem = L("fd_share_gone"); return }
        let sector = blocks.first { $0.id == block.sectorBlockId }?.name.trimmingCharacters(in: .whitespaces)
        item = StoneToShare(block: block, line: block.lines.first { $0.id == post.lineId }, school: post.schoolName ?? "", sector: sector, sender: sender)
    }

    /// De una piedra o una vía nueva, nadie: no la ha hecho quien la propone.
    private var sender: ShareSender {
        if post.mine { return .me(lines: post.isAscent ? Set([post.lineId].compactMap { $0 }) : []) }
        guard post.isAscent, post.author.isPublic else { return .other(nil) }
        // Con @, como en la mía: así se la puede buscar en la app.
        let name = post.author.username?.nilIfBlank.map { "@\($0)" } ?? post.author.shownName
        return .other(name.map { SharePerson(name: $0, photo: post.author.photoUrl, uid: post.author.uid) })
    }
}
