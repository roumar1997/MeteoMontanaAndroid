import SwiftUI
import Shared

/// La tarjeta de hoy, abajo del mapa: ¿se puede escalar?, las horas y, si se abre más, por qué. Gemelo de
/// `SchoolTodayCard.kt`.
enum TodayStage: Int { case folded, hours, full }

struct SchoolTodayCard: View {
    let forecast: Forecast
    let sectors: [SectorHours]
    @Binding var stage: TodayStage
    /// Alto de la pantalla: abierta del todo se queda en menos de la mitad y lo demás se desliza.
    let screen: CGFloat
    @State private var bodyHeight: CGFloat = 0

    var body: some View {
        VStack(spacing: 0) {
            Capsule().fill(Cumbre.rule).frame(width: 32, height: 4).padding(.top, 6)
            HStack(spacing: 8) {
                TodayVerdict(forecast: forecast)
                HStack(spacing: 6) {
                    if stage != .folded { arrow("chevron.down", "fl_card_less") { move(-1) } }
                    if stage != .full { arrow("chevron.up", "fl_card_more") { move(1) } }
                }
            }
            .padding(.leading, 14).padding(.trailing, 6).padding(.top, 6).padding(.bottom, 8)
            .contentShape(Rectangle())
            .onTapGesture { set(stage == .folded ? .hours : .folded) }
            if stage != .folded {
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                ScrollView {
                    VStack(spacing: 0) {
                        HourStrip(hours: forecast.hours, compact: true).padding(.vertical, 6)
                        SectorHoursFold(sectors: sectors, dryRock: forecast.current.dryRock, dryingMessage: forecast.current.drying?.message,
                                        rainHours: ForecastHours.rainHours(forecast.hours))
                        if stage == .full {
                            Rectangle().fill(Cumbre.rule).frame(height: 1)
                            WhyThisIndex(current: forecast.current).padding(.horizontal, 14)
                        }
                    }
                    .background(GeometryReader { g in Color.clear.preference(key: TodayHeightKey.self, value: g.size.height) })
                }
                .scrollBounceBehavior(.basedOnSize)
                .frame(height: min(max(bodyHeight, 1), screen * 0.46))
                .onPreferenceChange(TodayHeightKey.self) { if abs($0 - bodyHeight) > 1 { bodyHeight = $0 } }
            }
        }
        .clipped()
        .floatingCard()
        // El gesto va en toda la tarjeta, pero solo si es vertical: las horas se deslizan de lado.
        .simultaneousGesture(DragGesture(minimumDistance: 26).onEnded { g in
            guard abs(g.translation.height) > abs(g.translation.width) * 1.3, stage != .full || bodyHeight <= screen * 0.46 else { return }
            move(g.translation.height < 0 ? 1 : -1)
        })
    }

    private func move(_ by: Int) { if let next = TodayStage(rawValue: stage.rawValue + by) { set(next) } }

    private func set(_ next: TodayStage) { withAnimation(.easeInOut(duration: 0.22)) { stage = next } }

    private func arrow(_ icon: String, _ key: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                .frame(width: 36, height: 36).background(Cumbre.paper, in: Circle())
        }
        .buttonStyle(.plain).accessibilityLabel(L(key))
    }
}

private struct TodayHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

/// SÍ o NO, la nota, cómo está la roca y cuándo conviene.
struct TodayVerdict: View {
    let forecast: Forecast
    var body: some View {
        let now = forecast.current
        let score = Int(now.score)
        HStack(spacing: 8) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(L(score >= Int(DayHoursKt.GOOD_SCORE) ? "detail_yes" : "detail_no")).font(Cumbre.serif(23, .bold))
                HStack(alignment: .firstTextBaseline, spacing: 1) {
                    Text("\(score)").font(Cumbre.serif(23, .bold))
                    Text("/100").font(Cumbre.mono(9)).foregroundStyle(Cumbre.ink2)
                }
            }
            .foregroundStyle(Cumbre.scoreInk(score)).fixedSize()
            VStack(alignment: .leading, spacing: 1) {
                Text("● " + L(now.dryRock ? "detail_rock_dry_caps" : "detail_rock_wet_caps")).font(Cumbre.mono(10.5, .bold))
                    .foregroundStyle(now.dryRock ? Cumbre.ok : Cumbre.bad)
                if let best = forecast.bestWindow {
                    Text(L("detail_best_window", ForecastHours.clock(best.start), ForecastHours.clock(best.end)))
                        .font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
                }
            }
            .lineLimit(1).minimumScaleFactor(0.75).frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
    }
}

/// «Mejor hora por sector», dentro de la tarjeta de hoy: una línea que se despliega. Abierta, cada sector con su
/// orientación, su franja y una tira de 8 a 20 h coloreada por nota (punto = sol).
struct SectorHoursFold: View {
    let sectors: [SectorHours]
    let dryRock: Bool
    let dryingMessage: String?
    let rainHours: Set<Int>
    @State private var open = false

    var body: some View {
        let list = sectors.filter { $0.bestFrom != nil }
        if !list.isEmpty {
            VStack(spacing: 0) {
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                Button { withAnimation(.easeInOut(duration: 0.2)) { open.toggle() } } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "sun.max").font(.system(size: 17)).foregroundStyle(Color(red: 0.76, green: 0.54, blue: 0.12))
                        Text(L("fl_best_hour_by_sector")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        if !dryRock { Text(L("sector_hours_wet_short")).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.bad) }
                        Image(systemName: open ? "chevron.up" : "chevron.down").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                    }
                    .padding(.horizontal, 14).frame(minHeight: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                if open {
                    VStack(alignment: .leading, spacing: 12) {
                        if !dryRock { wetNote }
                        ForEach(list, id: \.sectorId) { row($0) }
                        Text(L("sector_hours_hint")).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                    }
                    .padding(.horizontal, 14).padding(.bottom, 14)
                }
            }
        }
    }

    private var wetNote: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(L("sector_hours_wet_title")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.bad)
            Text(dryingMessage ?? L("forecast_body_v3_mejor_esperar_a_que_seque")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            Text(L("sector_hours_wet_hint")).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(10).frame(maxWidth: .infinity, alignment: .leading)
        .background(Cumbre.bad.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
    }

    private func row(_ s: SectorHours) -> some View {
        let from = s.bestFrom?.intValue ?? 0, to = s.bestTo?.intValue ?? 0
        return VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 8) {
                Text(s.name).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                Text(aspectLabel(s.aspect)).font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.ink2)
                Spacer(minLength: 0)
                Text(L("sector_hours_window", from, to + 1)).font(Cumbre.mono(12, .bold)).foregroundStyle(Cumbre.ink).fixedSize()
            }
            HStack(alignment: .top, spacing: 2) {
                ForEach(s.hours, id: \.hour) { h in
                    let hour = Int(h.hour)
                    let rainy = rainHours.contains(hour)
                    let best = dryRock && (from...max(from, to)).contains(hour)
                    VStack(spacing: 1) {
                        RoundedRectangle(cornerRadius: 2).fill((rainy ? Cumbre.rain : Cumbre.score(Int(h.score))).opacity(best ? 1 : 0.55))
                            .frame(height: best ? 18 : 12)
                            .overlay { if rainy || h.sun { Circle().fill(.white).frame(width: 5, height: 5) } }
                        if hour % 2 == 0 { Text("\(hour)").font(Cumbre.mono(9)).foregroundStyle(Cumbre.ink2).fixedSize() }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        }
    }
}
