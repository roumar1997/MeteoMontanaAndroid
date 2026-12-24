import SwiftUI
import Shared

/// Los mensajes de un grupo o de una quedada.
@MainActor
private final class GroupSource: ConversationSource {
    let convId: String
    private let chat = AppDependencies.shared.container.chatService

    init(convId: String) { self.convId = convId }

    func observe(limit: Int32, onEach: @MainActor ([ChatServiceChatMessage]) async -> Void) async {
        guard let chat else { return }
        for await list in chat.observeMessages(convId: convId, limit: limit) { await onEach(list) }
    }

    func seen() async { try? await chat?.markRead(convId: convId) }

    func send(_ text: String, reply: ChatServiceChatMessage?) async throws {
        guard let chat else { throw CancellationError() }
        try await chat.sendGroupMessage(convId: convId, text: text, replyToId: reply?.id, replyText: reply?.text, replyFromUid: reply?.fromUid)
        try? await AppDependencies.shared.container.chatPushApi.notifyGroup(convId: convId, preview: ChatLinks.shared.preview(raw: text))
    }
}

/// La quedada de un chat, si es de una: lo que enseña su tarjeta de arriba.
@MainActor
final class MeetupChatModel: ObservableObject {
    @Published private(set) var meetup: Meetup?
    /// Nota de la escuela para el primer día.
    @Published private(set) var dayScore: Int?
    private var backpack: String?
    private let c = AppDependencies.shared.container
    let me = AppDependencies.shared.authBridge.currentUid() ?? ""

    func load(convId: String) async {
        backpack = try? await c.getMyProfile.invoke().gearJson
        guard let found = (try? await c.getMeetupByConversation.execute(conversationId: convId)) ?? nil else { return }
        meetup = found
        guard !found.schoolId.isEmpty, let day = found.days.first else { return }
        dayScore = (try? await c.getRangeScores.invoke(ids: [found.schoolId], dates: [day]))?.first?.days.first.map { Int($0.score) }
    }

    /// Material pedido y cubierto, con mi mochila sumada; vacío si no se pidió.
    var gearLines: [MeetupGearLine] {
        guard let meetup else { return [] }
        return MeetupGearStatus.shared.lines(meetup: MeetupGearStatus.shared.withMochilas(meetup: meetup, mochilas: [me: backpack]))
    }

    var gearSummary: String? {
        meetup.flatMap { totalGearSummary($0.members, discipline: $0.discipline, gym: $0.isGymMeetup).nilIfBlank }
    }

    func saveGear(_ json: String) async {
        guard let meetup else { return }
        do { self.meetup = try await c.updateMyGear.execute(meetupId: meetup.id, gearJson: json) } catch {
            ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown")))
        }
    }

    /// El enlace de invitación lo da el servidor, solo a quien ya está dentro.
    func invite() async {
        guard let meetup else { return }
        do {
            let link = try await c.meetupApi.getInviteLink(id: meetup.id)
            shareItems([MeetupShareText.shared.of(name: meetup.name, place: nil, days: [], link: link, lang: LanguageManager.shared.effectiveCode)])
        } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
    }
}

/// Chat de un grupo o de una quedada; en una quedada, arriba va su tarjeta. Gemelo de `GroupChatScreen.kt`.
struct GroupChatView: View {
    private let convId: String
    @StateObject private var chat: ConversationModel
    @StateObject private var meetup = MeetupChatModel()
    @State private var name: String
    @State private var route: ChatRoute?
    @State private var editingGear = false

    init(convId: String, groupName: String) {
        self.convId = convId
        _name = State(initialValue: groupName)
        _chat = StateObject(wrappedValue: ConversationModel(source: GroupSource(convId: convId), group: true))
    }

