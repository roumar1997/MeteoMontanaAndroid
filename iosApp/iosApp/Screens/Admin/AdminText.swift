import Foundation
import Shared
import SwiftUI

// Fechas, cantidades y nombres del panel, dichos como se dicen.

/// La fecha que manda el servidor: sin zona es hora universal; un día suelto es el de aquí.
func adminDate(_ iso: String?) -> Date? {
    guard let iso, iso.count >= 10 else { return nil }
    let f = DateFormatter()
    f.calendar = Calendar(identifier: .gregorian)
    f.locale = Locale(identifier: "en_US_POSIX")
    f.timeZone = TimeZone(identifier: "UTC")
    if iso.count < 16 { f.timeZone = .current; f.dateFormat = "yyyy-MM-dd"; return f.date(from: String(iso.prefix(10))) }
    f.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
    let clean = iso.split(whereSeparator: { $0 == "." || $0 == "Z" || $0 == "+" }).first.map(String.init) ?? iso
    return f.date(from: clean.count == 16 ? clean + ":00" : clean)
}

/// «ahora mismo», «hace 2 h», «ayer», «hace 3 días», «el 12 de octubre».
func adminAgo(_ iso: String?, now: Date = Date()) -> String {
    guard let date = adminDate(iso) else { return "" }
    let seconds = now.timeIntervalSince(date)
    if seconds < 60 { return "ahora mismo" }
    if seconds < 3600 { return "hace \(Int(seconds / 60)) min" }
    if seconds < 86400 { return "hace \(Int(seconds / 3600)) h" }
    let calendar = Calendar.current
    let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: date), to: calendar.startOfDay(for: now)).day ?? 0
    if days <= 1 { return "ayer" }
    if days < 30 { return "hace \(days) días" }
    return "el " + adminDay(date, year: !calendar.isDate(date, equalTo: now, toGranularity: .year))
}

/// «12 de octubre»; con `year`, «12 de octubre de 2025».
func adminDay(_ date: Date, year: Bool = false) -> String { adminFormat(date, year ? "d 'de' MMMM 'de' yyyy" : "d 'de' MMMM") }

func adminFormat(_ date: Date, _ format: String) -> String {
    let f = DateFormatter()
    f.locale = Locale(identifier: "es_ES")
    f.dateFormat = format
    return f.string(from: date)
}

/// «1 persona», «8 personas».
func adminCount(_ n: Int, _ one: String, _ many: String) -> String { "\(n) \(n == 1 ? one : many)" }

/// Trozos separados por un punto; los vacíos no cuentan.
func adminJoin(_ parts: String?...) -> String { parts.compactMap { $0?.nilIfBlank }.joined(separator: " · ") }

/// «la-pedriza» → «La Pedriza», hasta que llega el nombre de verdad.
func adminSlug(_ id: String) -> String { id.replacingOccurrences(of: "-", with: " ").capitalized }

/// Quién es cada uno: el servidor manda identificadores en denuncias, actividad y rocódromos.
@MainActor
final class AdminPeople: ObservableObject {
    static let shared = AdminPeople()
    @Published private(set) var byUid: [String: AdminUserRow] = [:]
    private var readAt: Date?

    /// Vale durante 5 minutos: lo piden varias pantallas seguidas.
    func load() async {
        if let readAt, Date().timeIntervalSince(readAt) < 300 { return }
        await Task {
            guard let rows = try? await AppDependencies.shared.container.getAdminUsers.invoke() else { return }
            self.set(rows)
        }.value
    }

    func set(_ rows: [AdminUserRow]) {
        byUid = Dictionary(rows.map { ($0.uid, $0) }, uniquingKeysWith: { a, _ in a })
        readAt = Date()
    }

    /// «@nora», o su nombre; nunca el identificador.
    func name(_ uid: String?, fallback: String? = nil) -> String {
        guard let uid, !uid.isEmpty else { return fallback?.nilIfBlank ?? "Alguien" }
        if uid.lowercased().hasPrefix("system") { return "Automático" }
        if let u = byUid[uid] { return adminName(u) }
        return fallback?.nilIfBlank ?? "Alguien"
    }

    func photo(_ uid: String?) -> String? { uid.flatMap { byUid[$0]?.photoPath } }
}

func adminName(username: String?, displayName: String?) -> String {
    if let u = username?.nilIfBlank { return "@" + u }
    return displayName?.nilIfBlank ?? "Sin nombre"
}

func adminName(_ u: AdminUserRow) -> String { adminName(username: u.username, displayName: u.displayName) }

/// Los nombres de las escuelas, para las notas y el historial, que solo traen su identificador.
@MainActor
final class AdminSchools: ObservableObject {
    static let shared = AdminSchools()
    let loader = AdminLoader<[School]> {
        try await AppDependencies.shared.container.getSchools.invoke(region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil)
    }
    @Published private var names: [String: String] = [:]

    func load(force: Bool = false) async {
        if force { await loader.load() } else { await loader.loadIfNeeded() }
        names = Dictionary((loader.value ?? []).map { ($0.id, $0.name) }, uniquingKeysWith: { a, _ in a })
    }

    func name(_ id: String?) -> String? { id?.nilIfBlank.map { names[$0] ?? adminSlug($0) } }
}
