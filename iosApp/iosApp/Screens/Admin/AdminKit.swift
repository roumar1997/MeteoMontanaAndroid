import SwiftUI

// Piezas del panel de administración (solo iOS): la pantalla con su cabecera, las tarjetas de filas y las etiquetas.

/// Una pantalla del panel: cabecera flotante y lo que lleve, deslizándose. `help` = la guía que abre el «?».
struct AdminScreen<Content: View>: View {
    let title: String
    var help: String?
    var refresh: (() async -> Void)?
    @ViewBuilder var content: () -> Content

    var body: some View {
        Group {
            if let refresh { scroll.refreshable { await refresh() } } else { scroll }
        }
        .adminPage(title, help: help)
    }

    private var scroll: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) { content() }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, Floating.side).padding(.top, 6).padding(.bottom, Floating.bubbleRoom)
        }
        .scrollDismissesKeyboard(.interactively)
    }
}

extension View {
    /// La cabecera flotante de la app: volver, el título y, si hace falta, la ayuda o una acción. Vale igual para lo que se
    /// apila (se vuelve también con el gesto) y para lo que sube como hoja.
    func adminPage(_ title: String, help: String? = nil, action: String? = nil, enabled: Bool = true, onAction: @escaping () -> Void = {}) -> some View {
        modifier(AdminPage(title: title, help: help, action: action, enabled: enabled, onAction: onAction))
    }
}

private struct AdminPage: ViewModifier {
    let title: String
    let help: String?
    let action: String?
    let enabled: Bool
    let onAction: () -> Void
    @Environment(\.dismiss) private var dismiss

    func body(content: Content) -> some View {
        if let help { page(content).guideHost(help) } else { page(content) }
    }

    private func page(_ content: Content) -> some View {
        content
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Cumbre.bg.ignoresSafeArea())
            .safeAreaInset(edge: .top, spacing: 0) {
                header.padding(.horizontal, Floating.side).padding(.top, 8).padding(.bottom, 6)
                    .background(Cumbre.bg.ignoresSafeArea(edges: .top))
            }
            .toolbar(.hidden, for: .navigationBar)
            // Aquí el círculo del asistente tapaba «Aprobar» y «Aplicar» (Álvaro, 2026-12-25).
            .assistantRoom(hidden: true)
    }

    private var header: some View {
        FloatingHeader {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), tint: Cumbre.ink) { dismiss() }.frame(width: 40)
            Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            if let help {
                FloatingHeaderIcon(icon: "questionmark.circle", label: L("fl_help")) { GuideStore.shared.start(help) }
                    .guidePulse(help).frame(width: 40)
            }
            if let action {
                Button(action: onAction) {
                    Text(action).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.terra).padding(.horizontal, 12).frame(minHeight: 44)
                }
                .buttonStyle(.plain).disabled(!enabled).opacity(enabled ? 1 : 0.4)
            }
        }
    }
}

/// Título de una parte de la pantalla.
struct AdminHeading: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.ink)
            .padding(.top, 8).padding(.leading, 4).accessibilityAddTraits(.isHeader)
    }
}

/// Una frase que explica la pantalla.
struct AdminLead: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true).padding(.horizontal, 4)
    }
}

/// No hay nada que enseñar (y se sabe: un fallo al leer sale con `AdminLoaded`).
struct AdminEmpty: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
            .frame(maxWidth: .infinity).padding(.horizontal, 20).padding(.vertical, 40)
    }
}

/// Filas dentro de una tarjeta, separadas por una raya.
struct AdminList<Item, ID: Hashable, Row: View>: View {
    let items: [Item]
    let id: KeyPath<Item, ID>
    @ViewBuilder let row: (Item) -> Row
    init(_ items: [Item], id: KeyPath<Item, ID>, @ViewBuilder row: @escaping (Item) -> Row) { self.items = items; self.id = id; self.row = row }

