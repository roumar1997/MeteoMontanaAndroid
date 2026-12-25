import SwiftUI
import Shared

/// Mi perfil: la pestaña. Gemela de `AccountScreen.kt`.
struct AccountView: View {
    /// false cuando es la pestaña: no hay hoja que cerrar.
    var showClose = true
    @StateObject private var me = ProfileModel()
    @StateObject private var journal = ProfileJournalModel()
    @StateObject private var gym = ProfileClimbModel()
    @StateObject private var rewards = RewardsModel()
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @Environment(\.scenePhase) private var phase
    @Environment(\.dismiss) private var dismiss
    @State private var posts: Int?
    @State private var route: ProfileRoute?
    @State private var sharing = false

    var body: some View {
        NavigationStack {
            Group {
                if let person = me.person {
                    ProfilePage(ProfilePageData(person: person, journal: journal.state, gym: gym, posts: posts, rewards: rewards.rewards, gymsOn: flags.flags.isGymsEnabled),
                                go: { route = $0 }, refresh: refresh, onPhotoChanged: { Task { await me.load() } }) { bar }
                } else if let error = me.error {
                    LoadErrorView(message: error) { Task { await refresh() } }
                } else { SkeletonProfileHeader().shimmer().padding(Floating.side).frame(maxHeight: .infinity, alignment: .top) }
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .profileRoutes($route)
            .fullScreenCover(isPresented: $sharing) { if let person = me.person { ProfileSharePage(person: person, journal: journal.state, rewards: rewards.rewards) } }
            // Al volver de otra pantalla: puede haber cambiado cualquier cosa de aquí.
            .onAppear { Task { await refresh() } }
            .onChange(of: phase) { old, now in if now == .active && old != .active { Task { await refresh() } } }
        }
        .onTabReselect(.profile) { if !showClose { route = nil } }
    }

    private var bar: some View {
        FloatingHeader {
            if showClose { FloatingHeaderIcon(icon: "xmark", label: L("common_close")) { dismiss() }.frame(width: 44) }
            GuideHeaderIcon(topic: "profile").frame(maxWidth: 42)
            FloatingHeaderIcon(icon: "backpack", label: L("pf_gear")) { route = .gear }.frame(maxWidth: 42)
            FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("pf_share")) { sharing = true }.frame(maxWidth: 42)
            FloatingHeaderIcon(icon: "gearshape", label: L("pf_settings")) { route = .settings }.frame(maxWidth: 42)
            // Lo que hay por revisar se ve sin entrar.
            if me.profile?.isAdmin == true { FloatingHeaderIcon(icon: "shield", label: "Admin", badge: me.pendingReview) { route = .admin }.frame(maxWidth: 42) }
            Spacer(minLength: 4)
            if flags.flags.isGymsEnabled { LogWorkoutPill { Task { await gym.load(uid: nil) } } }
        }
    }

    private func refresh() async {
        async let a: Void = me.load()
        async let b: Void = journal.load(uid: nil)
        async let c: Void = rewards.load(uid: nil)
        async let d: Void = loadGym()
        async let e = try? AppDependencies.shared.container.getFeedPostCount.invoke(uid: nil)
        if let count = await e { posts = count.intValue }
        _ = await (a, b, c, d)
    }

    private func loadGym() async { if flags.flags.isGymsEnabled { await gym.load(uid: nil) } }
}

/// «?» de la cabecera: la guía de la pantalla o, si no la tiene, su ayuda.
struct GuideHeaderIcon: View {
    let topic: String
    @State private var help = false
    var body: some View {
        FloatingHeaderIcon(icon: "questionmark.circle", label: L("Ayuda")) { if !GuideStore.shared.start(topic) { help = true } }.guidePulse(topic)
            .sheet(isPresented: $help) { HelpSheet(topicKey: topic) }
    }
}
