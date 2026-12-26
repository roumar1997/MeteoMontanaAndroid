import Foundation
import Shared

/// Caché LOCAL del perfil privado y del diario, para poder ver el perfil
/// SIN conexión (espejo del ProfileCache de Android). Se guarda cada vez que el
/// perfil carga online; offline se reconstruye desde aquí. Persiste en
/// UserDefaults como JSON (los modelos Kotlin no son Codable → snapshots propios).
final class ProfileCache {
    static let shared = ProfileCache()
    private let key = "profile_cache_snapshot"
    private init() {}

    /// Quién soy y a quién sigo. El diario guardado se conserva si es de la misma cuenta.
    func save(profile: PrivateProfile, followers: Int64?, following: Int64?) {
        let before = snapshot()
        let mine = before?.profile.uid == profile.uid
        store(Snapshot(profile: ProfileSnap(profile), entries: mine ? before?.entries ?? [] : [],
                       followers: followers ?? (mine ? before?.followers : nil), following: following ?? (mine ? before?.following : nil),
                       journalOf: mine ? before?.journalOf : nil))
    }

    /// El diario tal como lo manda el servidor. Sin perfil guardado de esa cuenta no se guarda: no se sabría de quién es.
    func save(entries: [JournalSession], uid: String) {
        guard let before = snapshot(), before.profile.uid == uid else { return }
        store(Snapshot(profile: before.profile, entries: entries.map { EntrySnap($0) }, followers: before.followers, following: before.following, journalOf: uid))
    }

    /// nil = el diario de esa cuenta no se ha llegado a guardar nunca.
    func entries(uid: String) -> [JournalSession]? {
        guard let snap = snapshot(), snap.profile.uid == uid, snap.journalOf == uid || !snap.entries.isEmpty else { return nil }
        return snap.entries.map { $0.toModel() }
    }

    /// Última copia cacheada reconstruida como modelos Kotlin, o nil si nunca cargó online.
    func load() -> Cached? {
        snapshot().map { Cached(profile: $0.profile.toModel(), followers: $0.followers, following: $0.following) }
    }

    private func snapshot() -> Snapshot? {
        UserDefaults.standard.data(forKey: key).flatMap { try? JSONDecoder().decode(Snapshot.self, from: $0) }
    }

    private func store(_ snap: Snapshot) {
        if let data = try? JSONEncoder().encode(snap) { UserDefaults.standard.set(data, forKey: key) }
    }

    struct Cached {
        let profile: PrivateProfile
        /// nil = nunca se supieron: se enseña «—», no un cero.
        let followers: Int64?
        let following: Int64?
    }

    // MARK: - Snapshots Codable

    private struct Snapshot: Codable {
        let profile: ProfileSnap
        let entries: [EntrySnap]
        let followers: Int64?
        let following: Int64?
        /// De quién es el diario guardado (un diario vacío también vale); las copias antiguas no lo traen.
        let journalOf: String?
    }

    private struct ProfileSnap: Codable {
        let uid: String
        let email: String?, username: String?, displayName: String?
        let photoUrl: String?, bio: String?, topGrade: String?
        let isPublic: Bool, isAdmin: Bool, isPremium: Bool
        init(_ p: PrivateProfile) {
            uid = p.uid; email = p.email; username = p.username; displayName = p.displayName
            photoUrl = p.photoUrl; bio = p.bio; topGrade = p.topGrade
            isPublic = p.isPublic; isAdmin = p.isAdmin; isPremium = p.isPremium
            gender = p.gender
            gearJson = p.gearJson
        }
        var gender: String?
        var gearJson: String?
        func toModel() -> PrivateProfile {
            PrivateProfile(uid: uid, email: email, username: username, displayName: displayName,
                           photoUrl: photoUrl, bio: bio, topGrade: topGrade,
                           isPublic: isPublic, isAdmin: isAdmin, isPremium: isPremium,
                           gender: gender, gearJson: gearJson)
        }
    }

    private struct EntrySnap: Codable {
        let id: String, schoolId: String?, schoolName: String?, sector: String?
        let blockName: String, grade: String?, notes: String?, date: String, createdAt: String
        let discipline: String
        let status: String
        // Opcionales: las copias guardadas con versiones anteriores no los traen.
        let lineId: String?, onsight: Bool?, flash: Bool?, attempts: Int?, projectSince: String?
        init(_ e: JournalSession) {
            lineId = e.lineId; onsight = e.aVista; flash = e.alFlash; attempts = e.attempts?.intValue
            projectSince = e.projectSince
            id = e.id; schoolId = e.schoolId; schoolName = e.schoolName; sector = e.sector
            blockName = e.blockName; grade = e.grade; notes = e.notes; date = e.date; createdAt = e.createdAt
            discipline = e.discipline
            status = e.status
        }
        func toModel() -> JournalSession {
            JournalSession(id: id, schoolId: schoolId, schoolName: schoolName, sector: sector,
                           blockName: blockName, grade: grade, notes: notes, date: date, createdAt: createdAt,
                           discipline: discipline, lineId: lineId, status: status,
                           aVista: onsight ?? false, alFlash: flash ?? false, attempts: attempts.map { KotlinInt(int: Int32($0)) },
                           projectSince: projectSince)
        }
    }
}
