import SwiftUI

/// Un botón de la tarjeta de un punto.
struct PinCardAction {
    let label: String
    let run: () -> Void
}

/// La tarjeta de un punto tocado en el mapa, allí mismo (Álvaro, 2026-12-25): qué es, entrar, cómo llegar y lo que toque. Tocarla
/// también entra. Igual en Escuelas, Vías y bloques, Rocódromos y Quedadas. Gemela de `PinCard.kt`.
struct PinCard<Icon: View>: View {
    let title: String
    let detail: String
    /// Una etiqueta de color: si está seca, si está abierto…
    var tag: (text: String, color: Color)?
    let lat: Double
    let lon: Double
    let open: PinCardAction
    var extra: PinCardAction?
    let onClose: () -> Void
    @ViewBuilder var icon: () -> Icon

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                icon()
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                    if !detail.isEmpty { Text(detail).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
                    if let tag { Text(tag.text).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(tag.color) }
                }
                .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                Button(action: onClose) {
                    Image(systemName: "xmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L("common_close"))
            }
            FlowLayoutView(spacing: 6) {
                pill(open, primary: true)
                pill(PinCardAction(label: L("fl_menu_directions")) { openDirections(lat: lat, lon: lon) })
                if let extra { pill(extra) }
            }
        }
        .padding(.leading, 12).padding(.trailing, 6).padding(.top, 6).padding(.bottom, 10)
        .contentShape(Rectangle()).onTapGesture(perform: open.run)
        .floatingCard().accessibilityIdentifier("pin_card")
    }

    private func pill(_ action: PinCardAction, primary: Bool = false) -> some View {
        Button(action: action.run) {
            Text(action.label).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(primary ? Color.white : Cumbre.ink)
                .padding(.horizontal, 12).padding(.vertical, 9).frame(minHeight: 40)
                .background(primary ? Cumbre.terraFill : Cumbre.paper, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// El dibujo de lo que no lleva nota: un rocódromo, unas quedadas.
struct PinCardIcon: View {
    let image: Image
    let tint: Color
    var body: some View {
        image.renderingMode(.template).resizable().scaledToFit().foregroundStyle(tint).frame(width: 24, height: 24)
            .frame(width: 44, height: 44).background(tint.opacity(0.14), in: Circle())
    }
}
