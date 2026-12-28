import SwiftUI
import Shared

/// Los mensajes entre dos personas.
@MainActor
private final class PersonSource: ConversationSource {
    let otherUid: String
    /// Ya hay conversación: se escribe directo y, sin red, sale al volver. Una nueva la tiene que crear el servidor.
    var exists = false
    private let chat = AppDependencies.shared.container.chatService
    private let sender = AppDependencies.shared.container.chatSender
    private let me = AppDependencies.shared.authBridge.currentUid() ?? ""
    var convId: String { chat?.convIdFor(uidA: me, uidB: otherUid) ?? "" }

    init(otherUid: String) { self.otherUid = otherUid }

    func observe(limit: Int32, onEach: @MainActor ([ChatServiceChatMessage]) async -> Void) async {
        guard let chat else { return }
        for await list in chat.observeMessages(convId: convId, limit: limit) { await onEach(list) }
    }

    func seen() async { try? await chat?.markRead(convId: convId) }

    func send(_ text: String, reply: ChatServiceChatMessage?) async throws {
        guard let sender else { throw CancellationError() }
        try await sender.toPerson(uid: otherUid, text: text, reply: reply, exists: exists)
        exists = true
    }
}

/// Chat entre dos personas. Gemelo de `ChatScreen.kt`.
struct ChatView: View {
    private let otherUid: String
    private let otherName: String
    @StateObject private var chat: ConversationModel
    @State private var route: ChatRoute?
    @ObservedObject private var moderation = ModerationStore.shared

    init(otherUid: String, otherName: String) {
        self.otherUid = otherUid
        self.otherName = otherName
        _chat = StateObject(wrappedValue: ConversationModel(source: PersonSource(otherUid: otherUid), group: false, other: otherUid))
    }

    var body: some View {
        let person = chat.people[otherUid]
        ConversationPage(title: person?.name ?? otherName, chat: chat, closedReason: L(chat.blocked ? "chat_blocked_reason" : "chat_screen_v2_no_puedes_escribir_este_perfil"), route: $route, titleRoute: .profile(otherUid),
                         leading: { AvatarCircle(url: person?.photoUrl, size: 34, uid: otherUid, name: person?.name ?? otherName) }, actions: { EmptyView() }, banner: { EmptyView() })
            .task { await chat.know([otherUid]) }
            .task { await watch() }
            .task { await moderation.loadBlocked() }
            .onChange(of: moderation.blocked, initial: true) { _, _ in chat.blocked = moderation.blockedNow.contains(otherUid) }
    }

    /// Si la conversación existe, desde cuándo se ve y si se puede escribir.
    private func watch() async {
        guard let source = chat.source as? PersonSource, let service = AppDependencies.shared.container.chatService else { return }
        async let allowed = canWrite()
        let id = source.convId
        for await all in service.observeMyConversations() {
            let mine = all.first { $0.id == id }
            source.exists = mine != nil
            chat.clearedAt = mine?.clearedAtMillis
            if mine != nil { chat.canWrite = true } else { chat.canWrite = await allowed }
        }
    }

    /// A un perfil privado solo se le escribe si hay seguimiento, en cualquier sentido. Si no se sabe, lo decide el servidor.
    private func canWrite() async -> Bool {
        let c = AppDependencies.shared.container
        guard let p = try? await c.getPublicProfile.invoke(uid: otherUid), !p.isPublic else { return true }
        guard let f = try? await c.getFollowStatus.invoke(uid: otherUid) else { return true }
        return f.iFollowThem || f.theyFollowMe
    }
}
