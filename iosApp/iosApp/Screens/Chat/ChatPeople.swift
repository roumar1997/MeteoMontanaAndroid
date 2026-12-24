import SwiftUI
import Shared

/// A quién se abre desde un chat.
struct PersonTarget: Identifiable, Hashable {
    let uid: String
    let name: String
    var id: String { uid }
}

/// Pone nombre y foto a los uid de un chat. Cada persona se pide una vez; si falla, se reintenta con el siguiente mensaje.
@MainActor
final class ChatPeople {
    private var known: [String: ChatPerson] = [:]

    func resolve(_ uids: [String]) async -> [String: ChatPerson] {
        for uid in Set(uids) where !uid.isEmpty && known[uid] == nil {
            guard let p = try? await AppDependencies.shared.container.getPublicProfile.invoke(uid: uid) else { continue }
            known[uid] = ChatPerson(name: Self.name(p), photoUrl: p.photoUrl)
        }
        return known
    }

    static func name(_ p: PublicProfile) -> String {
        p.username?.nilIfBlank.map { "@\($0)" } ?? p.displayName?.nilIfBlank ?? String(p.uid.prefix(6))
    }

    /// Seguidores y seguidos, sin repetir: a quién se puede escribir o meter en un grupo.
    static func contacts() async throws -> [PublicProfile] {
        guard let me = AppDependencies.shared.authBridge.currentUid() else { return [] }
        let c = AppDependencies.shared.container
        let followers = try await c.getFollowers.invoke(uid: me)
        let following = try await c.getFollowing.invoke(uid: me)
        var seen = Set<String>()
        return (followers + following).filter { seen.insert($0.uid).inserted }
            .sorted { ($0.username ?? $0.displayName ?? "").lowercased() < ($1.username ?? $1.displayName ?? "").lowercased() }
    }
}

/// Los chats silenciados en este móvil: no avisan ni cuentan como «sin leer».
enum MutedChats {
    private static let key = "muted_conv_ids"
    private static var all: Set<String> { Set(UserDefaults.standard.stringArray(forKey: key) ?? []) }

    static func contains(_ id: String) -> Bool { all.contains(id) }

    static func set(_ id: String, _ muted: Bool) {
        var ids = all
        if muted { ids.insert(id) } else { ids.remove(id) }
        UserDefaults.standard.set(Array(ids), forKey: key)
    }
}

private let personColors: [Color] = [
    Cumbre.dyn(0xC2410C, 0xF0A27A), Cumbre.dyn(0x2F7D6B, 0x7CC9B6), Cumbre.dyn(0x3D67B8, 0x8FB2F2), Cumbre.dyn(0x8A4FA8, 0xCFA0E6), Cumbre.dyn(0x96700F, 0xE0BC5E)
]

/// Un color por persona, siempre el mismo (y el mismo que en Android), para distinguir quién habla en un grupo.
func personColor(_ uid: String) -> Color {
    let hash = uid.utf16.reduce(Int32(0)) { $0 &* 31 &+ Int32($1) }
    let n = Int32(personColors.count)
    return personColors[Int((hash % n + n) % n)]
}
