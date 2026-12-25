import SwiftUI
import Shared

/// Rocódromo donde se crea la quedada (el asistente lo enseña fijado y solo pregunta cuándo).
struct GymPlace: Identifiable, Hashable {
    let id: Int64
    let name: String
}

private enum GymSheet: String, Identifiable {
    case report, people, undo
    var id: String { rawValue }
}

/// La ficha de un rocódromo. Lo que no se sabe sale como «Sin confirmar», nunca como «No». Gemela de `GymDetailScreen.kt`.
struct GymDetailView: View {
    let gymId: Int64
    @StateObject private var vm: GymDetailModel
    @StateObject private var presence: PlacePresenceModel
    @Environment(\.dismiss) private var dismiss
    @State private var sheet: GymSheet?
    @State private var training = false
    @State private var chatOpen = false
    @State private var chatWith: PersonTarget?
    @State private var web: WebLink?
    @State private var meetupPlace: GymPlace?
    @State private var openMeetupId: String?
    @State private var nav: ProfileRoute?
    @State private var user: UserLocation?

    init(gymId: Int64) {
        self.gymId = gymId
        let vm = GymDetailModel(gymId: gymId)
        _vm = StateObject(wrappedValue: vm)
        _presence = StateObject(wrappedValue: PlacePresenceModel(place: PresencePlaceGym(id: gymId), name: vm.gym?.name ?? ""))
    }

    var body: some View {
        page
            .toolbar(.hidden, for: .navigationBar)
            .task { await vm.load() }
            .task { await locate() }
            .task { await presence.load() }
            .onChange(of: presence.here) { _, here in if here { Task { await vm.hereMarked() } } }
            .sheet(isPresented: $presence.askingPrivacy) { HerePrivacySheet { presence.acceptPrivacy() } }
            .sheet(item: $sheet) { sheetContent($0) }
            .sheet(item: $web) { link in SafariSheet(url: link.url).ignoresSafeArea() }
            .failureSheet($vm.failure)
            .sheet(isPresented: $training, onDismiss: { vm.refreshTrained() }, content: { if let gym = vm.gym { WorkoutPage(gym: gym).risen() } })
            .sheet(item: $meetupPlace) { place in
                NavigationStack {
                    CreateMeetupView(onCreated: { id in
                        meetupPlace = nil
                        openMeetupId = id
                    }, gym: place)
                }
                .risen()
            }
            .profileRoutes($nav)
            .navigationDestination(isPresented: $chatOpen) { if let gym = vm.gym { PlaceChatView(gymId: gym.id, gymName: gym.name) } }
            .navigationDestination(item: $chatWith) { ChatView(otherUid: $0.uid, otherName: $0.name) }
            .navigationDestination(isPresented: Binding(get: { openMeetupId != nil }, set: { if !$0 { openMeetupId = nil } })) {
                if let id = openMeetupId { MeetupDetailView(meetupId: id) }
            }
    }

    private var page: some View {
        VStack(spacing: 0) {
            FullPage(title: vm.gym?.name ?? L("pf_gym_unknown"), onClose: { dismiss() }, actions: {
                if let gym = vm.gym {
                    GymFavoriteStar(isFavorite: vm.favorite) { vm.toggleFavorite() }
                    FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("gym_share")) { shareItems([GymLinksIOS.shareText(gym)]) }.frame(width: 40)
                }
            }, content: {
                if let gym = vm.gym { content(gym) } else {
                    LoadNotice(loading: !vm.loadFailed, error: vm.loadFailed ? L("gp_load_failed") : nil) { await vm.load() }
                }
            }, footer: { EmptyView() })
            if let gym = vm.gym, !gym.closed {
                Rectangle().fill(Cumbre.rule).frame(height: 1)
                WeightedRow(spacing: 8) {
                    WideButton(L("gv_log"), icon: "plus") { training = true }.rowWeight(1)
                    WideButton(L("gym_meetup_short"), look: .soft, icon: "person.2") { meetupPlace = GymPlace(id: gym.id, name: gym.name) }.rowWeight(1)
                }
                .padding(.horizontal, Floating.side).padding(.vertical, 10)
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        // Con los botones de abajo, el círculo del asistente taparía «Crear quedada».
        .assistantRoom(hidden: vm.gym.map { !$0.closed } ?? false)
    }

    @ViewBuilder private func content(_ gym: Gym) -> some View {
        GymPlaceCard(gym: gym, distanceKm: user.map { Geo.shared.haversineKm(lat1: $0.lat, lon1: $0.lon, lat2: gym.lat, lon2: gym.lon) }) { web = WebLink(url: $0) }
        GymPeopleCard(presence: presence, onPeople: { sheet = .people }, onChat: { chatOpen = true })
        MenuCard {
            MenuRow(icon: "book", label: L("gp_history"), detail: vm.trainedToday ? L("gym_train_done") : nil) { nav = .gymVisit(gym.id, uid: nil) }
            if vm.trainedToday {
                RowRule()
                MenuRow(icon: "trash", label: L("gp_undo_row"), action: { sheet = .undo }, trailing: { EmptyView() })
            }
        }
        GymInfoSections(gym: gym)
        GymImproveCard(gym: gym) { sheet = .report }
        GymFooterNotes(gym: gym)
    }

    @ViewBuilder private func sheetContent(_ which: GymSheet) -> some View {
        switch which {
        case .report: if let gym = vm.gym { GymReportSheet(gym: gym) }
        case .people:
            PresencePeopleSheet(people: presence.people, myUid: presence.myUid) { p in
                sheet = nil
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { chatWith = PersonTarget(uid: p.uid, name: p.shownName) }
            }
        case .undo: ConfirmSheet(title: L("gp_undo_title"), text: L("gp_undo_text"), confirm: L("gp_undo")) { vm.removeTodaysSession() }
        }
    }

    private func locate() async {
        guard AppDependencies.shared.locationBridge.hasPermission() else { return }
        user = (try? await AppDependencies.shared.container.locationProvider?.current()) ?? nil
    }
}
