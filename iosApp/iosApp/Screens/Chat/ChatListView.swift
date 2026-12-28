import SwiftUI
import Shared

/// Todos tus chats. Arriba, los sitios donde hay gente ahora mismo. Gemela de `ChatListScreen.kt`.
struct ChatListView: View {
    @StateObject private var model = ChatListModel()
    @Environment(\.dismiss) private var dismiss
    @State private var filter = ChatFilter.all
    @State private var query = ""
    @State private var writing = false
    @State private var newGroup = false
    @State private var deleting: ChatRow?
    @State private var route: ChatRoute?
    @FocusState private var searching: Bool

    var body: some View {
        VStack(spacing: 0) {
            header
            list
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .navigationDestination(item: $route) { $0.screen }
        .navigationDestination(isPresented: $newGroup) {
            NewGroupView { id, name in
                newGroup = false
                after { route = .group(id: id, name: name) }
            }
        }
        .sheet(isPresented: $writing) {
            NewChatSheet { person in
                writing = false
                after { route = .person(person) }
            }
        }
        .sheet(isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } })) {
            if let row = deleting { ConfirmSheet(title: L("chat_delete_title"), text: L("chat_delete_note"), confirm: L("chat_list_screen_v2_borrar")) { model.delete(row) } }
        }
        .onAppear { model.start() }
        .onDisappear { model.stop() }
    }

    private func after(_ action: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: action) }

    private var header: some View {
        HStack(spacing: 0) {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), tint: Cumbre.ink) { dismiss() }.frame(width: 44)
            Text(L("chat_list_screen_v2_chats")).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            GuideHelpButton(topicKey: "chat").buttonStyle(.plain).font(.system(size: 19)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44)
            FloatingHeaderIcon(icon: "person.badge.plus", label: L("chat_list_screen_v2_nuevo_grupo")) { newGroup = true }.frame(width: 44)
            FloatingHeaderIcon(icon: "square.and.pencil", label: L("chat_list_screen_v2_nuevo_mensaje_2")) { writing = true }.frame(width: 44)
        }
        .padding(.horizontal, 6).frame(minHeight: 52)
    }

    /// Una lista del sistema: es la que trae los gestos de borrar y marcar sin leer.
    private var list: some View {
        let shown = ChatRows.shared.visible(rows: model.rows, filter: filter, query: query)
        return List {
            Group {
                FloatingSearchField(text: $query, placeholder: L("chat_list_search"), focused: $searching).floatingBar(radius: 20)
                filters
                if filter == .all, query.nilIfBlank == nil, !model.places.isEmpty {
                    PeopleNow(places: model.places) { route = .placeChat(id: $0.place.chatId, name: $0.name) }
                }
                if model.loading { SkeletonList(count: 7) { SkeletonPersonRow(avatar: 50) } } else if model.rows.isEmpty {
                    EmptyNotice(icon: "bubble.left", title: L("chat_list_screen_v2_aun_no_tienes_conversaciones"), note: L("chat_list_screen_v3_toca_el_lapiz_para_escribir"))
                } else if shown.isEmpty {
                    Text(L("chat_no_match")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity).padding(.vertical, 24)
                }
            }
            .listRowInsets(EdgeInsets(top: 4, leading: Floating.side, bottom: 4, trailing: Floating.side)).listRowSeparator(.hidden).listRowBackground(Color.clear)
            ForEach(Array(shown.enumerated()), id: \.element.key) { i, row in
                Button { open(row) } label: { ChatRowView(row: row, first: i == 0) }
                    .buttonStyle(.plain)
                    .listRowInsets(EdgeInsets()).listRowSeparator(.hidden)
                    .listRowBackground(UnevenRoundedRectangle(topLeadingRadius: i == 0 ? 20 : 0, bottomLeadingRadius: i == shown.count - 1 ? 20 : 0,
                                                              bottomTrailingRadius: i == shown.count - 1 ? 20 : 0, topTrailingRadius: i == 0 ? 20 : 0)
                        .fill(Cumbre.cardBg).padding(.horizontal, Floating.side))
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        Button { deleting = row } label: { Label(L("chat_list_screen_v2_borrar"), systemImage: "trash") }.tint(Color(hex: 0xB3261E))
                    }
                    .swipeActions(edge: .leading) {
                        if !(row.target is ChatTargetPlace) {
                            Button { model.markUnread(row) } label: { Label(L("chat_list_screen_no_leido"), systemImage: "bubble.left") }.tint(Cumbre.terraFill)
                        }
                    }
            }
        }
        .listStyle(.plain).scrollContentBackground(.hidden).environment(\.defaultMinListRowHeight, 1)
        .contentMargins(.bottom, Floating.bubbleRoom, for: .scrollContent).scrollDismissesKeyboard(.immediately)
    }

    private func open(_ row: ChatRow) {
        switch onEnum(of: row.target) {
        case .person(let t): route = .person(PersonTarget(uid: t.uid, name: row.title))
        case .group(let t): route = .group(id: t.convId, name: row.title)
        case .place(let t): route = .placeChat(id: t.place.chatId, name: t.name)
        }
    }

    private var filters: some View {
        let unread = model.rows.filter(\.pending).count
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ChoicePill(L("chat_filter_all"), filter == .all) { filter = .all }
                ChoicePill(L("chat_filter_new") + (unread > 0 ? " · \(unread)" : ""), filter == .unread) { filter = .unread }
                ChoicePill(L("chat_filter_meetups"), filter == .groups) { filter = .groups }
                ChoicePill(L("chat_filter_places"), filter == .places) { filter = .places }
            }
        }
    }
}

