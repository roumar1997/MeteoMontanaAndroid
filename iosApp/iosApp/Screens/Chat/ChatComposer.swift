import SwiftUI
import Shared

/// Donde se escribe: «+» para mandar algo de la app, el texto y enviar. Encima, a quién se responde. Gemelo de `ChatComposer.kt`.
struct ChatComposer: View {
    @Binding var text: String
    let maxLength: Int
    let reply: (name: String, text: String)?
    let onAdd: () -> Void
    let onSend: () -> Void
    let onCancelReply: () -> Void
    @FocusState private var writing: Bool

    var body: some View {
        VStack(spacing: 7) {
            if let reply { replyBar(reply.name, reply.text) }
            HStack(alignment: .bottom, spacing: 0) {
                round("plus", L("chat_add"), Cumbre.ink2, .clear, action: onAdd)
                TextField("", text: $text, prompt: Text(L("chat_write")).foregroundStyle(Cumbre.ink2), axis: .vertical)
                    .font(.system(size: 16)).foregroundStyle(Cumbre.ink).lineLimit(1...5).focused($writing).padding(.vertical, 11)
                    .onChange(of: text) { _, now in if now.count > maxLength { text = String(now.prefix(maxLength)) } }
                let ready = text.nilIfBlank != nil
                round("paperplane.fill", L("common_send"), .white, Cumbre.terraFill.opacity(ready ? 1 : 0.45), action: onSend).disabled(!ready)
            }
            .padding(4).background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 26, style: .continuous)).shadow(color: .black.opacity(0.12), radius: 2, y: 1)
        }
        .padding(.horizontal, 10).padding(.vertical, 8)
        .overlay(alignment: .top) { Rectangle().fill(Cumbre.rule).frame(height: 1) }
        .onChange(of: reply?.text) { _, now in if now != nil { writing = true } }
    }

    private func round(_ icon: String, _ label: String, _ tint: Color, _ background: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 19, weight: .medium)).foregroundStyle(tint).frame(width: 44, height: 44).background(background, in: Circle()).contentShape(Circle())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
    }

    private func replyBar(_ name: String, _ quoted: String) -> some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 1) {
                Text(L("chat_replying_to", name)).font(.system(size: 13, weight: .bold)).foregroundStyle(Cumbre.terra)
                Text(quoted).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .lineLimit(1).padding(.leading, 12).padding(.vertical, 5).frame(maxWidth: .infinity, alignment: .leading)
            round("xmark", L("chat_screen_v2_cancelar_respuesta"), Cumbre.ink2, .clear, action: onCancelReply)
        }
        .background(alignment: .leading) { Cumbre.terraFill.frame(width: 3) }
        .background(Cumbre.cardBg).clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

/// En lugar de la caja de escribir cuando no se puede.
struct ChatClosedBar: View {
    let text: String
    var body: some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(16)
            .overlay(alignment: .top) { Rectangle().fill(Cumbre.rule).frame(height: 1) }
    }
}

/// Chat vacío: icono en círculo, título y una frase para animar a escribir el primero.
struct ChatEmptyState: View {
    var body: some View {
        VStack(spacing: 6) {
            Circle().fill(Cumbre.terraFill.opacity(0.12)).frame(width: 84, height: 84)
                .overlay(Image(systemName: "bubble.left").font(.system(size: 34)).foregroundStyle(Cumbre.terra)).padding(.bottom, 10).accessibilityHidden(true)
            Text(L("chat_empty_title")).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
            Text(L("chat_empty_sub")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
        }
        .multilineTextAlignment(.center).padding(.horizontal, 32).frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
