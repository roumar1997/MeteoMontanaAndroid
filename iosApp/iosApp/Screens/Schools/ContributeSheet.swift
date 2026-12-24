import SwiftUI

/// Las dos formas de aportar al catálogo, cada una con su porqué. Gemelo de `AportarSheet`.
struct AportarSheet: View {
    var onPiedra: () -> Void
    var onEscuela: () -> Void

    var body: some View {
        FloatingSheet(title: L("contribute_title")) {
            VStack(spacing: 8) {
                OptionCard(icon: "camera", title: L("contribute_block"), detail: L("contribute_block_hint"), action: onPiedra)
                OptionCard(icon: "mappin.and.ellipse", title: L("contribute_school"), detail: L("contribute_school_hint"), action: onEscuela)
            }
            .padding(.top, 8)
        }
    }
}
