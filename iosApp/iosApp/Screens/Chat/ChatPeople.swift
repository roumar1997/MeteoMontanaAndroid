import SwiftUI
import Shared

/// A quién se abre desde un chat.
struct PersonTarget: Identifiable, Hashable {
    let uid: String
    let name: String
    var id: String { uid }
}

/// La gente de los chats. Quién escribe cada mensaje lo dice la parte común (`ChatDirectory`).
enum ChatPeople {
    static func name(_ p: PublicProfile) -> String { ChatDirectory.companion.nameOf(p: p) }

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

/// Los chats silenciados: no avisan ni cuentan como «sin leer». Se guardan en el móvil y en el servidor, que es quien no manda
/// el aviso con la app cerrada; cómo se ponen de acuerdo está en la parte común (`ChatMutes`).
enum MutedChats {
    private static var mutes: ChatMutes { AppDependencies.shared.container.chatMutes }

    static func contains(_ id: String) -> Bool { mutes.isMuted(convId: id) }

    static func set(_ id: String, _ muted: Bool) { mutes.set(convId: id, muted: muted) }

    /// Sube lo que se cambió sin conexión y trae lo cambiado en otro móvil. Si no hay conexión, se reintenta la próxima vez.
    static func sync() async { try? await mutes.sync() }
}

/// En claro y en oscuro.
private let personColors: [(light: UInt32, dark: UInt32)] = [
    (0xC2410C, 0xF0A27A), (0x2F7D6B, 0x7CC9B6), (0x3D67B8, 0x8FB2F2), (0x8A4FA8, 0xCFA0E6), (0x96700F, 0xE0BC5E)
]

private func personIndex(_ uid: String) -> Int {
    let hash = uid.utf16.reduce(Int32(0)) { $0 &* 31 &+ Int32($1) }
    let n = Int32(personColors.count)
    return Int((hash % n + n) % n)
}

/// Un color por persona, siempre el mismo (y el mismo que en Android), para distinguir quién habla en un grupo.
func personColor(_ uid: String) -> Color {
    let pair = personColors[personIndex(uid)]
    return Cumbre.dyn(pair.light, pair.dark)
}

/// El fondo de su inicial: el mismo en claro y en oscuro, que la letra es blanca.
func personFill(_ uid: String) -> Color {
    let light = personColors[personIndex(uid)].light
    return Cumbre.dyn(light, light)
}
