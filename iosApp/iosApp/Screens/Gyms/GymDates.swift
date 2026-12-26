import Foundation
import Shared

/// Paso de `Date` a la fecha de Kotlin y al revés.
enum GymDates {
    /// Mediodía local, sin saltos de zona.
    static func date(_ d: Kotlinx_datetimeLocalDate) -> Date {
        var c = DateComponents()
        c.year = Int(d.year)
        c.month = Int(d.monthNumber)
        c.day = Int(d.dayOfMonth)
        c.hour = 12
        return FixedDates.calendar.date(from: c) ?? Date()
    }

    static func local(_ date: Date) -> Kotlinx_datetimeLocalDate {
        let c = FixedDates.calendar.dateComponents([.year, .month, .day], from: date)
        return Kotlinx_datetimeLocalDate(year: Int32(c.year ?? 2026), monthNumber: Int32(c.month ?? 1), dayOfMonth: Int32(c.day ?? 1))
    }
}

/// «mié 18 nov 2026» en el idioma de la app; si la fecha no se entiende, el texto tal cual.
func fullDay(_ iso: String) -> String {
    guard let day = IsoDay.date(iso) else { return iso }
    let f = DateFormatter()
    f.locale = LanguageManager.shared.locale
    f.dateFormat = "EEE d MMM yyyy"
    return f.string(from: day).replacingOccurrences(of: ".", with: "")
}
