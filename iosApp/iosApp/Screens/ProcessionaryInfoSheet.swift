import SwiftUI

/// Silueta de oruga peluda en diagonal (cabeza oscura abajo, cola arriba, con
/// pelillos de punta en abanico) — dibujo elegido por Álvaro de una lámina de
/// referencia de 16 poses (2026-09-05, "usa la 1"). Espejo exacto de
/// ProcessionaryIcon en Android.
struct ProcessionaryIcon: View {
    var tint: Color

    var body: some View {
        Canvas { context, size in
            let s = size.width / 64
            // Segmentos del cuerpo (de la cabeza hacia la cola), en un espacio de 64x64.
            let segs: [(CGPoint, CGFloat)] = [
                (CGPoint(x: 15.7, y: 39.2), 7.4),
                (CGPoint(x: 21.5, y: 33.2), 6.9),
                (CGPoint(x: 27.9, y: 27.7), 6.4),
                (CGPoint(x: 34.1, y: 23.5), 5.9),
                (CGPoint(x: 40.4, y: 20.2), 5.4),
                (CGPoint(x: 47.4, y: 17.6), 4.9),
                (CGPoint(x: 54.0, y: 16.0), 4.4)
            ]
            let headCenter = CGPoint(x: 10, y: 46)
            let headRadius: CGFloat = 8.4

            // Cuerpo: cápsulas superpuestas, más gruesas cerca de la cabeza.
            for (pt, r) in segs {
                let c = CGPoint(x: pt.x * s, y: pt.y * s)
                let dot = Path(ellipseIn: CGRect(x: c.x - r * s, y: c.y - r * s, width: r * s * 2, height: r * s * 2))
                context.fill(dot, with: .color(tint))
            }

            // Pelillos de punta: 3 por segmento, en abanico hacia arriba.
            for (pt, r) in segs {
                let cx = pt.x * s
                let cy = (pt.y - r * 0.6) * s
                let len = r * 1.7 * s
                for degFromUp: Double in [-35, -8, 20] {
                    let angle = (degFromUp - 90) * .pi / 180
                    let dx = len * cos(angle)
                    let dy = len * sin(angle)
                    var spike = Path()
                    spike.move(to: CGPoint(x: cx, y: cy))
                    spike.addLine(to: CGPoint(x: cx + dx, y: cy + dy))
                    context.stroke(spike, with: .color(tint), style: StrokeStyle(lineWidth: 1.2 * s, lineCap: .round))
                }
            }

            // Cabeza oscura + un par de patitas.
            let hc = CGPoint(x: headCenter.x * s, y: headCenter.y * s)
            let head = Path(ellipseIn: CGRect(x: hc.x - headRadius * s, y: hc.y - headRadius * s, width: headRadius * s * 2, height: headRadius * s * 2))
            context.fill(head, with: .color(tint))
            var leg1 = Path(); leg1.move(to: CGPoint(x: hc.x - 1 * s, y: hc.y + 7 * s)); leg1.addLine(to: CGPoint(x: hc.x - 4 * s, y: hc.y + 12 * s))
            context.stroke(leg1, with: .color(tint), style: StrokeStyle(lineWidth: 1.3 * s, lineCap: .round))
            var leg2 = Path(); leg2.move(to: CGPoint(x: hc.x + 3 * s, y: hc.y + 7 * s)); leg2.addLine(to: CGPoint(x: hc.x + 2 * s, y: hc.y + 13 * s))
            context.stroke(leg2, with: .color(tint), style: StrokeStyle(lineWidth: 1.3 * s, lineCap: .round))
        }
    }
}

/// Hoja de "🐛 Procesionaria del pino" — espejo exacto de
/// ProcessionaryInfoSheet.kt de Android. Sin datos fiables de dónde hay
/// pinos, la única señal real es que alguien la haya visto.
///
/// Observa el ViewModel directamente (en vez de recibir Bools sueltos por
/// parámetro): `.sheet(isPresented:)` construye este `body` de nuevo en cada
/// cambio de un `@Published` que la vista observa, pero solo si algo dentro
/// del propio sheet está suscrito a ese cambio — un `let` capturado al abrir
/// no se entera. Con `@ObservedObject` sí (Álvaro, 2026-09-05: "no os cuenta
/// cuando pulsas... si no recargas no se ve").
struct ProcessionaryInfoSheet: View {
    @ObservedObject var vm: SchoolDetailViewModel
    let onConfirm: () -> Void
    let onRetract: () -> Void
    let onActiveNow: () -> Void
    let onClearActiveNow: () -> Void

    var body: some View {
        FloatingSheet(title: L("processionary_info_sheet_v2_procesionaria_del_pino"), subtitle: L("processionary_info_sheet_v2_epoca_habitual_de_diciembre_a")) {
            VStack(alignment: .leading, spacing: 10) {
                // Lo primero que hay que poder pulsar, sin desplazarse.
                mark("processionary_info_sheet_si_que_hay_en", on: vm.hasKnownProcessionary) { vm.hasKnownProcessionary ? onRetract() : onConfirm() }
                mark("processionary_info_sheet_v2_las_he_visto_antes_de_2", on: vm.processionaryActiveNowSet) {
                    vm.processionaryActiveNowSet ? onClearActiveNow() : onActiveNow()
                }
                if vm.hasKnownProcessionary {
                    Text(L("processionary_info_sheet_v2_confirmado_gracias_por_avisar")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
                }
                if vm.processionaryAlertActive {
                    Text(L("processionary_info_sheet_v2_en_esta_escuela_ya_se")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.bad)
                        .padding(12).frame(maxWidth: .infinity, alignment: .leading).background(Cumbre.bad.opacity(0.12), in: RoundedRectangle(cornerRadius: 14))
                } else if vm.hasKnownProcessionary { SheetNote(L("processionary_info_sheet_v2_aqui_se_han_visto_otros")) }
                SheetNote(L("processionary_info_sheet_v2_si_que_hay_en_este"))
                Text(L("processionary_info_sheet_v2_son_las_orugas_del_pino")).font(.system(size: 15)).foregroundStyle(Cumbre.ink)
                SheetNote(L("processionary_info_sheet_v2_no_hay_ningun_mapa_fiable"))
                if !vm.processionaryAlertActive { SheetNote(L("processionary_info_sheet_v2_las_he_visto_antes_de")) }
            }
            .fixedSize(horizontal: false, vertical: true)
        }
    }

    /// Relleno y con su ✓ cuando está marcado: que se note sin leer.
    private func mark(_ key: String, on: Bool, action: @escaping () -> Void) -> some View {
        WideButton(L(key), look: on ? .primary : .soft, icon: on ? "checkmark" : nil, action: action)
    }
}
