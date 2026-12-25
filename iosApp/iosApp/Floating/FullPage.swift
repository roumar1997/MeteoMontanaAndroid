import SwiftUI

/// Página entera: título, lo que sea y, si hace falta, un botón fijo que sube con el teclado. Se apila en una navegación, con la
/// barra de pestañas a la vista, o sube desde abajo con `.sheet` y `risen()`. Gemela de `FullPage.kt`.
struct FullPage<Actions: View, Content: View, Footer: View>: View {
    let title: String
    let onClose: () -> Void
    @ViewBuilder var actions: () -> Actions
    @ViewBuilder var content: () -> Content
    @ViewBuilder var footer: () -> Footer

    var body: some View {
        VStack(spacing: 0) {
            PageTop(title: title, onClose: onClose, actions: actions)
            ScrollView {
                VStack(spacing: 8) { content() }
                    .frame(maxWidth: .infinity).padding(.horizontal, Floating.side).padding(.bottom, hasFooter ? 20 : Floating.bubbleRoom)
            }
            .scrollDismissesKeyboard(.interactively)
            if hasFooter {
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                footer().padding(.horizontal, Floating.side).padding(.vertical, 10)
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        // Con botón abajo se está rellenando algo: el círculo del asistente taparía interruptores y campos.
        .assistantRoom(hidden: hasFooter)
    }

    private var hasFooter: Bool { Footer.self != EmptyView.self }
}

/// Volver, el título y lo que haga falta a la derecha.
private struct PageTop<Actions: View>: View {
    let title: String
    let onClose: () -> Void
    @ViewBuilder let actions: () -> Actions
    var body: some View {
        HStack(spacing: 0) {
            Button(action: onClose) {
                Image(systemName: "chevron.left").font(.system(size: 19, weight: .medium)).foregroundStyle(Cumbre.ink)
                    .frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L("fl_back"))
            Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            actions()
        }
        .frame(minHeight: 56).padding(.leading, 4).padding(.trailing, 12)
    }
}

/// Página con una lista larga: las filas se pintan según se ven. Se apila en una navegación y se vuelve con el gesto o la
/// flecha. Gemela de `FloatingListPage` (Android).
struct FullListPage<Actions: View, Content: View>: View {
    let title: String
    var onRefresh: (() async -> Void)?
    @ViewBuilder var actions: () -> Actions
    @ViewBuilder var content: () -> Content
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            PageTop(title: title, onClose: { dismiss() }, actions: actions)
            ScrollView {
                LazyVStack(spacing: 0) { content() }
                    .frame(maxWidth: .infinity).padding(.horizontal, Floating.side).padding(.top, 2).padding(.bottom, Floating.bubbleRoom)
            }
            .scrollDismissesKeyboard(.interactively)
            .refreshable { if let onRefresh { await Task { await onRefresh() }.value } }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }
}

extension FullListPage where Actions == EmptyView {
    init(title: String, onRefresh: (() async -> Void)? = nil, @ViewBuilder content: @escaping () -> Content) {
        self.init(title: title, onRefresh: onRefresh, actions: { EmptyView() }, content: content)
    }
}

/// Página sencilla que se apila en una navegación.
extension FullPage where Actions == EmptyView, Footer == EmptyView {
    init(_ title: String, onClose: @escaping () -> Void, @ViewBuilder content: @escaping () -> Content) {
        self.init(title: title, onClose: onClose, actions: { EmptyView() }, content: content, footer: { EmptyView() })
    }
}

/// Un grupo de cosas de una página, con su rótulo.
struct PageCard<Content: View>: View {
    let label: String?
    @ViewBuilder let content: () -> Content
    init(_ label: String? = nil, @ViewBuilder content: @escaping () -> Content) { self.label = label; self.content = content }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let label { Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).accessibilityAddTraits(.isHeader) }
            content()
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }
}