    var body: some View {
        ConversationPage(title: name.isEmpty ? L("w_group") : name, chat: chat, closedReason: L("group_chat_screen_v2_ya_no_eres_miembro_de"), route: $route,
                         titleRoute: meetup.meetup.map { .meetup($0.id) }, leading: { EmptyView() }, actions: { ChatMuteIcon(chatId: convId) }, banner: {
            if let m = meetup.meetup {
                MeetupChatCard(meetup: m, model: meetup, onOpen: { route = .meetup(m.id) }, onInvite: { Task { await meetup.invite() } }, onGear: { editingGear = true })
            }
        })
        .sheet(isPresented: $editingGear) {
            if let m = meetup.meetup {
                EditGearSheet(discipline: m.discipline, currentGearJson: m.members.first { $0.uid == meetup.me }?.gearJson, gym: m.isGymMeetup, placeName: m.placeName ?? m.schoolName,
                              members: m.members, myUid: meetup.me) { json in Task { await meetup.saveGear(json) } }
            }
        }
        .task { await meetup.load(convId: convId) }
        .task { await watch() }
    }

    /// Cómo se llama y si sigo dentro.
    private func watch() async {
        guard let service = AppDependencies.shared.container.chatService else { return }
        for await all in service.observeMyConversations() {
            guard let mine = all.first(where: { $0.id == convId }) else { continue }
            name = mine.name ?? name
            chat.canWrite = mine.participants.contains(chat.me)
            chat.clearedAt = mine.clearedAtMillis
        }
    }
}

/// Arriba del chat de una quedada: dónde y cuándo, el material que hay o falta, y lo que más se usa. Gemela de `MeetupChatCard.kt`.
private struct MeetupChatCard: View {
    let meetup: Meetup
    @ObservedObject var model: MeetupChatModel
    let onOpen: () -> Void
    let onInvite: () -> Void
    let onGear: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(action: onOpen) {
                HStack(spacing: 12) {
                    if meetup.isGymMeetup {
                        Circle().fill(ChatArt.gym).frame(width: 46, height: 46).overlay(Image(systemName: "person.2").font(.system(size: 19)).foregroundStyle(.white))
                    } else { ScoreRing(score: model.dayScore, size: 46) }
                    VStack(alignment: .leading, spacing: 1) {
                        Text(meetup.placeName ?? meetup.schoolName ?? meetup.name).font(.system(size: 15, weight: .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        Text([meetup.days.first.map { MeetupDays.label($0) }, LP("chat_header_people", meetup.members.count)].compactMap { $0 }.joined(separator: " · "))
                            .font(.system(size: 13)).foregroundStyle(Cumbre.ink2).lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    MenuChevron()
                }
                .multilineTextAlignment(.leading).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            gear
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    if let lat = meetup.schoolLat, let lon = meetup.schoolLon {
                        pill("arrow.triangle.turn.up.right.diamond", "group_chat_screen_v3_como_llegar") { openDirections(lat: lat.doubleValue, lon: lon.doubleValue) }
                    }
                    pill("person.badge.plus", "chat_invite", onInvite)
                    if !MeetupGearItem.shared.forPlace(discipline: meetup.discipline, gym: meetup.isGymMeetup).isEmpty { pill("backpack", "meetup_detail_my_gear", onGear) }
                }
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 10).floatingCard()
    }

    @ViewBuilder private var gear: some View {
        let lines = model.gearLines
        if !lines.isEmpty {
            FlowLayoutView(spacing: 6) {
                ForEach(lines, id: \.item) { l in
                    let label = gearItemLabel(l.item)
                    tag(l.ok ? "✓ \(label)" : L("meetup_list_gear_missing", label.lowercased()), l.ok ? Cumbre.ok : Cumbre.bad)
                }
            }
        } else if let summary = model.gearSummary { tag(summary, Cumbre.ok) }
    }

    private func tag(_ text: String, _ color: Color) -> some View {
        Text(text).font(.system(size: 11.5, weight: .semibold)).foregroundStyle(color).padding(.horizontal, 9).padding(.vertical, 3).background(color.opacity(0.15), in: Capsule())
    }

    private func pill(_ icon: String, _ key: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 14))
                Text(L(key)).font(.system(size: 12.5, weight: .semibold)).lineLimit(1)
            }
            .foregroundStyle(Cumbre.ink2).padding(.leading, 10).padding(.trailing, 13).frame(minHeight: 38).background(Cumbre.paper, in: Capsule())
        }
        .buttonStyle(.plain)
    }
}
