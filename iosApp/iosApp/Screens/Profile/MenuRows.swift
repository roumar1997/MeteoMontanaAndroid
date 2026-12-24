import SwiftUI

/// Tarjeta de filas que se tocan.
struct MenuCard<Content: View>: View {
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(spacing: 0) { content() }.padding(.horizontal, 14).padding(.vertical, 4).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }
}

/// El nombre de un grupo de tarjetas, fuera de ellas.
struct MenuTitle: View {
    let text: String
    var note: String?
    init(_ text: String, note: String? = nil) { self.text = text; self.note = note }
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(text).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).accessibilityAddTraits(.isHeader)
            if let note { Text(note).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 4).padding(.top, 6)
    }
}

/// Icono, qué es, un dato corto y a dónde lleva.
struct MenuRow<Trailing: View>: View {
    let icon: String
    let label: String
    var detail: String?
    var tint: Color = Cumbre.terra
    var labelColor: Color = Cumbre.ink
    let action: () -> Void
    @ViewBuilder let trailing: () -> Trailing

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.system(size: 17)).foregroundStyle(tint).frame(width: 24)
                // El dato va a la derecha si caben los dos; si no, debajo.
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 12) { name.lineLimit(1).frame(maxWidth: .infinity, alignment: .leading); note.lineLimit(1) }
                    VStack(alignment: .leading, spacing: 2) { name; note }.frame(maxWidth: .infinity, alignment: .leading)
                }
                trailing()
            }
            .padding(.vertical, 6).frame(minHeight: 50).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var name: some View { Text(label).font(.system(size: 15, weight: .semibold)).foregroundStyle(labelColor).multilineTextAlignment(.leading) }
    @ViewBuilder private var note: some View { if let detail { Text(detail).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.leading) } }
}

extension MenuRow where Trailing == MenuChevron {
    init(icon: String, label: String, detail: String? = nil, action: @escaping () -> Void) {
        self.init(icon: icon, label: label, detail: detail, action: action, trailing: { MenuChevron() })
    }
}

extension MenuRow where Trailing == MenuMark {
    /// Una de la lista, elegida o no.
    init(icon: String, label: String, detail: String? = nil, tint: Color = Cumbre.terra, labelColor: Color = Cumbre.ink, on: Bool, action: @escaping () -> Void) {
        self.init(icon: icon, label: label, detail: detail, tint: tint, labelColor: labelColor, action: action, trailing: { MenuMark(on: on) })
    }
}

struct MenuChevron: View {
    var body: some View { Image(systemName: "chevron.right").font(.system(size: 13)).foregroundStyle(Cumbre.ink2).accessibilityHidden(true) }
}

struct MenuMark: View {
    let on: Bool
    var body: some View {
        Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.system(size: 19)).foregroundStyle(on ? Cumbre.terra : Cumbre.rule)
            .accessibilityLabel("").accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Algo que se enciende o se apaga: qué es, cuándo pasa y el interruptor.
struct SwitchRow: View {
    let title: String
    let detail: String
    let on: Bool
    let onChange: (Bool) -> Void
    init(_ title: String, _ detail: String, _ on: Bool, onChange: @escaping (Bool) -> Void) { self.title = title; self.detail = detail; self.on = on; self.onChange = onChange }
    var body: some View {
        Toggle(isOn: Binding(get: { on }, set: onChange)) { TwoLines(title, detail) }.tint(Cumbre.terraFill).frame(minHeight: 56)
    }
}
