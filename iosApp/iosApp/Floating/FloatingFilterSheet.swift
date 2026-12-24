import SwiftUI

// La ÚNICA hoja de filtros de la app (escuelas, vías, rocódromos, quedadas): secciones con pastillas y, siempre a la
// vista, el botón que dice cuántos resultados hay con lo elegido. Gemelo de `FloatingFilterSheet.kt`.

struct FloatingFilterSheet<Content: View>: View {
    var title = L("fl_filters")
    let resultLabel: String
    let canClear: Bool
    let onClear: () -> Void
    /// Id de la sección por la que se entra (tocando su chip).
    var focus: String?
    @ViewBuilder var content: () -> Content
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
                Spacer()
                if canClear {
                    Button(action: onClear) {
                        Text(L("fl_filters_clear")).font(.system(size: 14)).foregroundStyle(Cumbre.terra).padding(10)
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(minHeight: 38).padding(.leading, 16).padding(.trailing, 8).padding(.top, 14).padding(.bottom, 4)
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) { content() }
                        .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 16).padding(.bottom, 8)
                }
                .scrollBounceBehavior(.basedOnSize)
                .task {
                    guard let focus else { return }
                    try? await Task.sleep(nanoseconds: 350_000_000)
                    withAnimation { proxy.scrollTo(focus, anchor: .top) }
                }
            }
            WideButton(resultLabel) { dismiss() }.padding(.horizontal, 16).padding(.vertical, 12)
        }
        .presentationDetents([.fraction(0.72), .large])
        .presentationCornerRadius(24).presentationBackground(Cumbre.bg).presentationDragIndicator(.hidden)
    }
}

/// Sección de la hoja: rótulo y sus pastillas, que saltan de línea si no caben.
struct FilterSection<Content: View>: View {
    let id: String
    let title: String
    @ViewBuilder var content: () -> Content
    init(_ id: String, _ title: String, @ViewBuilder content: @escaping () -> Content) {
        self.id = id; self.title = title; self.content = content
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(title).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            FlowLayoutView(spacing: 6) { content() }
        }
        .padding(.top, 14).id(id)
    }
}

/// Pastilla de elección dentro de una hoja o de una tarjeta.
struct ChoicePill: View {
    let label: String
    let selected: Bool
    let action: () -> Void
    /// Ocupa todo su hueco (en filas de pastillas iguales).
    var wide = false
    init(_ label: String, _ selected: Bool, wide: Bool = false, action: @escaping () -> Void) {
        self.label = label; self.selected = selected; self.wide = wide; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Text(label).font(.system(size: 13, weight: .semibold)).lineLimit(1)
                .foregroundStyle(selected ? .white : Cumbre.ink2)
                .padding(.horizontal, wide ? 6 : 14).padding(.vertical, 8).frame(maxWidth: wide ? .infinity : nil, minHeight: 36)
                .background(selected ? Cumbre.terraFill : Cumbre.paper, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// Tramo de grados con dos tiradores sobre la escala de colores de la app. `from` y `to` son posiciones de `colors`; lo
/// de fuera del tramo se apaga. El cambio se avisa al soltar.
struct GradeRangeBar: View {
    let colors: [Color]
    let from: Int
    let to: Int
    let onChange: (Int, Int) -> Void
    @State private var drag: (lo: Int, hi: Int)?

    var body: some View {
        let last = max(colors.count - 1, 1)
        let lo = drag?.lo ?? from
        let hi = drag?.hi ?? to
        GeometryReader { geo in
            let span = geo.size.width - 28
            ZStack(alignment: .leading) {
                HStack(spacing: 0) {
                    ForEach(colors.indices, id: \.self) { i in colors[i].opacity((lo...hi).contains(i) ? 1 : 0.22) }
                }
                .frame(height: 10).clipShape(RoundedRectangle(cornerRadius: 5))
                thumb(L("fl_grade_min"), at: lo, span: span, last: last) { i in drag = (min(i, hi), hi) }
                thumb(L("fl_grade_max"), at: hi, span: span, last: last) { i in drag = (lo, max(i, lo)) }
            }
            .frame(maxHeight: .infinity).coordinateSpace(name: "grades")
        }
        .frame(height: 44)
    }

    private func thumb(_ label: String, at index: Int, span: CGFloat, last: Int, move: @escaping (Int) -> Void) -> some View {
        Circle().fill(Cumbre.terraFill).frame(width: 28, height: 28)
            .overlay(Circle().fill(.white).frame(width: 22, height: 22)).shadow(color: .black.opacity(0.25), radius: 3, y: 1)
            .offset(x: span * CGFloat(index) / CGFloat(last))
            .gesture(DragGesture(minimumDistance: 0, coordinateSpace: .named("grades"))
                .onChanged { g in
                    let p = (g.location.x - 14) / max(span, 1) * CGFloat(last)
                    move(min(last, max(0, Int(p.rounded()))))
                }
                .onEnded { _ in if let d = drag { onChange(d.lo, d.hi) }; drag = nil })
            .accessibilityLabel(label)
            .accessibilityAdjustableAction { dir in
                move(min(last, max(0, index + (dir == .increment ? 1 : -1))))
                if let d = drag { onChange(d.lo, d.hi) }
                drag = nil
            }
    }
}
