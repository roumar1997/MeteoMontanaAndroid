import Foundation

/// Lo que recuerda el interruptor "Compartir en Comunidad" entre una hoja y la
/// siguiente. Sustituye al ajuste antiguo Preguntar/Siempre/Nunca: quien tenía
/// "Siempre" sigue empezando con el interruptor encendido; el resto, apagado.
enum FeedSharePref {
    private static let key = "feed_share_default"
    private static let legacyKey = "feed_publish_mode"

    static var enabled: Bool {
        get {
            if let saved = UserDefaults.standard.object(forKey: key) as? Bool { return saved }
            return UserDefaults.standard.string(forKey: legacyKey) == "always"
        }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }
}
