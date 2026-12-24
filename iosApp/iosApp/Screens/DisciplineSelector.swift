import SwiftUI

/// Selector de modalidad de la piedra: BLOQUE (BOULDER) o VÍA (ROUTE).
/// Solo en el panel de administración: la ficha de editar usa `StoneKindCard`.
struct DisciplineSelector: View {
    @Binding var selected: String
    var body: some View {
        HStack(spacing: 8) {
            ForEach([("BOULDER", L("BLOQUE")), ("ROUTE", L("VÍA"))], id: \.0) { value, label in
                let on = selected == value
                Button { selected = value } label: {
                    Text(label).font(Cumbre.mono(12, .bold)).tracking(0.6)
                        .foregroundStyle(on ? .white : Cumbre.ink)
                        .frame(maxWidth: .infinity).padding(.vertical, 12)
                        .background(on ? Cumbre.terraFill : Color.clear,
                                    in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
                        .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius)
                            .stroke(on ? Cumbre.terra : Cumbre.rule, lineWidth: 1))
                }.buttonStyle(.plain)
            }
        }
    }
}
