import SwiftUI
import Shared

// Tarjeta de una escuela: la nota en un anillo que se llena con su color, pastillas (nota, roca · km, viento, seca o
// mojada) y las próximas horas como barras con la mejor marcada. Gemelo de `SchoolListItem.kt`.

/// Azul de lluvia (anillo, gota y etiqueta de roca mojada).
let rainBlue = Cumbre.dyn(0x2563C7, 0x7BA3EE)

/// «Granito · 26 km» (o la comunidad si no hay distancia).
private func schoolMeta(_ school: School, distanceKm: Int?) -> String {
    var parts: [String] = []
    if let r = school.rockType, !r.isEmpty { parts.append(rockLabel(r)) }
    if let km = distanceKm { parts.append("\(km) km") }
    else if let reg = school.region, !reg.isEmpty { parts.append(regionLabel(reg)) }
    return parts.joined(separator: " · ")
}

struct SchoolCardView: View {
    let school: School
    let score: SchoolScore?
    var range: RangeScore? = nil
    var distanceKm: Int? = nil
    var isFavorite = false
    var isSelected = false
    var processionaryAlertActive = false
    var onToggleFavorite: () -> Void = {}

    private var value: Int? { range.map { Int($0.combinedScore) } ?? score.map { Int($0.todayScore) } }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .center, spacing: 12) {
                ScoreRing(score: value, wet: range == nil && score?.dryRock == false)
                VStack(alignment: .leading, spacing: 5) {
                    titleRow
                    pills
                }
            }
            if let range {
                HStack(alignment: .center, spacing: 8) {
                    DayRangeRow(range: range)
                    Spacer(minLength: 4)
                    RainSummaryTag(range: range)
                }
            } else if let h = score?.hourlyScores.prefix(10).map({ $0.intValue }), !h.isEmpty {
                HourBars(scores: Array(h), school: school, wind: score)
            }
        }
        .padding(12)
        .floatingCard()
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(isSelected ? Cumbre.terra : Color.clear, lineWidth: 2))
    }

    private var titleRow: some View {
        HStack(alignment: .center, spacing: 6) {
            Text(school.name)
                .font(Cumbre.serif(18, .bold))
                .foregroundStyle(Cumbre.ink)
                .lineLimit(2).minimumScaleFactor(0.85)
                .layoutPriority(1)
            let kind = SchoolKind(style: school.style)
            if !kind.isEmpty { SchoolKindIcons(kind: kind, height: 15) }
            Spacer(minLength: 0)
            // Procesionaria: solo si ya se sabe Y estamos en su temporada (espejo de Android).
            if processionaryAlertActive {
                ProcessionaryIcon(tint: .white)
                    .frame(width: 12, height: 12)
                    .frame(width: 20, height: 20)
                    .background(Cumbre.bad, in: Circle())
            }
            // BorderlessButtonStyle: recibe el toque sin disparar la navegación de la tarjeta.
            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(.system(size: 17))
                    .foregroundStyle(isFavorite ? Cumbre.terra : Cumbre.ink2)
                    .frame(width: 32, height: 32)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.borderless)
            .accessibilityLabel(L(isFavorite ? "school_list_item_quitar_de_favoritos" : "school_list_item_anadir_a_favoritos"))
            .padding(.vertical, -6)
        }
    }

    /// Nota en palabras · roca y distancia · seca/mojada. Se parte en dos líneas si no cabe.
    private var pills: some View {
        let meta = schoolMeta(school, distanceKm: distanceKm)
        return ViewThatFits(in: .horizontal) {
            HStack(spacing: 6) { pillContent(meta) }
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    if value != nil { SoftPill(text: Cumbre.scoreLabel(value), fg: Cumbre.ink2, bg: Cumbre.paper) }
                    if !meta.isEmpty { Text(meta).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).lineLimit(1) }
                }
                HStack(spacing: 6) { windPill; rockPill }
            }
        }
    }

    @ViewBuilder private func pillContent(_ meta: String) -> some View {
        if value != nil { SoftPill(text: Cumbre.scoreLabel(value), fg: Cumbre.ink2, bg: Cumbre.paper) }
        if !meta.isEmpty { Text(meta).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).lineLimit(1) }
        windPill
        rockPill
    }

    @ViewBuilder private var windPill: some View {
        if range == nil, let s = score { WindPill(score: s) }
    }

    @ViewBuilder private var rockPill: some View {
        if range == nil, let dry = score?.dryRock {
            SchoolDryPill(schoolId: school.id, dry: dry)
        }
    }
}

