import SwiftUI
import Shared

/// Los grados, cada uno con su color: se toca uno, o el primero y el último. Qué queda elegido lo decide `GradeSpan`. Gemelo
/// de `GradeSpanPicker.kt`.
struct GradeSpanPicker: View {
    let ladder: [String]
    let span: GradeSpan
    let onTap: (String) -> Void
    private static let columns = 6

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ForEach(rows, id: \.self) { row in
                HStack(spacing: 6) {
                    ForEach(row, id: \.self) { cell($0) }
                    ForEach(row.count..<max(row.count, Self.columns), id: \.self) { _ in Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                }
            }
            Text(L("fl_grade_hint")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// Una fila por número, partida si no cabe.
    private var rows: [[String]] {
        GradeSpan.companion.rows(ladder: ladder).flatMap { row in
            stride(from: 0, to: row.count, by: Self.columns).map { Array(row[$0..<min($0 + Self.columns, row.count)]) }
        }
    }

    private func cell(_ grade: String) -> some View {
        let on = span.has(grade: grade, ladder: ladder)
        let easy = GradeColor.style(grade).dark
        let own = easy ? GradePill.easy : GradeColor.color(grade)
        let shape = RoundedRectangle(cornerRadius: 11, style: .continuous)
        let ink: Color = on ? (easy ? Color.black.opacity(0.8) : Color.white) : Cumbre.ink
        let fill: Color = on ? own : (easy ? Cumbre.paper : own.opacity(0.16))
        return Button { onTap(grade) } label: {
            Text(grade.uppercased()).font(.system(size: 14, weight: .bold)).lineLimit(1).minimumScaleFactor(0.6).foregroundStyle(ink)
                .padding(.horizontal, 2).padding(.vertical, 6).frame(maxWidth: .infinity, minHeight: 40)
                .background(shape.fill(fill)).overlay(shape.strokeBorder(easy ? Cumbre.rule : own, lineWidth: 1)).contentShape(shape)
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// La sección «Grado» de una hoja de filtros: qué hay elegido y las pastillas.
struct GradeSpanSection: View {
    let id: String
    let ladder: [String]
    let span: GradeSpan
    let onTap: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text([L("fl_grade"), span.label].compactMap { $0 }.joined(separator: " · ")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            GradeSpanPicker(ladder: ladder, span: span, onTap: onTap)
        }
        .padding(.top, 14).id(id)
    }
}
