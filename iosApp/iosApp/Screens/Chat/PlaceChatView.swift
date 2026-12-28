import SwiftUI
import Shared

/// El chat abierto de una escuela o un rocódromo: lo lee y escribe cualquiera, esté allí o no.
@MainActor
private final class PlaceSource: ConversationSource {
    let place: PresencePlace
    let name: String
    private let container = AppDependencies.shared.container

    init(place: PresencePlace, name: String) {
        self.place = place
        self.name = name
    }

    func observe(limit: Int32, onEach: @MainActor ([ChatServiceChatMessage]) async -> Void) async {
        guard let chat = container.schoolChatService else { return }
        for await list in chat.observeMessages(schoolId: place.chatId, limit: limit) { await onEach(list) }
    }

    func seen() async { container.presence.chatLog?.read(place: place, now: Self.now) }

    func send(_ text: String, reply: ChatServiceChatMessage?) async throws {
        guard let chat = container.schoolChatService else { throw CancellationError() }
        // Al escribir, el chat pasa a salir en mi lista.
        container.presence.chatLog?.join(place: place, name: name, now: Self.now)
        try await chat.sendMessage(schoolId: place.chatId, text: text, replyTo: reply)
    }

    private static var now: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
}

/// Chat de una escuela o de un rocódromo: arriba, quién está ahora y el botón «Aquí». Gemelo de `PlaceChatScreen.kt`.
struct PlaceChatView: View {
    private let place: PresencePlace
    private let name: String
    @StateObject private var chat: ConversationModel
    @StateObject private var presence: PlacePresenceModel
    /// Solo en las escuelas: dónde está y qué nota tiene hoy.
    @State private var school: School?
    @State private var today: SchoolScore?
    @State private var peopleOpen = false
    @State private var route: ChatRoute?

    init(place: PresencePlace, name: String) {
        self.place = place
        self.name = name
        _chat = StateObject(wrappedValue: ConversationModel(source: PlaceSource(place: place, name: name), group: true, maxLength: 500))
        _presence = StateObject(wrappedValue: PlacePresenceModel(place: place, name: name))
    }

    init(schoolId: String, schoolName: String) { self.init(place: PresencePlaceSchool(id: schoolId), name: schoolName) }

    init(gymId: Int64, gymName: String) { self.init(place: PresencePlaceGym(id: gymId), name: gymName) }

    private var isGym: Bool { place is PresencePlaceGym }

    var body: some View {
        ConversationPage(title: school?.name ?? name, chat: chat, route: $route, titleRoute: ChatRoute(place),
                         leading: { EmptyView() }, actions: { ChatMuteIcon(chatId: place.chatId) }, banner: { banner })
            .task { await presence.load() }
            .task { await loadSchool() }
            .sheet(isPresented: $presence.askingPrivacy) { HerePrivacySheet { presence.acceptPrivacy() } }
            .sheet(isPresented: $peopleOpen) {
                PresencePeopleSheet(people: presence.people, myUid: presence.myUid) { p in
                    peopleOpen = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { route = .person(PersonTarget(uid: p.uid, name: p.shownName)) }
                }
            }
    }

    private func loadSchool() async {
        guard !isGym else { return }
        let c = AppDependencies.shared.container
        school = (try? await c.getSchoolById.invoke(id: place.chatId)) ?? nil
        today = (try? await c.getTodayScores.invoke(ids: [place.chatId]))?.first
    }

    private var banner: some View {
        HStack(spacing: 8) {
            Button { peopleOpen = true } label: {
                HStack(spacing: 9) {
                    if !presence.people.isEmpty {
                        HStack(spacing: -9) {
                            ForEach(presence.people.prefix(3), id: \.uid) { p in AvatarCircle(url: p.photoUrl, size: 30, uid: p.uid, name: p.username ?? p.displayName).overlay(Circle().stroke(.white, lineWidth: 2)) }
                        }
                    }
                    VStack(alignment: .leading, spacing: 1) {
                        if presence.loaded || !presence.people.isEmpty {
                            Text(presence.people.isEmpty ? L("here_nobody") : L("here_count", presence.people.count)).font(.system(size: 15.5, weight: .bold)).lineLimit(1)
                        }
                        Text(placeLine).font(.system(size: 12.5)).lineLimit(2)
                    }
                    .foregroundStyle(.white).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            HereButton(model: presence)
        }
        .padding(12).frame(maxWidth: .infinity, minHeight: 92, alignment: .bottom)
        .background {
            ZStack {
                if isGym { ChatArt.gym } else {
                    ChatArt.ground
                    if let s = school { AerialPhoto(lat: s.lat, lon: s.lon, zoom: 15) }
                }
                ChatArt.shade
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous)).shadow(color: .black.opacity(0.18), radius: 4, y: 2)
    }

    private var placeLine: String {
        if isGym { return L("chat_place_gym") }
        guard let today else { return school?.location ?? "" }
        return L("chat_place_today", Int(today.todayScore), L(today.dryRock ? "chat_rock_dry" : "chat_rock_wet"))
    }
}
