import SwiftUI

// Hojas del rediseño: la que mide lo que lleva dentro, sus filas, la de confirmar y la de filtros. Gemelo de
// `FloatingSheet.kt`, `ConfirmSheet.kt`, `SheetField.kt` y `FloatingFilterSheet.kt`.

struct SheetHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value += nextValue() }
}

extension View {
    /// Suma su alto al de la hoja.
    func countsForSheet() -> some View {
        background(GeometryReader { Color.clear.preference(key: SheetHeightKey.self, value: $0.size.height) })
    }

    /// La hoja mide lo que ocupa su contenido, con el papel de la app y las esquinas del rediseño.
    func fittedSheet(_ height: Binding<CGFloat>) -> some View {
        onPreferenceChange(SheetHeightKey.self) { h in if abs(h - height.wrappedValue) > 1 { height.wrappedValue = h } }
            .presentationDetents(height.wrappedValue > 0 ? [.height(height.wrappedValue)] : [.medium])
            .presentationCornerRadius(24)
            .presentationBackground(Cumbre.bg)
            .presentationDragIndicator(.hidden)
    }
}

/// Hoja que sube desde abajo: título y lo que sea. La usan los menús, las capas del mapa y las fichas cortas.
struct FloatingSheet<Content: View, Footer: View>: View {
    let title: String
    var subtitle: String?
    @ViewBuilder var content: () -> Content
    /// Lo que se queda fijo abajo (escribir, guardar); sube con el teclado.
    @ViewBuilder var footer: () -> Footer
    @State private var height: CGFloat = 0

    var body: some View {
        let hasFooter = Footer.self != EmptyView.self
        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).padding(.bottom, 4)
                        .accessibilityAddTraits(.isHeader)
                    if let subtitle, !subtitle.isEmpty { SheetNote(subtitle) }
                    content()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16).padding(.top, 20).padding(.bottom, hasFooter ? 8 : 16)
                .countsForSheet()
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDismissesKeyboard(.interactively)
            if hasFooter { footer().padding(.horizontal, 16).padding(.bottom, 14).countsForSheet() }
        }
        .fittedSheet($height)
    }
}

extension FloatingSheet where Footer == EmptyView {
    init(title: String, subtitle: String? = nil, @ViewBuilder content: @escaping () -> Content) {
        self.init(title: title, subtitle: subtitle, content: content, footer: { EmptyView() })
    }
}

/// Texto menudo dentro de una hoja.
struct SheetNote: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
            .padding(.bottom, 6)
    }
}

/// Una fila de la hoja: icono, qué hace y, a la derecha, un dato corto; si no cabe al lado, el dato baja de línea.
struct SheetAction<Trailing: View>: View {
    let icon: String
    let label: String
    var detail: String?
    var tint: Color = Cumbre.terra
    let action: () -> Void
    @ViewBuilder var trailing: () -> Trailing

