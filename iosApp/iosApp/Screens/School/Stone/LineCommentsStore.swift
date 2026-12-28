import SwiftUI
import Shared

// Comentarios de la comunidad en piedras/muros y vías.
// Espejo de LineCommentsSection.kt de Android: un fetch por piedra (el store
// trae TODOS los comentarios del bloque) y cada hilo filtra los suyos.

@MainActor
final class LineCommentsStore: ObservableObject {
    // Modelo de DOMINIO (LineComment), no el DTO de red — espejo de Android.
    @Published var comments: [LineComment] = []
    private var loadedBlockId: String?

    // Regla DI (ARCHITECTURE §2): por los use cases del container, nunca la API.
    private var container: IosDependencyContainer { AppDependencies.shared.container }

    func load(blockId: String) async {
        guard loadedBlockId != blockId else { return }
        loadedBlockId = blockId
        // La carga es pasiva (no una acción del usuario): si falla, no
        // molestamos con banner; el hilo sale vacío y se reintenta al reabrir.
        if let list = try? await container.getLineComments.invoke(blockId: blockId) {
            comments = list
        } else {
            loadedBlockId = nil
        }
    }

    /// true si el comentario ha llegado.
    func add(blockId: String, lineId: String?, text: String) async -> Bool {
        guard let created = await reporting(L("fl_comment_failed"), {
            try await container.addLineComment.invoke(blockId: blockId, lineId: lineId, text: text)
        }) else { return false }
        comments.append(created)
        return true
    }

    /// Al momento; si no llega al servidor, vuelve a como estaba.
    func vote(commentId: String, value: Int) async {
        guard let before = comments.first(where: { $0.id == commentId }) else { return }
        show(commentId) { $0.tapped(value: Int32(value)) }
        let mine = await reporting(L("No se pudo registrar el voto"), {
            try await container.voteLineComment.invoke(commentId: commentId, value: Int32(value))
        })
        show(commentId) { $0.voted(vote: mine?.int32Value ?? before.myVote) }
    }

    private func show(_ id: String, _ edit: (LineComment) -> LineComment) { comments = comments.map { $0.id == id ? edit($0) : $0 } }

    func delete(commentId: String) async {
        guard await reporting(L("No se pudo borrar el comentario"), {
            try await container.deleteLineComment.invoke(commentId: commentId)
        }) != nil else { return }
        comments.removeAll { $0.id == commentId }
    }
}
