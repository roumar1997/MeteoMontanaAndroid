import SwiftUI
import Shared

/// Trae el diario de una persona (o el mío) una vez; las pantallas filtran y cuentan con lo que hay aquí. El cálculo vive
/// en `ProfileJournalState` (shared). Gemelo de `ProfileJournalViewModel` (Android).
@MainActor
final class ProfileJournalModel: ObservableObject {
    @Published private(set) var state = ProfileJournalState.companion.EMPTY
    /// Ya se sabe de qué piedra y sector es cada cosa (o que no se puede saber).
    @Published private(set) var infoReady = false
    private(set) var uid: String?
    private var started = false
    private var synced = Set<String>()
    private let c = AppDependencies.shared.container

    /// `uid` nil = el mío. Volver a llamarlo refresca sin vaciar lo que se ve.
    func load(uid: String?) async {
        if started && uid != self.uid { state = ProfileJournalState.companion.EMPTY; infoReady = false }
        started = true
        self.uid = uid
        async let places: Void = loadPlaces()
        async let rarity: Void = loadRarity()
        await loadEntries(uid)
        _ = await (places, rarity)
    }

    func loadIfNeeded(uid: String?) async { if !started || uid != self.uid { await load(uid: uid) } }

    private func loadEntries(_ uid: String?) async {
        guard let logged = await logged(uid) else {
            if uid == self.uid { state = state.missed() }
            return
        }
        guard uid == self.uid else { return }
        state = state.received(kept: logged, today: todayIso())
        await shareAchievements()
        if let info = try? await c.getJournalViaInfo.invoke(entries: state.entries), uid == self.uid { state = state.described(info: info) }
        infoReady = true
    }

    /// Con las repeticiones y sin lo que se borró sin conexión. Lo mío, sin red, sale de la última copia.
    private func logged(_ uid: String?) async -> [JournalSession]? {
        if let uid { return try? await c.getUserJournal.invoke(uid: uid) }
        let me = AppDependencies.shared.authBridge.currentUid()
        let fresh = try? await c.getMyJournal.invoke()
        if let fresh, let me { ProfileCache.shared.save(entries: fresh, uid: me) }
        guard let list = fresh ?? me.flatMap({ ProfileCache.shared.entries(uid: $0) }) else { return nil }
        let keys = (try? await c.pendingJournalDeleteKeys()) ?? []
        let ids = (try? await c.pendingJournalDeleteIds()) ?? []
        return Diary.shared.kept(entries: list.filter { !ids.contains($0.id) }, pendingDeletes: keys)
    }

    /// Primero las guardadas y luego las de ahora con su nota. Sin red el mapa sigue sirviendo.
    private func loadPlaces() async {
        guard state.places.schools.isEmpty else { return }
        await ScoredSchoolsSource.load { places in state = state.placed(places: places, today: todayIso()) }
        guard !state.places.schools.isEmpty else { return }
        await shareAchievements()
    }

    private func loadRarity() async {
        if state.rarity == nil, let rarity = try? await c.getAchievementRarity.invoke() { state = state.rated(rarity: rarity) }
    }

    /// Los míos se apuntan en el servidor cuando cambian; si falla, se repite la próxima vez que se abra el perfil.
    private func shareAchievements() async {
        guard uid == nil, !state.entries.isEmpty, !state.places.schools.isEmpty else { return }
        let mine = state.achievements.filter { $0.unlocked }
        let ids = Set(mine.map { $0.id })
        guard ids != synced else { return }
        if (try? await c.syncMyAchievements.invoke(achievements: mine)) != nil { synced = ids }
    }

    // MARK: Cambiar lo mío

    /// Sin red queda en la cola y no vuelve a salir; el fallo se devuelve solo si tampoco se ha podido apuntar.
    func delete(_ e: JournalSession) async -> Bool {
        do {
            try await c.deleteJournalEntry.invoke(id: e.id)
        } catch {
            guard (try? await c.enqueueJournalDeleteById(id: e.id)) != nil else { return false }
        }
        state = state.received(kept: state.logged.filter { $0.id != e.id }, today: todayIso())
        await loadEntries(uid)
        return true
    }

    func edit(_ e: JournalSession, date: String, style: StyleAttempts) async -> Bool {
        guard (try? await c.editAscent.invoke(entry: e, date: date, style: style)) != nil else { return false }
        await loadEntries(uid)
        return true
    }
}
