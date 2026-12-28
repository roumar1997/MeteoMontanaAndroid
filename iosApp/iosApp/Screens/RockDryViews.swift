import SwiftUI
import Shared

/// Carga (y recuerda) la previsión de una escuela para pintar «seca en ~X h». El cálculo es de shared (`RockDryOutlook`).
@MainActor
enum RockDryOutlookCache {
    private static var cache: [String: RockDryOutlook] = [:]

    static func outlook(_ schoolId: String) async -> RockDryOutlook? {
        if let o = cache[schoolId] { return o }
        guard let f = try? await AppDependencies.shared.container.getForecast.invoke(schoolId: schoolId) else { return nil }
        let o = RockDryOutlook.Companion.shared.of(current: f.current, days: f.days, today: GymDates.local(Date()))
        cache[schoolId] = o
        return o
    }
}

enum RockDryText {
    static let wetBlue = Color(hex: 0x2563C7)
    static let dubiousAmber = Color(hex: 0xD9962B)

    static func dayName(_ d: Kotlinx_datetimeLocalDate, full: Bool = true) -> String {
        let f = DateFormatter()
        f.locale = LanguageManager.shared.locale
        f.dateFormat = full ? "EEEE" : "EEE"
        let name = f.string(from: GymDates.date(d)).replacingOccurrences(of: ".", with: "")
        // En español en minúscula dentro de la frase; en inglés, con mayúscula.
        return LanguageManager.shared.locale.identifier.hasPrefix("en") ? name : name.lowercased()
    }

    /// Texto principal y secundario del estado de la roca (espejo de `rockDryTexts`).
    static func texts(_ o: RockDryOutlook) -> (String, String?) {
        if o.wet, let h = o.dryInHours { return (L("dry_wet_hours", h), nil) }
        if o.wet, let d = o.dryFromDate { return (L("dry_wet_day", dayName(d)), nil) }
        if o.wet { return (L("dry_wet"), nil) }
        if let w = o.worsensOnDate {
            let head = o.dryUntilDate.map { L("dry_until", dayName($0)) } ?? L("dry_now")
            return (head, L("dry_worsens", dayName(w)))
        }
        return (L("dry_now"), L("dry_all_week"))
    }

    /// El estado llega dentro de un Pair de Kotlin: se compara por su nombre (WET, DUBIOUS, DRY).
    static func color(_ s: String) -> Color {
        switch s {
        case "WET": return wetBlue
        case "DUBIOUS": return dubiousAmber
        default: return Cumbre.ok
        }
    }

    static func icon(_ s: String) -> String {
        switch s {
        case "WET": return "drop"
        case "DUBIOUS": return "cloud"
        default: return "sun.max"
        }
    }
}

/// Seca o mojada en la lista: «Mojada · seca en ~6 h», «Seca hasta el viernes · Empeora sábado».
struct SchoolDryLine: View {
    let schoolId: String
    let dry: Bool
    @State private var outlook: RockDryOutlook?

    var body: some View {
        line.font(.system(size: 12, weight: .semibold)).fixedSize(horizontal: false, vertical: true)
            .task(id: schoolId) { outlook = await RockDryOutlookCache.outlook(schoolId) }
    }

    private var line: Text {
        guard let o = outlook else {
            return Text(dry ? L("Roca seca") : L("Roca mojada")).foregroundColor(dry ? Cumbre.ok : rainBlue)
        }
        let state = Text(RockDryText.texts(o).0).foregroundColor(o.wet ? rainBlue : Cumbre.ok)
        guard !o.wet, let w = o.worsensOnDate else { return state }
        return state + Text(" · ").foregroundColor(Cumbre.ink2) + Text(L("dry_chip_worsens", RockDryText.dayName(w))).foregroundColor(rainBlue)
    }
}