    var body: some View {
        Button(action: action) {
            VStack(spacing: 0) {
                HStack(spacing: 14) {
                    Image(systemName: icon).font(.system(size: 18)).foregroundStyle(tint).frame(width: 24)
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 8) { name.lineLimit(1); Spacer(minLength: 0); value }
                        VStack(alignment: .leading, spacing: 1) { name; value }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    trailing()
                }
                .padding(.vertical, 8).frame(minHeight: 48)
                Rectangle().fill(Cumbre.rule).frame(height: 1)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var name: some View { Text(label).font(.system(size: 15.5)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading) }
    @ViewBuilder private var value: some View {
        if let detail { Text(detail).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.leading) }
    }
}

extension SheetAction where Trailing == EmptyView {
    init(icon: String, label: String, detail: String? = nil, tint: Color = Cumbre.terra, action: @escaping () -> Void) {
        self.init(icon: icon, label: label, detail: detail, tint: tint, action: action, trailing: { EmptyView() })
    }
}

/// Fila que se enciende y se apaga, con su marca redonda a la derecha.
struct SheetToggle: View {
    let icon: String
    let label: String
    let on: Bool
    let action: () -> Void
    var body: some View {
        SheetAction(icon: icon, label: label, action: action) {
            Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.system(size: 21)).foregroundStyle(on ? Cumbre.terra : Cumbre.ink2)
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Cómo se ve un `WideButton`: lo principal, algo secundario o algo que no se deshace.
enum WideButtonLook { case primary, soft, danger }

/// Botón ancho del pie de una página o de una hoja.
struct WideButton: View {
    let label: String
    var look: WideButtonLook = .primary
    var enabled = true
    var icon: String?
    let action: () -> Void
    init(_ label: String, look: WideButtonLook = .primary, enabled: Bool = true, icon: String? = nil, action: @escaping () -> Void) {
        self.label = label; self.look = look; self.enabled = enabled; self.icon = icon; self.action = action
    }

    private var fill: Color {
        switch look {
        case .primary: return Cumbre.terraFill
        case .soft: return Cumbre.paper
        case .danger: return Cumbre.bad.opacity(0.14)
        }
    }
    private var ink: Color {
        switch look {
        case .primary: return .white
        case .soft: return Cumbre.ink
        case .danger: return Cumbre.bad
        }
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 7) {
                if let icon { Image(systemName: icon).font(.system(size: 16, weight: .medium)) }
                Text(label).font(.system(size: 15, weight: .semibold)).multilineTextAlignment(.center)
            }
            .foregroundStyle(enabled ? ink : Cumbre.ink2).padding(.horizontal, 14).padding(.vertical, 11)
            .frame(maxWidth: .infinity, minHeight: 46)
            .background(enabled ? fill : Cumbre.paper, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(WideButtonStyle()).disabled(!enabled)
    }
}

/// Apagado solo se aclara el fondo: con el estilo de serie el texto dejaba de leerse.
/// `.plain` aclara por su cuenta lo apagado, y el texto dejaba de leerse.
struct WideButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View { configuration.label.opacity(configuration.isPressed ? 0.7 : 1) }
}

/// Preguntar antes de algo que no se deshace. Cerrar la hoja es decir que no.
struct ConfirmSheet: View {
    let title: String
    let text: String
    let confirm: String
    let onConfirm: () -> Void
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        FloatingSheet(title: title) { SheetNote(text) } footer: {
            WideButton(confirm, look: .danger) { dismiss(); onConfirm() }
        }
    }
}

extension Binding where Value == String {
    /// Lo escrito, sin pasar de lo que cabe. Entra primero entero y se corta después: si el valor no cambiara, el campo no se enteraría
    /// y seguiría enseñando lo que sobra.
    func limited(_ cut: @escaping (String) -> String) -> Binding<String> {
        Binding(get: { wrappedValue }, set: { typed in
            wrappedValue = typed
            let fits = cut(typed)
            if fits != typed { DispatchQueue.main.async { wrappedValue = fits } }
        })
    }
}

/// Campo de texto en píldora, como todos los de las hojas.
struct SheetField<Leading: View, Trailing: View>: View {
    @Binding var text: String
    let hint: String
    var maxLines = 1
    var onCard = false
    @ViewBuilder var leading: () -> Leading
    @ViewBuilder var trailing: () -> Trailing
    var body: some View {
        HStack(spacing: 8) {
            leading()
            TextField("", text: $text, prompt: Text(hint).foregroundStyle(Cumbre.ink3), axis: maxLines > 1 ? .vertical : .horizontal)
                .lineLimit(1...maxLines).font(.system(size: 15)).foregroundStyle(Cumbre.ink).padding(.vertical, 10)
            trailing()
        }
        .padding(.leading, 16).padding(.trailing, Trailing.self == EmptyView.self ? 16 : 4).frame(minHeight: 46)
        .background(onCard ? Cumbre.cardBg : Cumbre.paper, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
}

extension SheetField where Leading == EmptyView, Trailing == EmptyView {
    init(_ hint: String, text: Binding<String>, maxLines: Int = 1, onCard: Bool = false) {
        self.init(text: text, hint: hint, maxLines: maxLines, onCard: onCard, leading: { EmptyView() }, trailing: { EmptyView() })
    }
}

/// El interruptor de la app: terracota encendido, gris apagado.
struct CumbreSwitch: View {
    @Binding var on: Bool
    var body: some View { Toggle("", isOn: $on).labelsHidden().tint(Cumbre.terraFill) }
}
