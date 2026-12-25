import SwiftUI
import Shared

/// El tiempo del sitio elegido, sobre el mapa: plegada, con las horas o entera. No pasa de `maxHeight`. Gemela de `WeatherCard.kt`.
struct WeatherCard: View {
    @ObservedObject var vm: WeatherModel
    @Binding var stage: TodayStage
    let maxHeight: CGFloat
    let onDay: (Int) -> Void
    let onSchool: (String) -> Void
    @State private var inner: CGFloat = 0
    @State private var head: CGFloat = 0

    private var title: String { vm.place?.name ?? L("rt_here") }

    var body: some View {
        Group {
            if let forecast = vm.forecast { loaded(forecast) } else { pending }
        }
        .frame(maxWidth: .infinity).clipped().floatingCard()
    }

    private func loaded(_ f: Forecast) -> some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                Capsule().fill(Cumbre.rule).frame(width: 32, height: 4).padding(.top, 6)
                verdict(f.current)
            }
            .contentShape(Rectangle()).onTapGesture { set(stage == .folded ? .hours : .folded) }
            .gesture(DragGesture(minimumDistance: 20).onEnded { g in
                guard abs(g.translation.height) > abs(g.translation.width) else { return }
                move(g.translation.height < 0 ? 1 : -1)
            })
            .onHeight { head = $0 }
            if stage != .folded {
                // Si no cabe (pantalla baja, letra grande) se desliza; al cambiar de sitio empieza arriba.
                ScrollView(showsIndicators: false) {
                    VStack(spacing: 0) {
                        hours(f)
                        if stage == .full { details(f) }
                        if let id = vm.place?.id { openSchool(id) }
                    }
                    .onHeight { inner = $0 }
                }
                .scrollBounceBehavior(.basedOnSize).frame(height: max(1, min(inner, maxHeight - head))).id(vm.place?.id)
            }
        }
    }

    private func move(_ by: Int) { if let next = TodayStage(rawValue: stage.rawValue + by) { set(next) } }

    private func set(_ next: TodayStage) { withAnimation(.easeInOut(duration: 0.22)) { stage = next } }

    /// «88/100 · Donde estás · Sí, se escala · roca seca · 11°».
    private func verdict(_ now: Current) -> some View {
        let score = Int(now.score)
        return HStack(spacing: 10) {
            HStack(alignment: .firstTextBaseline, spacing: 1) {
                Text("\(score)").font(Cumbre.serif(23, .bold)).foregroundStyle(Cumbre.scoreInk(score))
                Text("/100").font(Cumbre.mono(9)).foregroundStyle(Cumbre.ink2)
            }
            .fixedSize()
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                Text(L(score >= Int(DayHoursKt.GOOD_SCORE) ? "rt_climb_yes" : "rt_climb_no") + " · " + L(now.dryRock ? "rt_rock_dry" : "rt_rock_wet"))
                    .font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Text("\(Int(now.temperature.rounded()))°").font(Cumbre.serif(23, .bold)).foregroundStyle(Cumbre.ink).fixedSize()
            HStack(spacing: 6) {
                if stage != .folded { StageArrow(icon: "chevron.down", label: L("fl_card_less")) { move(-1) } }
                if stage != .full { StageArrow(icon: "chevron.up", label: L("fl_card_more")) { move(1) } }
            }
        }
        .padding(.leading, 14).padding(.trailing, 10).padding(.top, 6).padding(.bottom, 8)
    }

    private func hours(_ f: Forecast) -> some View {
        VStack(spacing: 0) {
            line
            HourStrip(forecast: f, compact: true).padding(.vertical, 8)
            Button { onDay(0) } label: {
                HStack(spacing: 8) {
                    Image(systemName: "clock").font(.system(size: 17)).foregroundStyle(Cumbre.terra)
                    Text(L("rt_all_hours")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    MenuChevron()
                }
                .padding(.horizontal, 12).padding(.vertical, 8).frame(minHeight: 42).background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 14)).contentShape(Rectangle())
            }
            .buttonStyle(.plain).padding(.horizontal, 14).padding(.bottom, 12)
        }
    }

    /// Lo que falta por saber: los datos de ahora, los próximos días y de qué sale la nota.
    private func details(_ f: Forecast) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            line
            NowGrid(now: f.current).padding(.top, 12)
            Text(L("fl_next_days")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).padding(.leading, 4).padding(.top, 14).padding(.bottom, 8)
            VStack(spacing: 0) {
                ForEach(Array(f.days.prefix(7).enumerated()), id: \.offset) { i, d in
                    if i > 0 { line }
                    Button { onDay(i) } label: { NextDayRow(day: d, today: i == 0) }.buttonStyle(.plain)
                }
            }
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            WhyThisIndex(current: f.current)
        }
        .padding(.horizontal, 14)
    }

    private var line: some View { Rectangle().fill(Cumbre.rule).frame(height: 1) }

    private func openSchool(_ id: String) -> some View {
        VStack(spacing: 0) {
            line
            Button { onSchool(id) } label: {
                HStack(spacing: 7) {
                    Image(systemName: "mountain.2").font(.system(size: 15))
                    Text(L("rt_open_school")).font(.system(size: 14, weight: .semibold))
                }
                .foregroundStyle(Cumbre.terra).frame(maxWidth: .infinity, minHeight: 46).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }

    /// Sin previsión: o viene de camino, o se dice qué pasa y cómo arreglarlo.
    private var pending: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(title).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                if vm.problem == nil { ProgressView() }
            }
            Text(message).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).lineSpacing(3).fixedSize(horizontal: false, vertical: true)
            if let problem = vm.problem {
                HStack(spacing: 8) {
                    if problem == .noPermission { FloatingPill(L("rt_give_permission"), active: true) { vm.askPermission() } } else {
                        FloatingPill(L("common_retry"), active: true) { vm.retry() }
                    }
                    if let id = vm.place?.id { FloatingPill(L("rt_open_school")) { onSchool(id) } }
                }
            }
        }
        .padding(14)
    }

    private var message: String {
        switch vm.problem {
        case nil: return L("rt_loading")
        case .noPermission: return L("rt_need_location")
        case .noFix: return L("rt_no_fix")
        case .failed(let text): return text
        }
    }
}

