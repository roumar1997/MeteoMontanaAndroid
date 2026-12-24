import SwiftUI
import Shared

/// Fila por día del tramo: una celda por día con su score (color) y la inicial
/// del día debajo. Los días con lluvia llevan la inicial y el borde en rojo.
struct DayRangeRow: View {
    let range: RangeScore
    var body: some View {
        HStack(spacing: 3) {
            ForEach(Array(range.days.enumerated()), id: \.offset) { _, d in
                let score = Int(d.score)
                VStack(spacing: 2) {
                    Text("\(score)")
                        .font(Cumbre.mono(11, .bold))
                        .foregroundStyle(Cumbre.scoreInk(score))
                        .frame(width: 26, height: 22)
                        .background(Cumbre.score(score).opacity(0.18), in: RoundedRectangle(cornerRadius: 2))
                        .overlay(RoundedRectangle(cornerRadius: 2).stroke(d.rainy ? Cumbre.bad : Cumbre.score(score), lineWidth: 1))
                    Text(dayLetter(d.date))
                        .font(.system(size: 9))
                        .foregroundStyle(d.rainy ? Cumbre.bad : Cumbre.ink2)
                }
            }
        }
    }
}

/// Resumen de lluvia del tramo: qué días llueve (iniciales) + máximo de mm.
struct RainSummaryTag: View {
    let range: RangeScore
    var body: some View {
        VStack(alignment: .trailing, spacing: 2) {
            if range.rainDays == 0 {
                Text(L("school_list_item_v3_sin_lluvia")).font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Cumbre.ok)
            } else {
                let rainy = range.days.filter { $0.rainy }.map { dayLetter($0.date) }.joined(separator: " ")
                Text(L("school_rain_days", rainy)).font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Cumbre.bad)
                if range.maxRainMm > 0 {
                    Text(L("school_rain_max", DecimalsKt.oneDecimal(value: range.maxRainMm, lang: LanguageManager.shared.effectiveCode)))
                        .font(.system(size: 11)).foregroundStyle(Cumbre.ink2)
                }
            }
        }
    }
}

/// Inicial del día en el idioma de la app (la regla vive en shared).
private func dayLetter(_ iso: String) -> String { DayLetters.shared.of(iso: iso, lang: LanguageManager.shared.effectiveCode) }

struct SkeletonRow: View {
    var body: some View {
        let tone = Cumbre.ink3.opacity(0.12)
        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 2).fill(tone).frame(width: 64, height: 72)
            VStack(alignment: .leading, spacing: 6) {
                RoundedRectangle(cornerRadius: 2).fill(tone).frame(width: 160, height: 16)
                RoundedRectangle(cornerRadius: 2).fill(tone).frame(width: 110, height: 12)
                RoundedRectangle(cornerRadius: 2).fill(tone).frame(height: 14)
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 12)
    }
}