/// Pastilla suave (fondo tintado, sin borde).
private struct SoftPill: View {
    let text: String
    let fg: Color
    let bg: Color
    var body: some View {
        Text(text)
            .font(.system(size: 11, weight: .semibold))
            .foregroundStyle(fg)
            .lineLimit(1)
            .padding(.horizontal, 8).padding(.vertical, 3)
            .background(bg, in: Capsule())
    }
}

/// La nota en un anillo que se llena con su color (sin nota: anillo vacío y «—»).
struct ScoreRing: View {
    let score: Int?
    /// Mojada: anillo azul entero con una gota en el centro (no número).
    var wet = false
    var size: CGFloat = 58
    var body: some View {
        let color = wet ? rainBlue : (score.map { Cumbre.score($0) } ?? Cumbre.ink3)
        let stroke = size * 0.103
        ZStack {
            Circle().stroke(Cumbre.paper, lineWidth: stroke)
            if wet || score != nil {
                Circle()
                    .trim(from: 0, to: wet ? 1 : CGFloat(max(2, min(100, score ?? 0))) / 100)
                    .stroke(color, style: StrokeStyle(lineWidth: stroke, lineCap: .round))
                    .rotationEffect(.degrees(-90))
            }
            if wet {
                Image(systemName: "drop.fill").font(.system(size: size * 0.32)).foregroundStyle(color)
            } else {
                Text(score.map(String.init) ?? "—")
                    .font(Cumbre.serif(size * 0.362, .bold))
                    .foregroundStyle(score.map { Cumbre.scoreInk($0) } ?? Cumbre.ink2)
                    .minimumScaleFactor(0.7).lineLimit(1)
            }
        }
        .padding(3)
        .frame(width: size, height: size)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(score.map { L("Nota %@, %@", $0, Cumbre.scoreLabel($0)) } ?? L("Sin nota"))
    }
}

/// Las próximas horas como barras con su altura y color, su hora debajo y la mejor hora dicha con palabras.
struct HourBars: View {
    let scores: [Int]
    let school: School
    /// Lluvia y viento de esas mismas horas, para pintarlos bajo cada barra.
    var wind: SchoolScore?

    var body: some View {
        // Hora de España y mejor hora con luz: la regla, en shared.
        let card = CardHours.companion.now(scores: scores.map { KotlinInt(value: Int32($0)) }, lat: school.lat, lon: school.lon)
        let hours = card.hours.map { $0.intValue }
        let best = card.best?.intValue
        let bestText = best.map { $0 == 0 ? L("schools_card_best_now", scores[$0]) : L("schools_card_best_at", hours[$0], scores[$0]) }
        VStack(spacing: 4) {
            HStack(alignment: .bottom, spacing: 3) {
                ForEach(Array(scores.enumerated()), id: \.offset) { i, v in bar(v, best: i == best) }
            }
            .frame(height: 30, alignment: .bottom)
            // La hora bajo cada barra (la de ahora en negrita): sin adivinar las de en medio.
            HStack(spacing: 3) {
                ForEach(scores.indices, id: \.self) { i in
                    Text(String(format: "%02d", hours[i]))
                        .font(Cumbre.mono(9.5, i == 0 ? .bold : .regular)).foregroundStyle(i == 0 ? Cumbre.ink : Cumbre.ink2)
                        .minimumScaleFactor(0.6).lineLimit(1).frame(maxWidth: .infinity)
                }
            }
            if let wind, !wind.hourlyWind.isEmpty { HourWindRows(score: wind, hours: scores.count) }
            if let bestText {
                Text(bestText).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
        .accessibilityElement(children: .ignore).accessibilityLabel(bestText ?? "")
    }

    private func bar(_ v: Int, best: Bool) -> some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: 3, bottomLeadingRadius: 2, bottomTrailingRadius: 2, topTrailingRadius: 3)
        return shape.fill(Cumbre.score(v))
            .frame(height: max(4, 30 * CGFloat(max(12, v)) / 100))
            .overlay { if best { shape.stroke(Cumbre.ink, lineWidth: 1.5).padding(-2) } }
    }
}

/// Tocar abre (o cambia la selección de comparar) y mantener pulsado compara. Sin Button/NavigationLink: dentro de
/// un ScrollView el Button se "come" el long-press.
struct SchoolTapGestures: ViewModifier {
    let open: () -> Void
    let compare: () -> Void
    func body(content: Content) -> some View {
        content
            .contentShape(Rectangle())
            .onTapGesture(perform: open)
            .onLongPressGesture(minimumDuration: 0.35, perform: compare)
    }
}