struct StageArrow: View {
    let icon: String
    let label: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(width: 36, height: 36).background(Cumbre.paper, in: Circle())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
    }
}

struct NowGrid: View {
    let now: Current
    var fill: Color = Cumbre.paper

    var body: some View {
        let cells: [(String, String)] = [
            ("rt_humidity", "\(Int(now.humidity.rounded())) %"), ("rt_wind", "\(Int(now.windSpeed.rounded())) km/h"), ("rt_rain_24", mm(now.precip24h)), ("rt_clouds", "\(now.cloudCover) %"),
            ("rt_rain_72", mm(now.precip72h)), ("rt_dew", now.dewPoint.map { "\(Int($0.doubleValue.rounded()))°" } ?? "—"), ("rt_rain_chance", "\(now.precipitationProbability) %"),
            ("rt_rock", L(now.dryRock ? "rt_dry" : "rt_wet"))
        ]
        VStack(spacing: 0) {
            ForEach(0..<2, id: \.self) { row in
                HStack(alignment: .top, spacing: 0) {
                    ForEach(0..<4, id: \.self) { i in
                        let cell = cells[row * 4 + i]
                        VStack(spacing: 1) {
                            Text(cell.1).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            Text(L(cell.0)).font(.system(size: 11.5)).foregroundStyle(Cumbre.ink2)
                        }
                        .multilineTextAlignment(.center).minimumScaleFactor(0.8).padding(.horizontal, 3).padding(.vertical, 8).frame(maxWidth: .infinity)
                        .overlay(alignment: .leading) { if i > 0 { Rectangle().fill(Cumbre.rule).frame(width: 1) } }
                    }
                }
            }
        }
        .padding(.vertical, 6).background(fill, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private func mm(_ value: Double) -> String { "\(ForecastHours.decimal(value)) mm" }
}
