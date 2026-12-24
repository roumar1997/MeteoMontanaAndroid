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
            // Al volver de otra pantalla: puede haber cambiado cualquier cosa de aquí.
            .onAppear { Task { await refresh() } }
            .onChange(of: phase) { old, now in if now == .active && old != .active { Task { await refresh() } } }
        }
    }

    private var bar: some View {
        FloatingHeader {
            if showClose { FloatingHeaderIcon(icon: "xmark", label: L("common_close")) { dismiss() }.frame(width: 44) }
            GuideHeaderIcon(topic: "profile").frame(width: 42)
            FloatingHeaderIcon(icon: "backpack", label: L("pf_gear")) { route = .gear }.frame(width: 42)
            FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("pf_share")) { Task { await share() } }.frame(width: 42)
            // En el iPhone de un admin, lo que hay por revisar se ve sin entrar.
            FloatingHeaderIcon(icon: "gearshape", label: L("pf_settings"), badge: me.pendingReview) { route = .settings }.frame(width: 42)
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

    private func share() async {
        guard let p = me.profile else { return }
        await ShareProfileImage.share(p.uid, username: p.username, name: p.displayName, photoUrl: me.person?.photoUrl, topGrade: p.topGrade, bio: p.bio, journal: journal.state)
    }
}

extension ShareProfileImage {
    /// Lo que no se sabe todavía no sale en la imagen: un cero sería mentira.
    static func share(_ uid: String, username: String?, name: String?, photoUrl: String?, topGrade: String?, bio: String?, journal: ProfileJournalState) async {
        let user = username?.nilIfBlank
        let stats = journal.stats
        await share(handle: user ?? uid, displayLabel: user.map { "@\($0)" } ?? name?.nilIfBlank ?? L("w_user"), username: user, photoUrl: photoUrl, topGrade: topGrade, bio: bio,
                    boulders: stats.map { Int($0.boulderCount) }, routes: stats.map { Int($0.routeCount) }, schools: stats.map { Int($0.schoolCount) })
    }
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
