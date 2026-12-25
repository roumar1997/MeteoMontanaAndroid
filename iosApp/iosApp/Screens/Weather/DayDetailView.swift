import SwiftUI
import Shared

/// Un día hora a hora, con los otros días arriba para saltar entre ellos. Gemelo de `DayDetailScreen.kt`.
struct DayDetailView: View {
    let forecast: Forecast
    /// nil = donde está la persona.
    let place: String?
    @State private var index: Int
    @State private var flashed: Int?
    @Environment(\.dismiss) private var dismiss

    init(forecast: Forecast, place: String?, start: Int) {
        self.forecast = forecast
        self.place = place
        _index = State(initialValue: max(0, min(start, min(7, forecast.days.count) - 1)))
    }

    init(forecast: Forecast, place: String?, day: DayForecast) {
        self.init(forecast: forecast, place: place, start: forecast.days.firstIndex { $0.date == day.date } ?? 0)
    }

    var body: some View {
        ScrollViewReader { proxy in
            FullPage(title: place ?? L("rt_here"), onClose: { dismiss() }, actions: {
                GuideHelpButton(topicKey: "weather").buttonStyle(.plain).font(.system(size: 18)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44)
            }, content: {
                if forecast.days.isEmpty { PageCard { Text(L("day_detail_no_data")).font(.system(size: 14)).foregroundStyle(Cumbre.ink) } } else { content(proxy) }
            }, footer: { EmptyView() })
        }
    }

    @ViewBuilder private func content(_ proxy: ScrollViewProxy) -> some View {
        let day = forecast.days[index]
        let now = DayHoursKt.nowInSpain()
        let hours = DayHours.shared.of(hours: forecast.hours, date: day.date)
        let best = DayHours.shared.best(hours: hours, now: now, lat: forecast.lat, lon: forecast.lon)
        strip
        DayCard(day: day, index: index, hours: hours, best: best, now: now) { hour in
            flashed = hour
            withAnimation { proxy.scrollTo(hour, anchor: .center) }
        }
        if !hours.isEmpty { HourTable(hours: hours, best: best, now: now, lat: forecast.lat, lon: forecast.lon, flashed: flashed) }
    }

    /// Los días de la semana con su nota; el que se mira, en blanco.
    private var strip: some View {
        HStack(spacing: 4) {
            ForEach(Array(forecast.days.prefix(7).enumerated()), id: \.offset) { i, d in
                Button { index = i; flashed = nil } label: {
                    VStack(spacing: 5) {
                        Text(DayNames.short(d.date, i)).font(.system(size: 11.5)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.6)
                        DayScore(score: Int(d.avgScore))
                    }
                    .padding(.horizontal, 2).padding(.vertical, 7).frame(maxWidth: .infinity, minHeight: 56)
                    .background { if i == index { RoundedRectangle(cornerRadius: 14).fill(Cumbre.cardBg).shadow(color: .black.opacity(0.14), radius: 2, y: 1) } }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityAddTraits(i == index ? .isSelected : [])
            }
        }
    }
}

/// «Hoy», «Vie 25» o «Viernes 25», en el idioma de la app.
enum DayNames {
    static func short(_ iso: String, _ index: Int) -> String { index == 0 ? L("fl_today") : name(iso, "EEE") }

    static func long(_ iso: String, _ index: Int) -> String {
        switch index {
        case 0: return L("fl_today")
        case 1: return L("w_tomorrow")
        default: return name(iso, "EEEE")
        }
    }

    private static func name(_ iso: String, _ pattern: String) -> String {
        guard let date = IsoDay.date(String(iso.prefix(10))) else { return iso }
        let f = DateFormatter()
        f.locale = LanguageManager.shared.locale
        f.dateFormat = "\(pattern) d"
        let text = f.string(from: date).replacingOccurrences(of: ".", with: "")
        return text.prefix(1).uppercased() + text.dropFirst()
    }
}

struct DayScore: View {
    let score: Int
    var body: some View {
        Text("\(score)").font(.system(size: 13, weight: .bold)).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.7)
            .frame(width: 34, height: 27).background(Cumbre.score(score), in: RoundedRectangle(cornerRadius: 8))
    }
}

func rainText(_ mm: Double) -> String { mm < 0.05 ? "0 mm" : "\(ForecastHours.decimal(mm)) mm" }

private struct DayCard: View {
    let day: DayForecast
    let index: Int
    let hours: [HourForecast]
    let best: HourRun?
    let now: String
    let onHour: (Int) -> Void
    private static let bars: CGFloat = 72

    var body: some View {
        PageCard {
            HStack(spacing: 12) {
                ScoreRing(score: Int(day.avgScore), size: 50)
                VStack(alignment: .leading, spacing: 1) {
                    Text(DayNames.long(day.date, index)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
                    Text("\(Cumbre.scoreLabel(Int(day.avgScore))) · \(Int(day.tempMax.rounded()))° / \(Int(day.tempMin.rounded()))° · \(rainText(day.precipitationTotal))")
                        .font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            if hours.isEmpty { Text(L("rt_no_hours")).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) } else {
                chart
                HStack(spacing: 7) {
                    Image(systemName: "clock").font(.system(size: 16)).foregroundStyle(Cumbre.terra)
                    Text(best.map { L("rt_best_hours", Int($0.from), Int($0.to) + 1) } ?? L("rt_no_good_hour")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                }
            }
        }
    }

    /// La nota de cada hora en barras: tocar una lleva a su fila.
    private var chart: some View {
        HStack(alignment: .bottom, spacing: 2) {
            ForEach(hours, id: \.time) { h in
                let hour = ForecastHours.hour(h.time)
                Button { onHour(hour) } label: {
                    VStack(spacing: 3) {
                        RoundedRectangle(cornerRadius: 4).fill(Cumbre.score(Int(h.score))).frame(height: max(4, Self.bars * CGFloat(h.score) / 100)).frame(height: Self.bars, alignment: .bottom)
                        Text(hour % 3 == 0 ? "\(hour)" : " ").font(.system(size: 9.5)).foregroundStyle(Cumbre.ink2).fixedSize()
                    }
                    .frame(maxWidth: .infinity).contentShape(Rectangle())
                }
                .buttonStyle(.plain).opacity(DayHours.shared.isPast(hour: h, now: now) ? 0.4 : 1).accessibilityLabel(L("rt_hour_bar", hour, Int(h.score)))
            }
        }
    }
}

extension DayForecast: Identifiable { public var id: String { date } }
