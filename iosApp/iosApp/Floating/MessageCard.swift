import SwiftUI

/// «No hay nada», «no se pudo cargar» y similares, con su salida. Gemelo de `MessageCard.kt`.
struct MessageCard: View {
    let title: String
    var text: String?
    var action: String?
    var onAction: () -> Void = {}

    var body: some View {
        VStack(spacing: 8) {
            Text(title).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
            if let text { Text(text).font(.system(size: 14)).foregroundStyle(Cumbre.ink2) }
            if let action { FloatingTextButton(action, action: onAction).padding(.top, 4) }
        }
        .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, 20).padding(.vertical, 24).frame(maxWidth: .infinity)
        .floatingCard()
    }
}

/// Buscador en píldora sobre el mapa. Gemelo de `FloatingSearchField.kt`.
struct FloatingSearchField: View {
    @Binding var text: String
    let placeholder: String
    var focused: FocusState<Bool>.Binding

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass").font(.system(size: 16, weight: .medium)).foregroundStyle(Cumbre.ink2)
            TextField("", text: $text, prompt: Text(placeholder).foregroundStyle(Cumbre.ink2))
                .font(.system(size: 15)).foregroundStyle(Cumbre.ink).focused(focused)
                .textInputAutocapitalization(.never).autocorrectionDisabled().submitLabel(.search)
            if !text.isEmpty {
                Button { text = "" } label: {
                    Image(systemName: "xmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        .frame(width: 32, height: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L("common_close"))
            }
        }
        .padding(.leading, 12).padding(.trailing, text.isEmpty ? 12 : 2).frame(minHeight: Floating.controlHeight)
        .floatingBar()
    }
}
