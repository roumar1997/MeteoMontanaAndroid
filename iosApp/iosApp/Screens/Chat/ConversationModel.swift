import SwiftUI
import Shared

/// De dónde salen y adónde van los mensajes de una conversación: entre dos, de un grupo o de un sitio.
@MainActor
protocol ConversationSource: AnyObject {
    /// Los mensajes según llegan, los `limit` últimos.
    func observe(limit: Int32, onEach: @MainActor ([ChatServiceChatMessage]) async -> Void) async
    func seen() async
    func send(_ text: String, reply: ChatServiceChatMessage?) async throws
}

/// Lo que se ve en una conversación, sea cual sea. Gemelo de `ConversationUi` (Android).
@MainActor
final class ConversationModel: ObservableObject {
    @Published private(set) var messages: [ChatServiceChatMessage] = []
    /// Quién es cada uid.
    @Published private(set) var people: [String: ChatPerson] = [:]
    @Published private(set) var loading = true
    @Published private(set) var canLoadMore = false
    @Published private(set) var replyingTo: ChatServiceChatMessage?
    @Published var canWrite = true
    /// Entre dos: tengo bloqueada a la otra persona. Ni le escribo ni veo lo que escriba.
    @Published var blocked = false { didSet { if blocked != oldValue { rebuild() } } }
    var open: Bool { canWrite && !blocked }
    /// Lo anterior a esta hora se borró «para mí».
    var clearedAt: KotlinLong? { didSet { if clearedAt != oldValue { rebuild() } } }

    let source: ConversationSource
    /// Con más de dos personas: cada mensaje lleva nombre y foto.
    let group: Bool
    /// La otra persona, si es entre dos.
    let other: String?
    let maxLength: Int
    let me = AppDependencies.shared.authBridge.currentUid() ?? ""
    let directory = AppDependencies.shared.container.chatDirectory()

    private static let page: Int32 = 50
    private var limit = ConversationModel.page
    private var listening: Task<Void, Never>?
    private var naming: Task<Void, Never>?
    private var server: [ChatServiceChatMessage] = []
    /// Lo que se acaba de escribir se ve ya, sin esperar a que vuelva del servidor.
    private var pending: [ChatServiceChatMessage] = []

    init(source: ConversationSource, group: Bool, other: String? = nil, maxLength: Int = 1000) {
        self.source = source
        self.other = other
        self.group = group
        self.maxLength = maxLength
    }

    func start() {
        guard listening == nil else { return }
        let limit = limit
        listening = Task { [weak self, source] in
            await source.observe(limit: limit) { [weak self] list in
                guard let self, !Task.isCancelled else { return }
                self.server = list
                self.canLoadMore = list.count >= Int(limit)
                self.loading = false
                self.rebuild()
                // Aparte: sin red «leído» no se confirma nunca, y los nombres tardan. Aquí frenarían los mensajes siguientes.
                Task { await source.seen() }
                self.naming?.cancel()
                self.naming = Task { [weak self] in await self?.know(list.flatMap { [$0.fromUid, $0.replyFromUid ?? ""] }) }
            }
        }
    }

    func stop() { listening?.cancel(); listening = nil }

    func loadOlder() {
        limit += Self.page
        stop()
        start()
    }

    /// Los nombres que falten; yo no me busco.
    func know(_ uids: [String]) async {
        for await found in directory.watch(uids: uids.filter { $0 != me }) where found != people { people = found }
    }

    func name(_ uid: String?) -> String {
        guard let uid else { return "" }
        return uid == me ? L("school_presence_row_v3_tu") : (people[uid]?.name ?? "")
    }

    func reply(_ message: ChatServiceChatMessage) { replyingTo = message }
    func cancelReply() { replyingTo = nil }

    /// `false` si no ha salido: quien lo pide devuelve el texto a la caja.
    func send(_ text: String) async -> Bool {
        let reply = replyingTo.map { ChatMessages.shared.quoted(message: $0) }
        replyingTo = nil
        let echo = ChatServiceChatMessage(id: "pending_\(UUID().uuidString)", fromUid: me, text: text, createdAtMillis: KotlinLong(value: Int64(Date().timeIntervalSince1970 * 1000)),
                                          replyToId: reply?.id, replyText: reply?.text, replyFromUid: reply?.fromUid)
        pending.append(echo)
        rebuild()
        do {
            try await source.send(text, reply: reply)
            return true
        } catch {
            pending.removeAll { $0.id == echo.id }
            rebuild()
            return false
        }
    }

    private func rebuild() {
        var visible = ChatMessages.shared.after(messages: server, clearedAt: clearedAt)
        // Con más gente, lo de quien tengo bloqueado no se enseña.
        let blocks = AppDependencies.shared.container.blockedPeople.current
        if group { visible = blocks.visible(messages: visible) } else if let other { visible = blocks.visibleWith(other: other, messages: visible) }
        pending = ChatMessages.shared.stillPending(server: visible, pending: pending)
        messages = ChatMessages.shared.merged(server: visible, pending: pending)
    }
}
