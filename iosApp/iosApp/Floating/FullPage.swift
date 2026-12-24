import SwiftUI

/// Página que tapa todo, también la barra de abajo: título, lo que sea y, si hace falta, un botón fijo que sube con el
/// teclado. Se abre con `fullScreenCover`. Gemela de `FullPage.kt`.
struct FullPage<Actions: View, Content: View, Footer: View>: View {
    let title: String
    let onClose: () -> Void
    @ViewBuilder var actions: () -> Actions
    @ViewBuilder var content: () -> Content
    @ViewBuilder var footer: () -> Footer

    var body: some View {
        VStack(spacing: 0) {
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
            ScrollView {
                VStack(spacing: 8) { content() }
                    .frame(maxWidth: .infinity).padding(.horizontal, Floating.side).padding(.bottom, 20)
            }
            .scrollDismissesKeyboard(.interactively)
            if Footer.self != EmptyView.self {
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                footer().padding(.horizontal, Floating.side).padding(.vertical, 10)
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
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