/// Empezar un chat con alguien a quien sigues o que te sigue.
private struct NewChatSheet: View {
    let onPick: (PersonTarget) -> Void
    @State private var contacts: [PublicProfile]?
    @State private var failure: String?
    @State private var query = ""
    @FocusState private var searching: Bool

    var body: some View {
        FloatingSheet(title: L("chat_list_screen_v2_nuevo_mensaje")) {
            if let contacts {
                if contacts.isEmpty { SheetNote(L("chat_list_screen_v2_sigue_a_alguien_o_que")) } else {
                    FloatingSearchField(text: $query, placeholder: L("chat_list_screen_v2_buscar_entre_seguidores_seguidos"), focused: $searching).padding(.vertical, 6)
                    LazyVStack(spacing: 0) {
                        ForEach(contacts.filter { SearchText.shared.matches($0, query) }, id: \.uid) { p in
                            Button { onPick(PersonTarget(uid: p.uid, name: ChatPeople.name(p))) } label: { ContactRow(person: p) { EmptyView() } }.buttonStyle(.plain)
                        }
                    }
                }
            } else { LoadNotice(loading: failure == nil, error: failure) { await load() } }
        } footer: { EmptyView() }
        .task { await load() }
    }

    private func load() async {
        failure = nil
        do { contacts = try await ChatPeople.contacts() } catch { failure = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
    }
}

extension SearchText {
    /// Por su @usuario o por su nombre.
    func matches(_ p: PublicProfile, _ query: String) -> Bool {
        let q = normalize(text: query.trimmingCharacters(in: .whitespaces))
        return q.isEmpty || [p.username, p.displayName].contains { $0.map { normalize(text: $0).contains(q) } ?? false }
    }
}

struct ContactRow<Trailing: View>: View {
    let person: PublicProfile
    @ViewBuilder let trailing: () -> Trailing
    var body: some View {
        HStack(spacing: 12) {
            AvatarCircle(url: person.photoUrl, size: 40, uid: person.uid, name: ChatPeople.name(person))
            Text(ChatPeople.name(person)).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
            trailing()
        }
        .padding(.vertical, 8).contentShape(Rectangle())
    }
}
