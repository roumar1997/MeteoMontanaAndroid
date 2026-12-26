import Shared
import SwiftUI

/// Qué líneas de la piedra están hechas o son proyecto. Lo del móvil vale sin conexión; con red se pone al día con el servidor.
@MainActor
final class StoneJournal: ObservableObject {
    @Published private(set) var done: Set<String> = []
    @Published private(set) var projects: Set<String> = []

    private var container: IosDependencyContainer { AppDependencies.shared.container }

    /// `server`: el diario recién bajado, o nil si no se ha podido.
    func load(_ block: Block, server: [JournalSession]?) async {
        let pendingDone = (try? await container.pendingJournalKeysByStatus(status: "DONE")) ?? []
        let pendingProjects = (try? await container.pendingJournalKeysByStatus(status: "PROJECT")) ?? []
        let pendingDeletes = (try? await container.pendingJournalDeleteKeys()) ?? []
        if let server {
            // Lo quitado sin red ya no cuenta, aunque el servidor todavía lo tenga. Lo apuntado después está en la cola y sí.
            let kept = JournalEntries.shared.withoutDeleted(journal: server, pendingDeletes: pendingDeletes)
            func keys(_ entries: [JournalSession]) -> Set<String> {
                Set(entries.filter { $0.schoolId != nil }.map { JournalKeysKt.journalViaKey(schoolId: $0.schoolId, lineId: $0.lineId, viaName: $0.blockName) })
            }
            JournalDoneStore.shared.sync(server: keys(kept.filter { $0.status != "PROJECT" }), pending: pendingDone)
            JournalProjectStore.shared.sync(server: keys(kept.filter { $0.status == "PROJECT" }), pending: pendingProjects)
        }
        let ticked = StoneDiary.shared.matchedLineIds(block: block, keys: JournalDoneStore.shared.current().union(pendingDone))
        done = ticked
        projects = StoneDiary.shared.matchedLineIds(block: block, keys: JournalProjectStore.shared.current().union(pendingProjects)).subtracting(ticked)
    }
}