    var body: some View {
        let first = items.first.map { $0[keyPath: id] }
        LazyVStack(spacing: 0) {
            ForEach(items, id: id) { item in
                VStack(spacing: 0) {
                    if item[keyPath: id] != first { RowRule() }
                    row(item)
                }
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
    }
}

/// Lo que se ve de una fila: algo delante, título y detalle, y algo detrás.
struct AdminLine<Lead: View, Trail: View>: View {
    let title: String
    var detail = ""
    @ViewBuilder var lead: () -> Lead
    @ViewBuilder var trail: () -> Trail
    var body: some View {
        HStack(spacing: 12) { lead(); TwoLines(title, detail); trail() }
            .padding(.vertical, 10).frame(minHeight: 56).contentShape(Rectangle())
    }
}

struct AdminChevron: View {
    var body: some View { Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink3).accessibilityHidden(true) }
}

/// Fila de menú: icono, nombre, un dato corto a la derecha y la flecha.
struct AdminMenuLabel: View {
    let icon: String
    let label: String
    var value = ""
    var tint: Color = Cumbre.terra
    var valueColor: Color = Cumbre.ink2
    var chevron = true
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).font(.system(size: 17)).foregroundStyle(tint).frame(width: 24)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 8) { name.lineLimit(1); Spacer(minLength: 0); detail.lineLimit(1) }
                VStack(alignment: .leading, spacing: 1) { name; detail }.frame(maxWidth: .infinity, alignment: .leading)
            }
            if chevron { AdminChevron() }
        }
        .padding(.vertical, 8).frame(minHeight: 50).contentShape(Rectangle())
    }
    private var name: some View { Text(label).font(.system(size: 14.5, weight: .bold)).foregroundStyle(tint == Cumbre.bad ? Cumbre.bad : Cumbre.ink).multilineTextAlignment(.leading) }
    private var detail: some View { Text(value).font(.system(size: 12.5)).foregroundStyle(valueColor) }
}

/// Tarjeta con filas de menú distintas entre sí; la raya la pone quien la llena.
struct AdminRows<Content: View>: View {
    @ViewBuilder var content: () -> Content
    var body: some View { VStack(spacing: 0) { content() }.padding(.horizontal, 14).padding(.vertical, 4).floatingCard() }
}

/// Etiqueta corta de estado.
struct AdminTag: View {
    enum Tone { case bad, ok, warn, plain, hot }
    let text: String
    let tone: Tone
    init(_ text: String, _ tone: Tone = .plain) { self.text = text; self.tone = tone }
    var body: some View {
        Text(text).font(.system(size: 11, weight: .semibold)).foregroundStyle(ink).lineLimit(2)
            .padding(.horizontal, 8).padding(.vertical, 4).background(fill, in: Capsule()).layoutPriority(1)
    }
    private var ink: Color {
        switch tone {
        case .bad: return Cumbre.bad
        case .ok: return Cumbre.ok
        case .warn: return Cumbre.warn
        case .hot: return Cumbre.onSoftTerra
        case .plain: return Cumbre.ink2
        }
    }
    private var fill: Color {
        switch tone {
        case .bad: return Cumbre.bad.opacity(0.14)
        case .ok: return Cumbre.ok.opacity(0.16)
        case .warn: return Cumbre.warn.opacity(0.16)
        case .hot: return Cumbre.softTerra
        case .plain: return Cumbre.paper
        }
    }
}

/// Lo que ha escrito alguien, sobre papel.
struct AdminQuote: View {
    var label: String?
    let text: String
    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            if let label { Text(label).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2) }
            Text(text).font(.system(size: 14)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
        }
        .padding(12).frame(maxWidth: .infinity, alignment: .leading)
        .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

/// Pastillas que se deslizan de lado; la elegida, en terracota.
struct AdminChips<Key: Hashable>: View {
    let options: [(key: Key, label: String)]
    let selected: Key
    let onSelect: (Key) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(options, id: \.key) { o in ChoicePill(o.label, o.key == selected) { onSelect(o.key) } }
            }
            .padding(.horizontal, Floating.side)
        }
        .padding(.horizontal, -Floating.side)
    }
}

/// Buscador en píldora.
struct AdminSearch: View {
    let hint: String
    @Binding var text: String
    var body: some View {
        SheetField(text: $text, hint: hint, onCard: true, leading: {
            Image(systemName: "magnifyingglass").font(.system(size: 16, weight: .medium)).foregroundStyle(Cumbre.ink2)
        }, trailing: {
            if !text.isEmpty {
                Button { text = "" } label: {
                    Image(systemName: "xmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel("Borrar")
            }
        })
        .textInputAutocapitalization(.never).autocorrectionDisabled().submitLabel(.search)
    }
}

/// Un número con su nombre debajo.
struct AdminNumber: View {
    let value: String
    let label: String
    var tint: Color = Cumbre.ink
    var body: some View {
        VStack(spacing: 1) {
            Text(value).font(Cumbre.serif(20, .bold)).foregroundStyle(tint).lineLimit(1).minimumScaleFactor(0.6)
            Text(label).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
    }
}

/// Campo con su nombre encima, para las fichas que se editan.
struct AdminLabeledField: View {
    let label: String
    var hint = ""
    @Binding var text: String
    var maxLines = 1
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            SheetField(hint.isEmpty ? label : hint, text: $text, maxLines: maxLines)
        }
    }
}

/// Una elección entre pastillas, con su nombre encima.
struct AdminChoice<Key: Hashable>: View {
    let label: String
    let options: [(key: Key, label: String)]
    @Binding var selected: Key
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            FlowLayoutView(spacing: 6) {
                ForEach(options, id: \.key) { o in ChoicePill(o.label, o.key == selected) { selected = o.key } }
            }
        }
    }
}
