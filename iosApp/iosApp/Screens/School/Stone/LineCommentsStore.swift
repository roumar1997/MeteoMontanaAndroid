import SwiftUI
import Shared

// Comentarios de la comunidad (con votos ▲/▼) en piedras/muros y vías.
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

    func vote(commentId: String, value: Int) async {
        guard let myVote = await reporting(L("No se pudo registrar el voto"), {
            try await container.voteLineComment.invoke(commentId: commentId, value: Int32(value))
        }) else { return }
        comments = comments.map { c in
            guard c.id == commentId else { return c }
            let old = Int(c.myVote)
            let neu = Int(truncating: myVote)
            return LineComment(
                id: c.id, blockId: c.blockId, lineId: c.lineId, author: c.author,
                uid: c.uid, createdAt: c.createdAt, text: c.text,
                upvotesCount: c.upvotesCount + Int32((neu == 1 ? 1 : 0) - (old == 1 ? 1 : 0)),
                downvotesCount: c.downvotesCount + Int32((neu == -1 ? 1 : 0) - (old == -1 ? 1 : 0)),
                myVote: Int32(neu))
        }
    }

    func delete(commentId: String) async {
        guard await reporting(L("No se pudo borrar el comentario"), {
            try await container.deleteLineComment.invoke(commentId: commentId)
        }) != nil else { return }
        comments.removeAll { $0.id == commentId }
    }
}
