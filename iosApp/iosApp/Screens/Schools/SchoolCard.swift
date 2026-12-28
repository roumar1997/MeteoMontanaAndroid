import SwiftUI
import Shared

// Tarjeta de una escuela (Álvaro, 2026-12-28, propuesta E): la nota en un anillo, la mejor hora junto al nombre, dos líneas de
// datos y las próximas horas con la mejor marcada. Gemela de `SchoolListItem.kt`.

/// Azul de lluvia (anillo, gota y etiqueta de roca mojada).
let rainBlue = Cumbre.dyn(0x2563C7, 0x7BA3EE)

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

    private static let hours = 10

    var body: some View {
        let scores = range == nil ? (score?.hourlyScores.prefix(Self.hours).map { $0.intValue } ?? []) : []
        // Hora de España y mejor hora con luz: la regla, en shared.
        let card = CardHours.companion.now(scores: scores.map { KotlinInt(value: Int32($0)) }, lat: school.lat, lon: school.lon)
        let hours = card.hours.map { $0.intValue }
        let best = card.best?.intValue
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center, spacing: 10) {
                ScoreRing(score: value, wet: range == nil && score?.dryRock == false, size: 48)
                VStack(alignment: .leading, spacing: 1) {
                    titleRow(best.map { BestHourPill(hour: hours[$0], score: scores[$0], isNow: $0 == 0) })
                    meta.font(.system(size: 12)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                    if range == nil, let dry = score?.dryRock { SchoolDryLine(schoolId: school.id, dry: dry) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.leading, 12).padding(.trailing, 8)
            if let range {
                HStack(alignment: .center, spacing: 8) {
                    DayRangeRow(range: range)
                    Spacer(minLength: 4)
                    RainSummaryTag(range: range)
                }
                .padding(.horizontal, 12)
            } else if !scores.isEmpty {
                HourStripCanvas(scores: scores, hours: hours, wind: score, best: best).accessibilityHidden(true)
            }
        }
        .padding(.vertical, 10)
        // Las horas se deslizan hasta el borde de la tarjeta.
        .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
        .floatingCard()
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(isSelected ? Cumbre.terra : Color.clear, lineWidth: 2))
    }

    private func titleRow(_ best: BestHourPill?) -> some View {
        HStack(alignment: .center, spacing: 6) {
            if let best {
                // Si el nombre y la mejor hora no caben juntos, la hora baja a su propia línea.
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 6) { name(lines: 1).fixedSize(); Spacer(minLength: 0); best }
                    VStack(alignment: .leading, spacing: 2) { name(lines: 2); best }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                name(lines: 2).frame(maxWidth: .infinity, alignment: .leading)
            }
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
            .padding(.vertical, -4).padding(.leading, -6)
        }
    }

    private func name(lines: Int) -> some View {
        let kind = SchoolKind(style: school.style)
        return HStack(spacing: 6) {
            Text(school.name).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(lines)
            if !kind.isEmpty { SchoolKindIcons(kind: kind, height: 15) }
        }
    }

    /// «Muy bueno · Granito · 26 km · Viento 9 km/h» (la comunidad si no hay distancia); si sopla fuerte, el viento va resaltado.
    private var meta: Text {
        var parts: [String] = []
        if value != nil { parts.append(Cumbre.scoreLabel(value)) }
        if let r = school.rockType, !r.isEmpty { parts.append(rockLabel(r)) }
        if let km = distanceKm { parts.append("\(km) km") } else if let reg = school.region, !reg.isEmpty { parts.append(regionLabel(reg)) }
        let base = Text(parts.joined(separator: " · "))
        guard range == nil, let wind = score.flatMap({ WindGuide.shared.cardSpeed(hourlyWind: Array($0.hourlyWind.prefix(Self.hours))) }) else { return base }
        let kmh = wind.intValue
        let strong = WindGuide.shared.isStrongSpeed(kmh: Int32(kmh))
        let text = strong ? Text(L("Mucho viento · %@ km/h", kmh)).fontWeight(.bold).foregroundColor(Cumbre.terra) : Text(L("Viento %@ km/h", kmh))
        return parts.isEmpty ? text : base + Text(" · ") + text
    }
}

/// «Mejor: 14 h (88)»; al lector de pantalla se le dice la frase entera.
private struct BestHourPill: View {
    let hour: Int
    let score: Int
    let isNow: Bool
    var body: some View {
        SoftPill(text: isNow ? L("schools_card_best_now_short", score) : L("schools_card_best_at_short", hour, score),
                 fg: Cumbre.terra, bg: Cumbre.terra.opacity(0.14))
            .fixedSize()
            .accessibilityLabel(isNow ? L("schools_card_best_now", score) : L("schools_card_best_at", hour, score))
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
