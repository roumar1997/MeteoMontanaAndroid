import SwiftUI

/// Grado en píldora rellena con SU color (el mismo de la app: verde, azul, morado, rojo…). Fuera de una foto el
/// color se adapta al tema (`GradeColor.chip`), y los grados ≤5c+ (blancos) van en arena con texto oscuro para no
/// perderse sobre el papel. Nada si no hay grado.
struct GradePill: View {
    let grade: String?
    var small = false
    var large = false
    /// Si la altura parte la opinión sobre este grado: los dos grados, cada uno con su color.
    var split: GradeSplitInfo? = nil

    /// Hasta 5c+ la línea es blanca en la foto; sobre una tarjeta blanca no se vería, así que la pastilla va en arena.
    static let easy = Color(uiColor: UIColor(rgb: 0xCDC4AF))
    private static let shape = RoundedRectangle(cornerRadius: 9, style: .continuous)

    var body: some View {
        if let split {
            HStack(spacing: 0) {
                pill(split.tall, side: large ? 9 : 6)
                pill(split.short, side: large ? 9 : 6)
            }
            .clipShape(Self.shape).fixedSize()
        } else if let grade, !grade.isEmpty {
            pill(grade, side: large ? 11 : 8).clipShape(Self.shape).fixedSize()
        }
    }

    private func pill(_ g: String, side: CGFloat) -> some View {
        let easy = GradeColor.style(g).dark
        return Text(g.uppercased())
            .font(Cumbre.mono(large ? 12 : (small ? 10 : 11), .bold))
            .foregroundStyle(easy ? Color.black.opacity(0.75) : Color.white)
            .padding(.horizontal, side).padding(.vertical, large ? 6 : 3)
            .background(easy ? Self.easy : GradeColor.chip(g))
    }
}
