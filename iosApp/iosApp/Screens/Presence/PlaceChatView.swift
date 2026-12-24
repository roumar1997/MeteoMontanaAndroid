import SwiftUI
import Shared

// El chat abierto de una escuela o un rocódromo: lo lee y escribe cualquiera, esté allí o no. Arriba, quién hay ahora y el
// botón «Aquí». Gemelo de `PlaceChatScreen.kt`.

@MainActor
final class PlaceChatModel: ObservableObject {
    @Published private(set) var messages: [ChatServiceChatMessage] = []
    @Published private(set) var loading = true
    @Published private(set) var sending = false
    @Published private(set) var names: [String: String] = [:]
    @Published private(set) var photos: [String: String] = [:]
    /// Solo en las escuelas: dónde está y qué nota tiene hoy.
    @Published private(set) var school: School?
    @Published private(set) var today: SchoolScore?
    @Published var text = ""

    let place: PresencePlace
    private let name: String
    private let container = AppDependencies.shared.container
    private var listening: Task<Void, Never>?
    let me = AppDependencies.shared.authBridge.currentUid() ?? ""

    init(place: PresencePlace, name: String) {
        self.place = place
        self.name = name
    }

    func start() {
        guard listening == nil, let chat = container.schoolChatService else { return }
        let id = place.chatId
        listening = Task { [weak self] in
            for await list in chat.observeMessages(schoolId: id, limit: 100) {
                guard let self else { return }
                self.messages = list
                self.loading = false
                self.container.presence.chatLog?.read(place: self.place, now: Self.now)
                await self.resolve(list.map(\.fromUid))
            }
        }
        if let s = place as? PresencePlaceSchool { Task { await loadSchool(s.id) } }
    }

    func stop() { listening?.cancel(); listening = nil }

    func nameFor(_ uid: String) -> String { uid == me ? L("here_me") : (names[uid] ?? "") }

    /// Si no sale, el texto vuelve a la caja: nunca se pierde lo escrito.
    func send() {
        let message = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(500))
        guard !message.isEmpty, !sending, let chat = container.schoolChatService else { return }
        sending = true
        text = ""
        container.presence.chatLog?.join(place: place, name: name, now: Self.now)
        Task {
            defer { sending = false }
            do {
                try await chat.sendMessage(schoolId: place.chatId, text: message, replyTo: nil)
            } catch {
                if text.isEmpty { text = message }
                ErrorPresenter.shared.show(L("chat_send_failed"))
            }
        }
    }

    private func loadSchool(_ id: String) async {
        school = try? await container.getSchoolById.invoke(id: id)
        today = (try? await container.getTodayScores.invoke(ids: [id]))?.first
    }

    private func resolve(_ uids: [String]) async {
        for uid in Set(uids) where uid != me && names[uid] == nil {
            guard let p = try? await container.getPublicProfile.invoke(uid: uid) else { continue }
            names[uid] = p.username ?? p.displayName ?? ""
            if let url = p.photoUrl { photos[uid] = url }
        }
    }

    private static var now: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
}

/// A quién se abre desde un chat.
struct PersonTarget: Identifiable, Hashable {
    let uid: String
    let name: String
    var id: String { uid }
}

struct PlaceChatView: View {
    let name: String
    @StateObject private var vm: PlaceChatModel
    @StateObject private var presence: PlacePresenceModel
    @Environment(\.dismiss) private var dismiss
    @State private var peopleOpen = false
    @State private var openChat: PersonTarget?
    @State private var openProfile: String?

    init(place: PresencePlace, name: String) {
        self.name = name
        _vm = StateObject(wrappedValue: PlaceChatModel(place: place, name: name))
        _presence = StateObject(wrappedValue: PlacePresenceModel(place: place, name: name))
    }

    init(schoolId: String, schoolName: String) { self.init(place: PresencePlaceSchool(id: schoolId), name: schoolName) }

    init(gymId: Int64, gymName: String) { self.init(place: PresencePlaceGym(id: gymId), name: gymName) }

