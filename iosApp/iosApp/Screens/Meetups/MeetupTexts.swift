import Foundation
import Shared

func privacyLabel(_ privacy: String) -> String {
    switch privacy {
    case "FOLLOWERS": return L("create_meetup_privacy_followers")
    case "WOMEN": return L("create_meetup_privacy_women")
    default: return L("create_meetup_privacy_open")
    }
}

func disciplineLabel(_ discipline: String) -> String {
    switch discipline {
    case "BOULDER": return L("w_boulder")
    case "ROUTE": return L("w_route")
    case "BOTH": return L("meetups_screen_v4_bloque_via")
    default: return discipline
    }
}

/// «6A–6C», o un solo grado si el rango es de uno.
func gradeRange(_ min: String?, _ max: String?) -> String? {
    guard let from = min?.uppercased() else { return nil }
    let to = max?.uppercased() ?? from
    return from == to ? from : "\(from)–\(to)"
}

/// Los días de una quedada: fechas ISO sin hora.
enum MeetupDays {
    /// Cuántos días se pueden elegir al crear, filtrar o pedir avisos.
    static let ahead = 14

    private static var calendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.locale = LanguageManager.shared.locale
        return c
    }

    static func iso(_ date: Date) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }

    static func date(_ iso: String) -> Date? {
        let p = iso.split(separator: "-").compactMap { Int($0) }
        return p.count == 3 ? calendar.date(from: DateComponents(year: p[0], month: p[1], day: p[2])) : nil
    }

    /// Los próximos `n` días en ISO, hoy el primero.
    static func next(_ n: Int = ahead, from today: Date = Date()) -> [String] {
        (0..<n).compactMap { calendar.date(byAdding: .day, value: $0, to: today) }.map(iso)
    }

    /// La fecha entera, «Martes 5 de enero», y su mes corto para el recuadro.
    static func full(_ iso: String) -> String { write(iso, LongDate.shared.pattern(lang: LanguageManager.shared.effectiveCode)) }
    static func month(_ iso: String) -> String { write(iso, "MMM").replacingOccurrences(of: ".", with: "").uppercased() }

    /// «5 ene», para donde no se ve el mes en otro sitio.
    static func short(_ iso: String) -> String {
        let p = iso.split(separator: "-").compactMap { Int($0) }
        return p.count == 3 ? "\(p[2]) \(CalendarLabels.monthInDate(p[1]))" : iso
    }

    private static func write(_ iso: String, _ pattern: String) -> String {
        guard let day = date(iso) else { return iso }
        let f = DateFormatter()
        f.calendar = calendar; f.locale = LanguageManager.shared.locale; f.dateFormat = pattern
        let text = f.string(from: day)
        return text.prefix(1).uppercased() + text.dropFirst()
    }

    /// «Hoy», «Mañana» o «Dentro de 9 días»; de un día pasado no se dice nada.
    static func left(_ iso: String, today: Date = Date()) -> String? {
        guard let day = date(iso), let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: today), to: day).day, days >= 0 else { return nil }
        return days == 0 ? L("fl_today") : days == 1 ? L("fl_meetup_tomorrow") : L("fl_meetup_in_days", days)
    }

    /// «Jue 24»; a más de cuatro semanas, también el mes.
    static func label(_ iso: String, today: Date = Date()) -> String {
        guard let day = date(iso) else { return iso }
        let c = calendar.dateComponents([.weekday, .day, .month], from: day)
        let week = CalendarLabels.weekdaysShortSunFirst()[(c.weekday ?? 1) - 1]
        let far = abs(calendar.dateComponents([.day], from: calendar.startOfDay(for: today), to: day).day ?? 0) > 27
        let text = "\(week) \(c.day ?? 0)" + (far ? " \(CalendarLabels.monthsShort()[(c.month ?? 1) - 1])" : "")
        return text.prefix(1).uppercased() + text.dropFirst()
    }
}
