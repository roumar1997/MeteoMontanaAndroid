import SwiftUI
import Shared

/// Adónde se va desde un chat.
enum ChatRoute: Hashable {
    case profile(String)
    case person(PersonTarget)
    case group(id: String, name: String)
    case line(school: String, id: String)
    case school(String)
    case gym(Int64)
    case meetup(String)
    case placeChat(id: String, name: String)

    /// Lo que abre algo mandado al chat; un bloque de board no lleva a ningún sitio.
    init?(_ link: ChatLink) {
        switch onEnum(of: link) {
        case .line(let l): self = .line(school: l.schoolId, id: l.lineId)
        case .school(let s): self = .school(s.schoolId)
        case .meetup(let m): self = .meetup(m.id)
        case .board: return nil
        }
    }

    init(_ place: PresencePlace) {
        if let gym = place as? PresencePlaceGym { self = .gym(gym.id) } else { self = .school(place.chatId) }
    }

    @MainActor @ViewBuilder var screen: some View {
        switch self {
        case .profile(let uid): PublicProfileView(uid: uid)
        case .person(let p): ChatView(otherUid: p.uid, otherName: p.name)
        case .group(let id, let name): GroupChatView(convId: id, groupName: name)
        case .line(let school, let id): SchoolDetailLoaderView(schoolId: school, openVia: id)
        case .school(let id): SchoolDetailLoaderView(schoolId: id)
        case .gym(let id): GymDetailView(gymId: id)
        case .meetup(let id): MeetupDetailView(meetupId: id)
        case .placeChat(let id, let name): PlaceChatView(place: PresencePlaceCompanion.shared.ofChatId(chatId: id), name: name)
        }
    }
}

/// La única pantalla de conversación de Cumbre. Cada chat pone su título, los iconos de su cabecera y, si la tiene, su tarjeta
/// de arriba. Gemela de `ConversationPage.kt`.
struct ConversationPage<Leading: View, Actions: View, Banner: View>: View {
    let title: String
    @ObservedObject var chat: ConversationModel
    /// Por qué no se puede escribir, cuando no se puede.
    var closedReason = ""
    @Binding var route: ChatRoute?
    let titleRoute: ChatRoute?
    @ViewBuilder var leading: () -> Leading
    @ViewBuilder var actions: () -> Actions
    @ViewBuilder var banner: () -> Banner

    @StateObject private var cards = ChatCardsModel()
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var adding = false
    @State private var picked: ChatServiceChatMessage?

    var body: some View {
        VStack(spacing: 0) {
            header
            banner().padding(.horizontal, Floating.side).padding(.bottom, 6)
            Group {
                if chat.loading { SkeletonChat() } else if chat.messages.isEmpty { ChatEmptyState() } else {
                    ChatThread(chat: chat, cards: cards, onTap: { picked = $0 }, onProfile: { route = .profile($0) }, onLink: { if let to = ChatRoute($0) { route = to } })
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            if chat.canWrite {
                ChatComposer(text: $text, maxLength: chat.maxLength, reply: chat.replyingTo.map { (chat.name($0.fromUid), ChatLinks.shared.preview(raw: $0.text)) },
                             onAdd: { adding = true }, onSend: { let written = text.trimmingCharacters(in: .whitespacesAndNewlines); text = ""; send(written) }, onCancelReply: { chat.cancelReply() })
            } else if !chat.loading { ChatClosedBar(text: closedReason) }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .navigationDestination(item: $route) { $0.screen }
        .sheet(isPresented: $adding) { SendToChatSheet { message in adding = false; send(message) } }
        .sheet(isPresented: Binding(get: { picked != nil }, set: { if !$0 { picked = nil } })) {
            if let m = picked { MessageMenu(message: m, canReply: chat.canWrite) { chat.reply(m) } }
        }
        .onAppear { chat.start() }
        .onDisappear { chat.stop() }
    }

    /// Si no sale, el texto vuelve a la caja: nunca se pierde lo escrito.
    private func send(_ message: String) {
        guard !message.isEmpty else { return }
        Task {
            guard await !chat.send(message) else { return }
            text = ChatMessages.shared.draftAfterFailure(current: text, failed: message)
            ErrorPresenter.shared.show(L("chat_send_failed"))
        }
    }

    private var header: some View {
        HStack(spacing: 0) {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), tint: Cumbre.ink) { dismiss() }.frame(width: 44)
            Button { route = titleRoute } label: {
                HStack(spacing: 8) {
                    leading()
                    Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6).accessibilityAddTraits(.isHeader)
                }
                .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).contentShape(Rectangle())
            }
            .buttonStyle(.plain).disabled(titleRoute == nil)
            actions()
        }
        .padding(.horizontal, 6).frame(minHeight: 52)
    }
}

