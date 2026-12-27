import SwiftUI
import Shared

/// Todas las conversaciones juntas: personas, grupos, quedadas y los sitios en los que has participado. Cómo se arma cada fila y
/// cuáles se ven está en la parte común (`ChatRows`).
@MainActor
final class ChatListModel: ObservableObject {
    @Published private(set) var rows: [ChatRow] = []
    /// Con gente ahora cerca, y las favoritas.
    @Published private(set) var places: [PlaceNow] = []
    @Published private(set) var loading = true

    private let c = AppDependencies.shared.container
    private let me = AppDependencies.shared.authBridge.currentUid() ?? ""
    private let people = AppDependencies.shared.container.chatDirectory()
    private var naming: Task<Void, Never>?
    private var conversations: [ChatServiceConversation] = []
    private var meetups: [String: Meetup] = [:]
    private var conversationRows: [ChatRow] = []
    private var placeRows: [String: ChatRow] = [:]
    private var tasks: [Task<Void, Never>] = []

    private var words: ChatWords { ChatWords(group: L("w_group"), you: L("school_presence_row_v3_tu"), groupCreated: L("chat_group_created")) }

    /// Cada vez que se enseña la lista: la gente que hay y los chats de sitios cambian mientras estás en otra pantalla.
    func start() {
        stop()
        tasks.append(Task { [weak self] in await self?.watchConversations() })
        tasks.append(Task { [weak self] in await self?.loadMeetups() })
        tasks.append(Task { [weak self] in await self?.loadPlaces() })
        tasks.append(Task { [weak self] in await self?.syncMutes() })
        let mine = c.presence.chatLog?.all() ?? []
        let ids = Set(mine.map(\.place.chatId))
        placeRows = placeRows.filter { ids.contains($0.key) }
        for chat in mine { tasks.append(Task { [weak self] in await self?.watchPlace(chat) }) }
    }

    func stop() {
        tasks.forEach { $0.cancel() }
        tasks = []
        naming?.cancel()
    }

    /// La quita de la lista al momento. Un sitio solo se quita de este móvil.
    func delete(_ row: ChatRow) {
        switch onEnum(of: row.target) {
        case .place(let t):
            c.presence.chatLog?.leave(place: t.place)
            placeRows[row.key] = nil
        case .group, .person:
            conversationRows.removeAll { $0.key == row.key }
            Task {
                do { try await c.chatService?.deleteConversation(convId: row.key) } catch {
                    ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown")))
                    rebuild()
                }
            }
        }
        publish()
    }

    func markUnread(_ row: ChatRow) {
        Task { try? await c.chatService?.markUnread(convId: row.key) }
    }

    private func watchConversations() async {
        guard let inbox = c.chatInbox else { loading = false; return }
        for await all in inbox.conversations() {
            conversations = all.filter { !ChatRows.shared.isHidden(c: $0) }
            rebuild()
        }
    }

    private func loadMeetups() async {
        guard let all = try? await c.getMeetups?.execute(schoolId: nil, date: nil, relation: nil) else { return }
        for m in all where !m.conversationId.isEmpty { meetups[m.conversationId] = m }
        if !conversations.isEmpty { rebuild() }
    }

    private func syncMutes() async {
        await MutedChats.sync()
        if !Task.isCancelled, !conversations.isEmpty { rebuild() }
    }

    /// Las filas salen ya; los nombres que falten llegan después y las vuelven a pintar.
    private func rebuild() {
        naming?.cancel()
        naming = Task { [weak self, people, conversations, me] in
            for await known in people.watch(uids: ChatRows.shared.peopleIn(convs: conversations, me: me).filter { $0 != me }) {
                guard !Task.isCancelled else { return }
                self?.show(known)
            }
        }
    }

    private func show(_ known: [String: ChatPerson]) {
        let words = words
        conversationRows = conversations.map {
            ChatRows.shared.conversation(c: $0, meetup: meetups[$0.id], me: me, known: known, muted: MutedChats.contains($0.id), words: words)
        }
        publish()
    }

    private func loadPlaces() async {
        let known = AppDependencies.shared.locationBridge.hasPermission()
        let at = known ? ((try? await c.locationProvider?.current()) ?? nil) : nil
        if let found = try? await c.presence.placesWithPeople.execute(lat: at.map { KotlinDouble(value: $0.lat) }, lon: at.map { KotlinDouble(value: $0.lon) }) { places = found }
    }

    private func watchPlace(_ chat: PlaceChat) async {
        guard let service = c.schoolChatService else { return }
        let id = chat.place.chatId
        let isGym = chat.place is PresencePlaceGym
        let school = isGym ? nil : ((try? await c.getSchoolById.invoke(id: id)) ?? nil)
        for await all in service.observeMessages(schoolId: id, limit: ChatRows.shared.PLACE_WINDOW) {
            let list = c.blockedPeople.current.visible(messages: all)
            let author = [list.last?.fromUid ?? ""].filter { $0 != me }
            for await known in people.watch(uids: author) {
                placeRows[id] = ChatRows.shared.place(
                    chat: chat, title: isGym ? chat.name : L("chat_of_place", chat.name), messages: list, me: me, known: known, muted: MutedChats.contains(id), words: words,
                    lat: school.map { KotlinDouble(value: $0.lat) }, lon: school.map { KotlinDouble(value: $0.lon) }
                )
                publish()
            }
        }
    }

    private func publish() {
        rows = conversationRows + placeRows.values.sorted { $0.key < $1.key }
        loading = false
    }
}
