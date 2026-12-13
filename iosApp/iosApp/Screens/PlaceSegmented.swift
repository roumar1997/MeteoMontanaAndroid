import SwiftUI

/// Selector de tres con el mismo aspecto que el de «Escuelas | Vías/Bloques» (espejo de PlaceFilterBar de Android).
struct PlaceSegmented: View {
    let options: [String]
    let selected: Int
    let onSelect: (Int) -> Void

    var body: some View {
        HStack(spacing: 2) {
            ForEach(Array(options.enumerated()), id: \.offset) { i, text in
                Button { onSelect(i) } label: {
                    Text(text.uppercased()).font(Cumbre.mono(12, .bold)).lineLimit(1).minimumScaleFactor(0.7)
                        .foregroundStyle(i == selected ? .white : Cumbre.ink2)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(i == selected ? Cumbre.terra : Color.clear, in: RoundedRectangle(cornerRadius: Cumbre.pillRadius - 2))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(3)
        .background(Cumbre.rule.opacity(0.18), in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
        .padding(.horizontal, 12)
    }
}