/// Los mensajes, el más nuevo abajo. Al llegar uno tuyo se baja siempre; al llegar uno ajeno, solo si ya estabas abajo: si no,
/// te sacaría de donde estás leyendo. La lista va del revés (y cada fila otra vez del derecho) para que nazca abajo y cargar los
/// anteriores no mueva nada.
private struct ChatThread: View {
    @ObservedObject var chat: ConversationModel
    let cards: ChatCardsModel
    let onTap: (ChatServiceChatMessage) -> Void
    let onProfile: (String) -> Void
    let onLink: (ChatLink) -> Void
    @State private var atBottom = true
    private static let end = "end"

    var body: some View {
        let messages = chat.messages
        let days = ChatDates.dayStarts(messages)
        let runs = ChatMessages.shared.runs(uids: messages.map(\.fromUid), dayStarts: Set(days.keys.map { KotlinInt(int: Int32($0)) }))
        ScrollViewReader { proxy in
            ScrollView(showsIndicators: false) {
                LazyVStack(spacing: 2) {
                    // El final de verdad: bajando al último mensaje, se quedaba pegado a la caja de escribir.
                    Color.clear.frame(height: 6).id(Self.end)
                    ForEach(Array(messages.enumerated().reversed()), id: \.element.id) { i, m in
                        VStack(spacing: 0) {
                            if let day = days[i] { ChatDayDivider(millis: day) }
                            row(m, runs[i])
                        }
                        .scaleEffect(x: 1, y: -1)
                        .onAppear { if i == messages.count - 1 { atBottom = true } }
                        .onDisappear { if i == messages.count - 1 { atBottom = false } }
                    }
                    if chat.canLoadMore {
                        FloatingTextButton(L("chat_load_older")) { chat.loadOlder() }.scaleEffect(x: 1, y: -1)
                    }
                }
                .padding(.horizontal, 12).padding(.bottom, 8)
            }
            .scaleEffect(x: 1, y: -1)
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: messages.last?.id) { _, id in
                guard id != nil, atBottom || messages.last?.fromUid == chat.me else { return }
                withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(Self.end, anchor: .top) }
            }
        }
    }

    private func row(_ m: ChatServiceChatMessage, _ run: ChatRunPos) -> some View {
        let mine = m.fromUid == chat.me
        return ChatBubble(message: m, mine: mine, run: run, group: chat.group, person: chat.people[m.fromUid], quoteName: chat.name(m.replyFromUid),
                          onTap: { onTap(m) }, onReply: { if chat.canWrite { chat.reply(m) } }, onProfile: { onProfile(m.fromUid) }) { link in
            ChatCardView(link: link, caption: ChatLinks.shared.caption(raw: m.text), cards: cards, ink: mine ? .white : Cumbre.ink) { onLink(link) }
        }
    }
}

private struct MessageMenu: View {
    let message: ChatServiceChatMessage
    let canReply: Bool
    let onReply: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FloatingSheet(title: L("chat_message")) {
            if canReply { SheetAction(icon: "arrowshape.turn.up.left", label: L("chat_reply")) { dismiss(); onReply() } }
            SheetAction(icon: "doc.on.doc", label: L("chat_copy")) {
                UIPasteboard.general.string = ChatLinks.shared.copyable(raw: message.text)
                dismiss()
            }
        } footer: { EmptyView() }
    }
}

/// Campana de un chat: silenciado no cuenta como «sin leer» ni avisa.
struct ChatMuteIcon: View {
    let chatId: String
    @State private var muted: Bool

    init(chatId: String) {
        self.chatId = chatId
        _muted = State(initialValue: MutedChats.contains(chatId))
    }

    var body: some View {
        FloatingHeaderIcon(icon: muted ? "bell.slash" : "bell", label: L(muted ? "w_unmute" : "w_mute")) {
            muted.toggle()
            MutedChats.set(chatId, muted)
            ErrorPresenter.shared.show(L(muted ? "chat_muted" : "chat_unmuted"), error: false)
        }
        .frame(width: 44)
    }
}
