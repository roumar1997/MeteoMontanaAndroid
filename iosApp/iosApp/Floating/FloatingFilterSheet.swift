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
    @State private var height: CGFloat = 0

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
            .frame(minHeight: 38).padding(.leading, 16).padding(.trailing, 8).padding(.top, 14).padding(.bottom, 4).countsForSheet()
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) { content() }
                        .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 16).padding(.bottom, 8).countsForSheet()
                }
                .scrollBounceBehavior(.basedOnSize)
                .task {
                    guard let focus else { return }
                    try? await Task.sleep(nanoseconds: 350_000_000)
                    withAnimation { proxy.scrollTo(focus, anchor: .top) }
                }
            }
            WideButton(resultLabel) { dismiss() }.padding(.horizontal, 16).padding(.vertical, 12).countsForSheet()
        }
        // Tan alta como lo que lleva dentro; si no cabe en la pantalla, se desplaza.
        .fittedSheet($height)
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
