import SwiftUI
import Shared

/// Una columna del gráfico: lo que mide, de qué color y qué pone debajo.
struct ChartColumn: Identifiable {
    let key: String
    let label: String
    let count: Int
    let color: Color
    var id: String { key }

    init(key: String, label: String, count: Int, color: Color) { self.key = key; self.label = label; self.count = count; self.color = color }
    /// «≤5+» para todo lo fácil.
    init(_ g: GradeColumn) {
        self.init(key: g.key, label: g.key == ClimbCharts.shared.EASY ? "≤5+" : g.key.uppercased(), count: Int(g.count), color: gradeBarColor(g.key))
    }
}

/// El color de un grado en gráficos y barras; los fáciles, hueso (en blanco no se verían).
func gradeBarColor(_ grade: String?) -> Color {
    let s = GradeColor.chipStyle(grade)
    return s.dark ? GradePill.easy : s.stroke
}

/// Columnas que se pueden tocar. La elegida lleva detrás una banda; a cero, una raya. Si no caben, se desliza.
struct ColumnChart: View {
    let columns: [ChartColumn]
    let selected: String?
    var fade = false
    let onSelect: (String) -> Void

    var body: some View {
        let top = max(1, columns.map(\.count).max() ?? 1)
        GeometryReader { g in
            let slot = max(26, g.size.width / CGFloat(max(1, columns.count)))
            // Con el gráfico deslizable se empieza por el final: lo más duro es lo que más se mira.
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 0) { ForEach(columns) { column($0, top: top).frame(width: slot, height: 126) } }
            }
            .defaultScrollAnchor(.trailing)
        }
        .frame(height: 126)
    }

    private func column(_ c: ChartColumn, top: Int) -> some View {
        let on = c.key == selected
        let height: CGFloat = c.count == 0 ? 2 : max(5, CGFloat(c.count) * 78 / CGFloat(top))
        let color = c.count == 0 ? Cumbre.rule : c.color.opacity(fade && !on ? 0.45 : 1)
        return Button { onSelect(c.key) } label: {
            VStack(spacing: 0) {
                Spacer(minLength: 0)
                if c.count > 0 { text("\(c.count)", .semibold, Cumbre.ink) }
                GeometryReader { g in
                    UnevenRoundedRectangle(topLeadingRadius: 5, bottomLeadingRadius: 1, bottomTrailingRadius: 1, topTrailingRadius: 5).fill(color)
                        .frame(width: g.size.width * 0.72).frame(maxWidth: .infinity)
                }
                .frame(height: height).padding(.top, 4).padding(.bottom, 5)
                text(c.label, on ? .bold : .medium, on ? Cumbre.ink : Cumbre.ink2)
            }
            .padding(.bottom, 6).background(on ? Cumbre.paper : .clear, in: RoundedRectangle(cornerRadius: 10)).padding(.horizontal, 1.5)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(c.count == 0).accessibilityLabel("\(c.label): \(c.count)").accessibilityAddTraits(on ? .isSelected : [])
    }

    private func text(_ s: String, _ weight: Font.Weight, _ color: Color) -> some View {
        Text(s).font(.system(size: 11, weight: weight)).foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.6)
    }
}

/// Los doce meses de `year`, con su inicial debajo.
struct MonthChart: View {
    let counts: [Int]
    let year: String
    let selected: String?
    let onSelect: (String) -> Void

    static func key(_ year: String, _ index: Int) -> String { year + String(format: "-%02d", index + 1) }
    static func initial(_ index: Int) -> String {
        let names = CalendarLabels.monthsShort()
        return names.indices.contains(index) ? names[index].prefix(1).uppercased() : ""
    }

    var body: some View {
        ColumnChart(columns: counts.enumerated().map { i, n in ChartColumn(key: Self.key(year, i), label: Self.initial(i), count: n, color: Cumbre.terra) },
                    selected: selected, fade: true, onSelect: onSelect)
            .padding(.top, 4)
    }
}

/// Barra fina y redonda de cuánto es algo respecto a lo que más hay.
struct ShareBar: View {
    let part: Int
    let top: Int
    let color: Color
    /// Las presas blancas y las negras no se distinguirían de la tarjeta.
    var edge = false
    var body: some View {
        GeometryReader { g in
            Capsule().fill(Cumbre.paper)
            if part > 0 {
                Capsule().fill(color).overlay { if edge { Capsule().strokeBorder(Cumbre.ink2.opacity(0.5), lineWidth: 1) } }
                    .frame(width: g.size.width * min(1, max(0.03, CGFloat(part) / CGFloat(max(1, top)))))
            }
        }
        .frame(height: 6).accessibilityHidden(true)
    }
}