    var body: some View {
        VStack(spacing: 8) {
            FloatingHeader {
                FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back")) { dismiss() }.frame(width: 44)
                Text(vm.school?.name ?? name).font(Cumbre.serif(19, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.7)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.trailing, 14)
            }
            .padding(.horizontal, Floating.side).padding(.top, 6)
            banner.padding(.horizontal, Floating.side)
            conversation
            ChatInputPill(text: $vm.text, enabled: !vm.sending, placeholder: L("school_chat_screen_v2_escribe_algo")) { vm.send() }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .hidesFloatingChrome()
        .task { await presence.load() }
        .onAppear { vm.start() }
        .onDisappear { vm.stop() }
        .sheet(isPresented: $presence.askingPrivacy) { HerePrivacySheet { presence.acceptPrivacy() } }
        .sheet(isPresented: $peopleOpen) {
            PresencePeopleSheet(people: presence.people, myUid: presence.myUid) { p in
                peopleOpen = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { openChat = PersonTarget(uid: p.uid, name: p.shownName) }
            }
        }
        .navigationDestination(item: $openChat) { ChatView(otherUid: $0.uid, otherName: $0.name) }
        .navigationDestination(isPresented: Binding(get: { openProfile != nil }, set: { if !$0 { openProfile = nil } })) {
            if let uid = openProfile { PublicProfileView(uid: uid) }
        }
    }

    private var banner: some View {
        HStack(spacing: 8) {
            Button { peopleOpen = true } label: {
                HStack(spacing: 9) {
                    if !presence.people.isEmpty {
                        HStack(spacing: -9) {
                            ForEach(presence.people.prefix(3), id: \.uid) { p in
                                AvatarCircle(url: p.photoUrl, size: 30, uid: p.uid).overlay(Circle().stroke(.white, lineWidth: 2))
                            }
                        }
                    }
                    VStack(alignment: .leading, spacing: 1) {
                        if presence.loaded {
                            Text(presence.people.isEmpty ? L("here_nobody") : L("here_count", presence.people.count)).font(.system(size: 15.5, weight: .bold)).lineLimit(1)
                        }
                        Text(placeLine).font(.system(size: 12.5)).lineLimit(2).multilineTextAlignment(.leading)
                    }
                    .foregroundStyle(.white)
                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            HereButton(model: presence)
        }
        .padding(12).frame(maxWidth: .infinity, minHeight: 92, alignment: .bottom)
        .background {
            ZStack {
                if vm.place is PresencePlaceGym {
                    LinearGradient(colors: [Color(red: 0.76, green: 0.25, blue: 0.05), Color(red: 0.48, green: 0.16, blue: 0.04)], startPoint: .top, endPoint: .bottom)
                } else {
                    LinearGradient(colors: [Color(red: 0.36, green: 0.32, blue: 0.25), Color(red: 0.23, green: 0.21, blue: 0.16)], startPoint: .top, endPoint: .bottom)
                    if let s = vm.school { AerialPhoto(lat: s.lat, lon: s.lon) }
                }
                LinearGradient(colors: [.black.opacity(0.15), .black.opacity(0.75)], startPoint: .top, endPoint: .bottom)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .shadow(color: .black.opacity(0.18), radius: 4, y: 2)
    }

    private var placeLine: String {
        if vm.place is PresencePlaceGym { return L("chat_place_gym") }
        guard let today = vm.today else { return vm.school?.location ?? "" }
        return L("chat_place_today", Int(today.todayScore), L(today.dryRock ? "chat_rock_dry" : "chat_rock_wet"))
    }

    private var conversation: some View {
        let list = vm.messages
        let days = chatDayStartIds(list.map { ($0.id, $0.createdAtMillis?.int64Value) })
        let runs = chatRunPositions(list.map(\.fromUid)) { i in i < list.count && days[list[i].id] != nil }
        let present = Set(presence.people.map(\.uid))
        return ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(Array(list.enumerated()), id: \.element.id) { i, m in
                        if let day = days[m.id] { ChatDayDivider(millis: day) }
                        OpenChatBubble(text: m.text, millis: m.createdAtMillis?.int64Value, mine: m.fromUid == vm.me, name: vm.nameFor(m.fromUid),
                                       present: present.contains(m.fromUid), run: runs[i], photoUrl: vm.photos[m.fromUid], uid: m.fromUid,
                                       onOpenProfile: { openProfile = m.fromUid },
                                       onTap: { openChat = PersonTarget(uid: m.fromUid, name: vm.nameFor(m.fromUid)) })
                            .id(m.id)
                    }
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
            .overlay { if vm.loading { ProgressView() } else if list.isEmpty { ChatEmptyState() } }
            .onChange(of: list.count) { _, _ in if let last = list.last?.id { withAnimation { proxy.scrollTo(last, anchor: .bottom) } } }
            .refreshable { await Task { await presence.load() }.value }
        }
        .frame(maxHeight: .infinity)
    }
}
