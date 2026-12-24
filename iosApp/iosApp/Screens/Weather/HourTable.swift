import SwiftUI
import Shared

/// Las 24 horas del día: nota, cielo, temperatura, lluvia y viento. Las mejores van resaltadas y las pasadas, apagadas. Gemela de
/// `HourTable.kt`.
struct HourTable: View {
    let hours: [HourForecast]
    let best: HourRun?
    let now: String
    let lat: Double
    let lon: Double
    let flashed: Int?
    /// Anchos relativos de las columnas: así caben en un móvil estrecho y con letra grande.
    private static let columns: [CGFloat] = [1.1, 0.95, 0.7, 0.9, 1.25, 1.6, 0.95]
    /// Hasta aquí el cielo se ve: de noche se pinta la luna.
    private static let clearSky = 3

    var body: some View {
        VStack(spacing: 0) {
            table {
                head("rt_hour", 0, .leading); head("rt_score", 1, .center); Color.clear.frame(height: 1).rowWeight(Self.columns[2])
                head("rt_temp", 3); head("rt_rain", 4); head("rt_wind", 5); head("rt_gust", 6)
            }
            ForEach(hours, id: \.time) { h in
                Rectangle().fill(Cumbre.rule).frame(height: 1).padding(.horizontal, 14)
                row(h).id(ForecastHours.hour(h.time))
            }
        }
        .padding(.vertical, 6).floatingCard()
    }

    private func row(_ h: HourForecast) -> some View {
        let hour = ForecastHours.hour(h.time)
        let isBest = best.map { (Int($0.from)...Int($0.to)).contains(hour) } ?? false
        let gust = h.windGust.map { Int($0.doubleValue.rounded()) }
        let strong = gust.map { WindGuide.shared.isStrongGust(kmh: Int32($0)) } ?? false
        return table {
            cell(L("rt_hour_label", String(h.time.dropFirst(11).prefix(2))), 0, .leading, weight: .semibold)
            DayScore(score: Int(h.score)).frame(maxWidth: .infinity).rowWeight(Self.columns[1])
            sky(Int(h.weatherCode), night: Daylight.shared.isNightInSpain(time: h.time, lat: lat, lon: lon))
                .frame(maxWidth: .infinity).rowWeight(Self.columns[2])
            cell("\(Int(h.temperature.rounded()))°", 3)
            cell(rainText(h.precipitation), 4, color: h.precipitation >= 0.05 ? Cumbre.rain : Cumbre.ink2)
            HStack(spacing: 3) {
                WindArrow(fromDegrees: h.windDirection?.intValue, size: 13)
                Text("\(Int(h.windSpeed.rounded())) km/h").font(.system(size: 13).monospacedDigit()).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
            }
            .frame(maxWidth: .infinity, alignment: .trailing).rowWeight(Self.columns[5])
            cell(gust.map(String.init) ?? "—", 6, color: strong ? Cumbre.terra : Cumbre.ink, weight: strong ? .bold : .regular)
        }
        .background(flashed == hour ? Cumbre.terra.opacity(0.18) : (isBest ? Cumbre.ok.opacity(0.14) : .clear))
        .animation(.easeInOut(duration: 0.3), value: flashed)
        .opacity(DayHours.shared.isPast(hour: h, now: now) ? 0.4 : 1)
        .accessibilityElement(children: .combine)
    }

    private func table<Cells: View>(@ViewBuilder _ cells: () -> Cells) -> some View {
        WeightedRow(spacing: 3) { cells() }.frame(minHeight: 40).padding(.horizontal, 14).padding(.vertical, 2)
    }

    private func head(_ key: String, _ column: Int, _ align: Alignment = .trailing) -> some View {
        cell(L(key), column, align, color: Cumbre.ink2, size: 11.5)
    }

    private func cell(_ text: String, _ column: Int, _ align: Alignment = .trailing, color: Color = Cumbre.ink, size: CGFloat = 13, weight: Font.Weight = .regular) -> some View {
        Text(text).font(.system(size: size, weight: weight).monospacedDigit()).foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.6)
            .frame(maxWidth: .infinity, alignment: align).rowWeight(Self.columns[column])
    }

    @ViewBuilder private func sky(_ code: Int, night: Bool) -> some View {
        if night && code <= Self.clearSky { Image(systemName: "moon").font(.system(size: 16)).foregroundStyle(Cumbre.ink2) } else {
            WmoIcon(code: code, size: 20, tint: code <= Self.clearSky ? Color(hex: 0xD79A10) : Cumbre.ink2)
        }
    }
}
