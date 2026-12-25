import SwiftUI
import Shared

// Piezas de la previsión: las horas en fila, «¿por qué este índice?», los días y las cuentas que comparten. Gemelo de
// `HourlyScoreGrid.kt` y `ForecastPieces.kt`.

/// Cómo se escriben y se eligen las horas de una previsión.
enum ForecastHours {
    /// «13:00» de «2026-12-24T13:00».
    static func clock(_ iso: String) -> String { iso.contains("T") ? String(iso.dropFirst(11).prefix(5)) : iso }

    static func hour(_ iso: String) -> Int { Int(iso.dropFirst(11).prefix(2)) ?? 0 }

    /// Las próximas horas desde la de ahora EN ESPAÑA, no en el reloj del móvil.
    static func ahead(_ hours: [HourForecast], _ count: Int) -> [HourForecast] {
        let now = DayHoursKt.nowInSpain()
        return Array(hours.drop(while: { DayHours.shared.isPast(hour: $0, now: now) }).prefix(count))
    }

    /// Horas del primer día en las que la previsión trae lluvia.
    static func rainHours(_ hours: [HourForecast]) -> Set<Int> {
        guard let day = hours.first?.time.prefix(10) else { return [] }
        return Set(hours.filter { $0.time.hasPrefix(day) && $0.precipitation >= 0.1 }.map { hour($0.time) })
    }

    static func decimal(_ value: Double) -> String { DecimalsKt.oneDecimal(value: value, lang: LanguageManager.shared.effectiveCode) }
}

/// Por hora: hora, icono, nota, temperatura, lluvia si la hay, viento y rachas. `compact` es la de la ficha.
struct HourStrip: View {
    let forecast: Forecast
    var compact = false

    var body: some View {
        let shown = ForecastHours.ahead(forecast.hours, 16)
        // Si alguna hora trae lluvia, todas le guardan el hueco: así flechas y viento quedan a la misma altura.
        let anyRain = shown.contains { $0.precipitation > 0 }
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(alignment: .top, spacing: compact ? 7 : 10) {
                ForEach(Array(shown.enumerated()), id: \.offset) { _, h in cell(h, anyRain) }
            }
            .padding(.horizontal, 16)
        }
    }

    private func cell(_ h: HourForecast, _ anyRain: Bool) -> some View {
        VStack(spacing: compact ? 2 : 6) {
            Text(String(ForecastHours.clock(h.time).prefix(2))).font(Cumbre.mono(compact ? 10 : 11)).foregroundStyle(Cumbre.ink2)
            SkyIcon(code: Int(h.weatherCode), night: Daylight.shared.isNightInSpain(time: h.time, lat: forecast.lat, lon: forecast.lon), size: compact ? 16 : 22)
            Text("\(h.score)").font(Cumbre.mono(11, .bold)).foregroundStyle(.white)
                .frame(width: compact ? 28 : 30, height: compact ? 20 : 30)
                .background(Cumbre.score(Int(h.score)), in: RoundedRectangle(cornerRadius: 6))
            Text("\(Int(h.temperature.rounded()))°").font(Cumbre.mono(11)).foregroundStyle(Cumbre.ink2)
            if h.precipitation > 0 {
                Text("\(ForecastHours.decimal(h.precipitation)) mm").font(Cumbre.mono(9, .bold)).foregroundStyle(Cumbre.rain)
            } else if anyRain || !compact {
                Text(" ").font(Cumbre.mono(9))
            }
            WindArrow(fromDegrees: h.windDirection?.intValue, size: compact ? 12 : 16)
            Text(L("fl_kmh", Int(h.windSpeed.rounded()))).font(Cumbre.mono(9, .bold)).foregroundStyle(Cumbre.ink)
            if let gust = h.windGust?.doubleValue { GustText(kmh: Int(gust.rounded()), size: 9) }
        }
        .fixedSize()
    }
}

