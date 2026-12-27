import SwiftUI
import UIKit

/// Chips "Topográfico / Satélite" para superponer sobre cualquier mapa (espejo
/// de los chips de Android). El padre mantiene el @State y lo pasa a MapLibreView.
struct MapStyleChips: View {
    @Binding var selection: MapStyleKind
    var body: some View {
        HStack(spacing: 6) {
            ForEach(MapStyleKind.allCases, id: \.self) { kind in
                let on = selection == kind
                Button { selection = kind } label: {
                    Text(kind.label)
                        .font(Cumbre.mono(11, .bold)).tracking(0.4)
                        .foregroundStyle(on ? Color.black : .white)
                        .padding(.horizontal, 10).padding(.vertical, 6)
                        .background(on ? Color.white : Color.black.opacity(0.55))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(8)
    }
}

extension UIColor {
    /// Clave estable por color. INCLUYE el alfa: el filtro de grado atenúa los
    /// pines fuera de rango (mismo RGB, distinto alfa) — sin el alfa aquí, la
    /// caché de iconos daba la misma clave y el pin no se repintaba al filtrar.
    var hexKey: String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        getRed(&r, green: &g, blue: &b, alpha: &a)
        return String(format: "%02X%02X%02X%02X",
                      Int(r * 255), Int(g * 255), Int(b * 255), Int(a * 255))
    }
}
