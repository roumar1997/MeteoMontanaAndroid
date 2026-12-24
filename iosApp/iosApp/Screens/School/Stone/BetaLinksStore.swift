import SwiftUI
import Shared

// Enlaces de la comunidad a vídeos de beta (Instagram/YouTube) en piedras/
// muros y vías, con categoría opcional de altura — Álvaro, 2026-09-15: "que
// se pueda poner igual que se vota, viendo la piedra, sin tener que
// editarlo... que se pueda tener varios diferentes, beta personas +1.70 y
// personas -1.70". Directo, sin revisión de admin — mismo patrón que
// LineCommentsView.swift: un fetch por piedra, cada hilo filtra los suyos.

@MainActor
final class BetaLinksStore: ObservableObject {
    @Published var links: [BetaLink] = []
    private var loadedBlockId: String?

    // Regla DI (ARCHITECTURE §2): por los use cases del container, nunca la API.
    private var container: IosDependencyContainer { AppDependencies.shared.container }

    func load(blockId: String) async {
        guard loadedBlockId != blockId else { return }
        loadedBlockId = blockId
        // Carga pasiva: si falla, el hilo sale vacío y se reintenta al reabrir.
        if let list = try? await container.getBetaLinks.invoke(blockId: blockId, lineId: nil) {
            links = list
        } else {
            loadedBlockId = nil
        }
    }

    /// true si el vídeo se ha guardado.
    func add(blockId: String, lineId: String?, url: String, heightCategory: String?, authorName: String?) async -> Bool {
        guard let created = await reporting(L("fl_video_failed"), {
            try await container.addBetaLink.invoke(blockId: blockId, lineId: lineId, url: url, heightCategory: heightCategory, authorName: authorName)
        }) else { return false }
        links.append(created)
        return true
    }

    func delete(linkId: String) async {
        guard await reporting(L("No se pudo borrar el enlace"), {
            try await container.deleteBetaLink.invoke(linkId: linkId)
        }) != nil else { return }
        links.removeAll { $0.id == linkId }
    }
}