/// Qué suma y qué resta en la nota de ahora.
struct WhyThisIndex: View {
    let current: Current
    var titleSize: CGFloat = 14
    var serif = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(L("fl_why_index")).font(serif ? Cumbre.serif(titleSize, .bold) : .system(size: titleSize, weight: .bold)).foregroundStyle(Cumbre.ink)
            Text(current.dryingNote).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).padding(.top, 2).padding(.bottom, 6)
                .fixedSize(horizontal: false, vertical: true)
            ForEach(Array(current.factors.enumerated()), id: \.offset) { _, f in
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                WeightedRow(spacing: 8) {
                    Text(sentence(ForecastText.factorName(f.name))).foregroundStyle(Cumbre.ink)
                        .frame(maxWidth: .infinity, alignment: .leading).rowWeight(0.42)
                    Text(DecimalsKt.localDecimals(text: ForecastText.factorDisplay(f.display), lang: LanguageManager.shared.effectiveCode)
                        + (f.passes ? " ✓" : " ✕"))
                        .foregroundStyle(f.passes ? Cumbre.ink2 : Cumbre.bad).multilineTextAlignment(.trailing)
                        .frame(maxWidth: .infinity, alignment: .trailing).rowWeight(0.58)
                }
                .font(.system(size: 13.5)).padding(.vertical, 9)
            }
        }
        .padding(.top, 10).padding(.bottom, 6)
    }

    private func sentence(_ s: String) -> String { s.prefix(1).uppercased() + s.dropFirst().lowercased() }
}

extension Current {
    /// Cuánto le falta a la roca, o si ya está.
    var dryingNote: String {
        drying?.message ?? L(dryRock ? "forecast_body_v3_lista_para_escalar" : "forecast_body_v3_mejor_esperar_a_que_seque")
    }
}

/// Un día de la semana: nota, nombre, temperaturas y lluvia.
struct NextDayRow: View {
    let day: DayForecast
    let today: Bool

    var body: some View {
        HStack(spacing: 12) {
            Text("\(day.avgScore)").font(Cumbre.mono(13, .bold)).foregroundStyle(.white)
                .padding(.horizontal, 5).padding(.vertical, 3).frame(minWidth: 34)
                .background(Cumbre.score(Int(day.avgScore)), in: RoundedRectangle(cornerRadius: 7))
            Text(name).font(.system(size: 14.5, weight: .medium)).foregroundStyle(Cumbre.ink)
            Spacer(minLength: 4)
            Text("\(Int(day.tempMax.rounded()))° / \(Int(day.tempMin.rounded()))° · \(rain) mm").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
        }
        .padding(.horizontal, 14).padding(.vertical, 8).frame(minHeight: 44).contentShape(Rectangle())
    }

    private var rain: String { day.precipitationTotal < 0.05 ? "0" : ForecastHours.decimal(day.precipitationTotal) }

    private var name: String {
        if today { return L("fl_today") }
        let parts = day.date.prefix(10).split(separator: "-").compactMap { Int($0) }
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Europe/Madrid") ?? .current
        guard parts.count == 3, let date = cal.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])) else { return day.date }
        let week = CalendarLabels.weekdaysShortSunFirst()[cal.component(.weekday, from: date) - 1]
        return "\(week.prefix(1).uppercased())\(week.dropFirst()) \(parts[2])"
    }
}

/// Mientras llega la previsión, o si no ha podido llegar.
struct WeatherPending: View {
    /// nil = todavía viene.
    let error: String?
    let onRetry: () -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let error {
                Text(L("school_detail_screen_v2_tiempo_no_disponible")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                Text(error).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                Button(action: onRetry) {
                    Text(L("common_retry")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.terra).frame(minHeight: 36)
                }
                .buttonStyle(.plain)
            } else {
                HStack(spacing: 10) {
                    ProgressView()
                    Text(L("school_detail_screen_v2_cargando_el_tiempo")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard()
    }
}
