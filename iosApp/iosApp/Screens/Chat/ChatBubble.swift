import SwiftUI
import Shared

/// Un mensaje. En los grupos, el nombre va en el primero de la racha y la foto en el último. `card` es lo que se haya mandado
/// (un bloque, una escuela…). Tocarlo abre su menú; deslizarlo a la derecha lo responde. Gemelo de `ChatBubble.kt`.
struct ChatBubble<Card: View>: View {
    let message: ChatServiceChatMessage
    let mine: Bool
    let run: ChatRunPos
    let group: Bool
    let person: ChatPerson?
    let quoteName: String
    let onTap: () -> Void
    let onReply: () -> Void
    let onProfile: () -> Void
    @ViewBuilder let card: (ChatLink) -> Card

    private static var avatar: CGFloat { 30 }

    var body: some View {
        let content = ChatLinks.shared.parse(raw: message.text)
        SwipeToReply(onReply: onReply) {
            HStack(alignment: .bottom, spacing: 7) {
                if group && !mine {
                    Group {
                        if run.last {
                            Button(action: onProfile) { AvatarCircle(url: person?.photoUrl, size: Self.avatar, uid: message.fromUid, name: person?.name) }
                                .buttonStyle(.plain).accessibilityLabel(person?.name ?? "")
                        } else { Color.clear }
                    }
                    .frame(width: Self.avatar, height: run.last ? Self.avatar : 1)
                }
                bubble(content).containerRelativeFrame(.horizontal, alignment: mine ? .trailing : .leading) { w, _ in w * 0.76 }
            }
            .frame(maxWidth: .infinity, alignment: mine ? .trailing : .leading)
        }
        .padding(.top, run.first ? 7 : 0)
    }

    private func bubble(_ content: ChatContent) -> some View {
        let ink = mine ? Color.white : Cumbre.ink
        let time = ChatDates.clock(message.createdAtMillis?.int64Value)
        return VStack(alignment: .leading, spacing: 0) {
            if group && !mine && run.first, let person {
                Text(person.name).font(.system(size: 12.5, weight: .bold)).foregroundStyle(personColor(message.fromUid)).lineLimit(1)
            }
            if message.replyToId?.nilIfBlank != nil, let quoted = message.replyText { quote(quoted, ink) }
            if let link = content.link { card(link) }
            if content.text.isEmpty { Color.clear.frame(width: 34, height: 18) } else { Text(linked(content.text, time, ink)).fixedSize(horizontal: false, vertical: true) }
        }
        .overlay(alignment: .bottomTrailing) { Text(time).font(.system(size: 10.5)).foregroundStyle(ink.opacity(0.65)).lineLimit(1) }
        .tint(ink)
        .padding(.horizontal, 12).padding(.vertical, 8)
        .background(mine ? Cumbre.terraFill : Cumbre.cardBg, in: shape)
        .shadow(color: .black.opacity(0.1), radius: 1, y: 1)
        .contentShape(shape)
        .onTapGesture(perform: onTap)
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
        .accessibilityAction(named: L("chat_reply"), onReply)
    }

    private var shape: UnevenRoundedRectangle {
        let tail: CGFloat = run.last ? 5 : 18
        return UnevenRoundedRectangle(topLeadingRadius: 18, bottomLeadingRadius: mine ? 18 : tail, bottomTrailingRadius: mine ? tail : 18, topTrailingRadius: 18)
    }

    private func quote(_ text: String, _ ink: Color) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            if !quoteName.isEmpty { Text(quoteName).font(.system(size: 12, weight: .bold)).lineLimit(1) }
            Text(ChatLinks.shared.preview(raw: text)).font(.system(size: 13)).lineLimit(3)
        }
        .foregroundStyle(ink).padding(.leading, 12).padding(.trailing, 9).padding(.vertical, 5)
        .background(alignment: .leading) { ink.frame(width: 3) }
        .background(ink.opacity(0.09)).clipShape(RoundedRectangle(cornerRadius: 8)).padding(.top, 2).padding(.bottom, 5)
    }

    /// El texto con sus enlaces y, al final, el hueco de la hora: así no la pisa la última línea.
    private func linked(_ text: String, _ time: String, _ ink: Color) -> AttributedString {
        var out = AttributedString(text)
        out.font = .system(size: 15)
        out.foregroundColor = ink
        let found = (try? NSDataDetector(types: NSTextCheckingResult.CheckingType.link.rawValue))?.matches(in: text, range: NSRange(text.startIndex..., in: text)) ?? []
        for match in found {
            guard let url = match.url, url.scheme?.hasPrefix("http") == true, let r = Range(match.range, in: text), let range = Range(r, in: out) else { continue }
            out[range].link = url
            out[range].underlineStyle = .single
        }
        guard !time.isEmpty else { return out }
        var room = AttributedString("\u{2003}" + time)
        room.font = .system(size: 10.5)
        room.foregroundColor = .clear
        return out + room
    }
}

private struct SwipeToReply<Content: View>: View {
    let onReply: () -> Void
    @ViewBuilder let content: () -> Content
    @State private var offset: CGFloat = 0
    private let threshold: CGFloat = 56

    var body: some View {
        content().offset(x: offset)
            .background(alignment: .leading) {
                if offset > 0 {
                    Image(systemName: "arrowshape.turn.up.left").font(.system(size: 19)).foregroundStyle(Cumbre.terra).opacity(min(1, offset / threshold)).padding(.leading, 8).accessibilityHidden(true)
                }
            }
            .simultaneousGesture(DragGesture(minimumDistance: 18).onChanged { v in
                // Solo si el dedo va de lado: al subir y bajar por el chat no se mueve nada.
                guard v.translation.width > abs(v.translation.height) * 1.5 else { return }
                offset = min(v.translation.width, threshold * 1.4)
            }.onEnded { _ in
                if offset >= threshold { onReply() }
                withAnimation(.easeOut(duration: 0.2)) { offset = 0 }
            })
    }
}
