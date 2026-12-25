import SwiftUI
import Shared

/// Pestaña Tiempo de la ficha. Gemelo de `SchoolWeatherTab.kt`.
struct SchoolWeatherTab: View {
    let school: School
    let forecast: Forecast
    let onDay: (DayForecast) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            VStack(spacing: 0) {
                TodayVerdict(forecast: forecast).padding(.horizontal, 14).padding(.vertical, 10)
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                HourStrip(forecast: forecast, compact: true).padding(.vertical, 8)
            }
            .floatingCard().guideTarget("detail_weather.heat")
            VStack(alignment: .leading, spacing: 0) {
                Text(L("esc_now")).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink).padding(.leading, 10).padding(.top, 12)
                NowGrid(now: forecast.current, fill: .clear)
            }
            .padding(.horizontal, 4).floatingCard()
            WhyThisIndex(current: forecast.current, titleSize: 18, serif: true).padding(.horizontal, 14).floatingCard()
                .guideTarget("detail_weather.now")
            MountainBulletinSection(lat: school.lat, lon: school.lon, country: school.country)
            VStack(alignment: .leading, spacing: 6) {
                Text(L("fl_next_days")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2).padding(.leading, 4)
                VStack(spacing: 0) {
                    ForEach(Array(forecast.days.prefix(7).enumerated()), id: \.offset) { i, d in
                        if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                        Button { onDay(d) } label: { NextDayRow(day: d, today: d.date.prefix(10) == DayHoursKt.nowInSpain().prefix(10)) }.buttonStyle(.plain)
                    }
                }
                .floatingCard()
            }
            .guideTarget("detail_weather.days")
            GymsNearbyBanner(lat: school.lat, lon: school.lon, current: forecast.current)
        }
        .padding(.horizontal, Floating.side)
    }
}

/// Índice por mes: la nota media de cada uno en los últimos años.
struct MonthlyStatsSection: View {
    let scores: [Int]
    let bestRange: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(L("monthly_stats_section_v2_indice_por_mes_ult_3")).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
            if let bestRange, !bestRange.isEmpty {
                HStack(spacing: 8) {
                    Text(L("monthly_stats_section_mejor_temporada")).font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.ok)
                    Spacer(minLength: 0)
                    Text(ForecastText.monthsIn(bestRange)).font(Cumbre.serif(14, .semibold)).foregroundStyle(Cumbre.ink)
                }
            }
            ForEach(Array(zip(CalendarLabels.monthsShort(), scores).enumerated()), id: \.offset) { _, month in bar(month.0, month.1) }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }

    private func bar(_ name: String, _ score: Int) -> some View {
        HStack(spacing: 10) {
            Text(name).font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.ink).frame(width: 36, alignment: .leading)
            Capsule().fill(Cumbre.rule.opacity(0.5)).frame(height: 10)
                .overlay(alignment: .leading) {
                    GeometryReader { g in Capsule().fill(Cumbre.score(score)).frame(width: g.size.width * CGFloat(min(max(score, 0), 100)) / 100) }
                }
            Text("\(score)").font(Cumbre.mono(13, .bold)).foregroundStyle(Cumbre.scoreInk(score)).frame(width: 32, alignment: .trailing)
            Text(word(score)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.7).frame(width: 64, alignment: .leading)
        }
        .lineLimit(1).padding(.vertical, 2).accessibilityElement(children: .combine)
    }

    private func word(_ score: Int) -> String {
        switch score {
        case 80...: return L("w_excellent")
        case 65...: return L("w_good")
        case 50...: return L("w_fair")
        case 30...: return L("w_poor")
        default: return L("monthly_stats_section_v4_muy_malo")
        }
    }
}
