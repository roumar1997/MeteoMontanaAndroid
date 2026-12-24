import SwiftUI
import Shared

/// Título, nivel e insignias de una persona (`uid` nil = las mías).
@MainActor
final class RewardsModel: ObservableObject {
    @Published var rewards: UserRewards?
    private let c = AppDependencies.shared.container

    /// No se ha podido traer o guardar.
    @Published private(set) var failed = false

    func load(uid: String?) async {
        failed = false
        // Un fallo no borra lo que ya se veía.
        do { rewards = try await (uid == nil ? c.getMyRewards.invoke() : c.getUserRewards.invoke(uid: uid ?? "")) } catch { failed = rewards == nil }
    }

    func update(climberType: String?, titleLevel: Int?, featured: String? = nil, titleHidden: Bool? = nil) async {
        failed = false
        do {
            let r = try await c.updateMyRewards.invoke(climberType: climberType, titleLevel: titleLevel.map { KotlinInt(int: Int32($0)) },
                                                       featuredAchievement: featured, titleHidden: titleHidden.map { KotlinBoolean(bool: $0) })
            rewards = r
            UserBadgeStore.shared.refresh(r.uid)   // la aureola sigue al título elegido
        } catch { failed = true }
    }
}

func rewardTitle(_ level: Int) -> String {
    switch level {
    case 0: return L("Aspirante")
    case 1: return L("Primer Agarre")
    case 5: return L("Abrecaminos")
    case 10: return L("Cartógrafo de Roca")
    case 15: return L("Rastreador de Sectores")
    case 20: return L("Guardián de la Roca")
    case 25: return L("Señor de los Topos")
    case 30: return L("Domador de Muros")
    case 35: return L("Tejedor de Caminos")
    case 40: return L("Sabio de la Roca")
    case 45: return L("Viento de Granito")
    default: return L("Señor de la Cumbre")
    }
}

/// Cada título tiene su color y su icono (Álvaro, 2026-10-18: «que cada título tenga su propio estilo»).
func rewardStyle(_ level: Int) -> (color: Color, symbol: String) {
    switch level {
    case 0: return (Color(red: 0.45, green: 0.47, blue: 0.5), "leaf.fill")
    case 1: return (Color(red: 0.80, green: 0.36, blue: 0.20), "hand.raised.fill")
    case 5: return (Color(red: 0.20, green: 0.55, blue: 0.30), "figure.hiking")
    case 10: return (Color(red: 0.16, green: 0.45, blue: 0.75), "map.fill")
    case 15: return (Color(red: 0.05, green: 0.55, blue: 0.55), "scope")
    case 20: return (Color(red: 0.36, green: 0.35, blue: 0.62), "shield.fill")
    case 25: return (Color(red: 0.85, green: 0.48, blue: 0.10), "scribble.variable")
    case 30: return (Color(red: 0.72, green: 0.18, blue: 0.22), "mountain.2.fill")
    case 35: return (Color(red: 0.27, green: 0.31, blue: 0.70), "point.3.connected.trianglepath.dotted")
    case 40: return (Color(red: 0.55, green: 0.25, blue: 0.62), "book.fill")
    case 45: return (Color(red: 0.30, green: 0.45, blue: 0.55), "wind")
    default: return (Color(red: 0.72, green: 0.53, blue: 0.04), "crown.fill")
    }
}

/// «#RRGGBB» → Color (nil si no es válido).
func colorFromHex(_ hex: String?) -> Color? {
    guard var h = hex?.trimmingCharacters(in: .whitespaces), h.hasPrefix("#"), h.count == 7 else { return nil }
    h.removeFirst()
    guard let v = Int(h, radix: 16) else { return nil }
    return Color(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255)
}

/// Color → «#RRGGBB» (para guardar el que se elige en el selector).
func hexFromColor(_ color: Color) -> String {
    var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
    UIColor(color).getRed(&r, green: &g, blue: &b, alpha: &a)
    return String(format: "#%02X%02X%02X", Int(round(max(0, min(1, r)) * 255)), Int(round(max(0, min(1, g)) * 255)),
                  Int(round(max(0, min(1, b)) * 255)))
}

/// Título especial puesto por un admin (p. ej. «Reina Hada»): brilla como «Señor de la Cumbre», con destellos y borde,
/// pero en el color que eligió el admin (Álvaro, 2026-10-19).
struct SpecialTitleView: View {
    let text: String
    let colorHex: String?
    @State private var shine = false

    var body: some View {
        let base = colorFromHex(colorHex) ?? Color(red: 0.72, green: 0.53, blue: 0.04)
        let colors = [base.opacity(0.75), base, Color.white.opacity(0.9), base, base.opacity(0.75)]
        let g = LinearGradient(colors: colors, startPoint: shine ? .trailing : .leading,
                               endPoint: shine ? UnitPoint(x: 2, y: 1) : UnitPoint(x: 1, y: 1))
        HStack(spacing: 8) {
            Text("✦").font(.system(size: 14)).foregroundStyle(g)
            Text(text).font(.system(size: 20, weight: .bold)).foregroundStyle(g)
                .shadow(color: base.opacity(0.55), radius: 8)
                .lineLimit(1).minimumScaleFactor(0.6)
            Text("✦").font(.system(size: 14)).foregroundStyle(g)
        }
        .padding(.horizontal, 16).padding(.vertical, 7)
        .overlay(Capsule().stroke(g, lineWidth: 1.5))
        .onAppear { withAnimation(.linear(duration: 2.6).repeatForever(autoreverses: true)) { shine = true } }
    }
}
