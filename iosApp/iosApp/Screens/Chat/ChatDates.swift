import SwiftUI
import Shared

/// Las fechas de los chats, en el idioma de la app. Gemelas de `ChatFormat.kt`.
enum ChatDates {
    private static func format(_ pattern: String, _ date: Date) -> String {
        let f = DateFormatter()
        f.locale = LanguageManager.shared.locale
        f.dateFormat = pattern
        return f.string(from: date).replacingOccurrences(of: ".", with: "")
    }

    private static func date(_ millis: Int64) -> Date { Date(timeIntervalSince1970: Double(millis) / 1000) }

    static func clock(_ millis: Int64?) -> String { millis.map { format("HH:mm", date($0)) } ?? "" }

    /// En la lista: la hora si es hoy, «ayer», el día de la semana si es reciente y, si no, «12 dic».
    static func inList(_ millis: Int64?, now: Date = Date()) -> String {
        guard let millis, millis > 0 else { return "" }
        let cal = Calendar.current
        let day = date(millis)
        switch cal.dateComponents([.day], from: cal.startOfDay(for: day), to: cal.startOfDay(for: now)).day ?? 0 {
        case 0: return format("HH:mm", day)
        case 1: return L("chat_day_yesterday").lowercased()
        case 2...6: return format("EEE", day)
        default: return format("d MMM", day)
        }
    }

    /// «Hoy», «Ayer» o «6 sep».
    static func day(_ millis: Int64) -> String {
        let day = date(millis)
        if Calendar.current.isDateInToday(day) { return L("chat_day_today") }
        if Calendar.current.isDateInYesterday(day) { return L("chat_day_yesterday") }
        return format("d MMM", day)
    }

    /// Mensajes que abren un día nuevo (posición → su fecha), para pintar el separador una sola vez por día.
    static func dayStarts(_ messages: [ChatServiceChatMessage]) -> [Int: Int64] {
        var out: [Int: Int64] = [:]
        var last: Date?
        for (i, m) in messages.enumerated() {
            guard let ms = m.createdAtMillis?.int64Value else { continue }
            let day = Calendar.current.startOfDay(for: date(ms))
            if day != last { out[i] = ms; last = day }
        }
        return out
    }
}

struct ChatDayDivider: View {
    let millis: Int64
    var body: some View {
        Text(ChatDates.day(millis)).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            .padding(.horizontal, 10).padding(.vertical, 3).background(Cumbre.paper, in: Capsule())
            .frame(maxWidth: .infinity).padding(.vertical, 4)
    }
}
