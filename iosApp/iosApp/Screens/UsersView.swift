import SwiftUI
import Shared

/// El perfil de otra persona. Gemela de `PublicProfileScreen.kt`; lo de administrar vive solo aquí, en el iPhone.
struct PublicProfileView: View {
    private enum Ask: Identifiable { case moderation, report, stop, admin; var id: Self { self } }

    /// Su uid o su usuario.
    let uid: String
    @StateObject private var vm = PublicProfileModel()
    @StateObject private var journal = ProfileJournalModel()
    @StateObject private var gym = ProfileClimbModel()
    @StateObject private var rewards = RewardsModel()
    @StateObject private var admin = ProfileAdminModel()
    @ObservedObject private var moderation = ModerationStore.shared
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @Environment(\.dismiss) private var dismiss
    @State private var route: ProfileRoute?
    @State private var sharing = false
    @State private var ask: Ask?

    var body: some View {
        Group {
            if let person {
                ProfilePage(ProfilePageData(person: person, journal: journal.state, gym: gym, posts: vm.posts, rewards: rewards.rewards, gymsOn: flags.flags.isGymsEnabled),
                            go: { route = $0 }, refresh: refresh) { bar(person) }
            } else {
                VStack(spacing: 0) {
                    FloatingHeader { back; Spacer() }.padding(.horizontal, Floating.side).padding(.top, 6)
                    if let error = vm.error { LoadErrorView(message: error) { Task { await refresh() } } } else {
                        SkeletonProfileHeader().shimmer().padding(Floating.side).frame(maxHeight: .infinity, alignment: .top)
                    }
                }
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .profileRoutes($route)
        .sheet(isPresented: $sharing) { if let person = vm.person { ProfileSharePage(person: person, journal: journal.state, rewards: rewards.rewards).risen() } }
        .task { await refresh(); await moderation.loadBlocked() }
        // Bloquear quita el seguirse de los dos lados: se vuelve a leer cómo queda.
        .onChange(of: blocked) { _, _ in Task { await refresh() } }
        .sheet(item: $ask) { sheet($0) }
        .failureSheet($vm.failure)
    }

    private var person: ProfilePerson? {
        var p = vm.person
        p?.blocked = blocked
        return p
    }

    private var blocked: Bool { vm.profile.map { moderation.blocked.contains($0.uid) } ?? false }

    private var back: some View { FloatingHeaderIcon(icon: "chevron.left", label: L("common_back")) { dismiss() }.frame(width: 44) }

    private func bar(_ p: ProfilePerson) -> some View {
        FloatingHeader {
            back
            if admin.state != nil {
                FloatingHeaderIcon(icon: "shield", label: L("Admin"), badge: admin.alerts, tint: admin.alerts > 0 ? Cumbre.bad : Cumbre.terra) { ask = .admin }.frame(minWidth: 34, maxWidth: 42)
            }
            Spacer(minLength: 4)
            if !p.locked && !vm.isMe && !blocked { FloatingHeaderIcon(icon: "bubble.left", label: L("pf_message")) { route = .chat(uid: p.uid, name: p.name.nilIfBlank ?? p.handle) }.frame(minWidth: 34, maxWidth: 42) }
            FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("pf_share")) { sharing = true }.frame(minWidth: 34, maxWidth: 42)
            if !vm.isMe {
                FloatingHeaderIcon(icon: "flag", label: L("pf_report")) { ask = .moderation }.frame(minWidth: 34, maxWidth: 42)
                follow
            }
        }
    }

    /// Mientras no se sabe si le sigo, no hay botón.
    @ViewBuilder private var follow: some View {
        if blocked {
            FloatingPill(L("w_unblock"), leading: "person.badge.plus", minHeight: 38) { if let id = vm.profile?.uid { Task { await moderation.unblock(id) } } }
        } else if let s = vm.status {
            if s.iFollowThem || s.requestPending {
                FloatingPill(L(s.iFollowThem ? "pf_unfollow" : "pf_requested"), leading: s.iFollowThem ? "checkmark" : "clock", minHeight: 38) { ask = .stop }.disabled(vm.busy)
            } else {
                FloatingAction(label: L(s.theyFollowMe ? "pf_follow_back" : "pf_follow"), icon: "person.badge.plus") { toggleFollow() }.disabled(vm.busy)
            }
        }
    }

    private func toggleFollow() {
        Task {
            await vm.toggleFollow()
            await loadClimbing()   // seguir puede abrir lo suyo, y dejar de seguir cerrarlo
        }
    }

    private func refresh() async {
        await vm.load(uid)
        await loadClimbing()
        if let p = vm.profile { await admin.load(p.uid) }
    }

    private func loadClimbing() async {
        guard let p = vm.profile else { return }
        async let title: Void = rewards.load(uid: p.uid)
        if !p.locked {
            async let climbs: Void = journal.load(uid: p.uid)
            if flags.flags.isGymsEnabled { await gym.load(uid: p.uid) }
            await climbs
        }
        await title
    }

    // MARK: Hojas

    @ViewBuilder private func sheet(_ a: Ask) -> some View {
        let id = vm.profile?.uid ?? uid
        let who = vm.profile?.username?.nilIfBlank.map { "@\($0)" } ?? vm.profile?.shownName ?? ""
        switch a {
        case .moderation:
            FloatingSheet(title: who) {
                SheetAction(icon: "flag", label: L("pf_report_user")) { then(.report) }
                if moderation.blocked.contains(id) {
                    SheetAction(icon: "person.badge.plus", label: L("w_unblock")) { ask = nil; Task { await moderation.unblock(id) } }
                } else {
                    SheetAction(icon: "person.badge.minus", label: L("pf_block"), detail: L("pf_block_note"), tint: Cumbre.bad) { ask = nil; Task { await moderation.block(id) } }
                }
            }
        case .report:
            ReportSheet(title: L("public_profile_screen_v2_denunciar_usuario"), authorLabel: who) { reason, alsoBlock, details in
                await moderation.report(targetType: "USER", targetId: id, reason: reason, details: details, alsoBlockUid: alsoBlock ? id : nil)
            }
        case .stop:
            StopFollowingSheet(name: vm.profile?.shownName ?? "", pending: vm.status?.iFollowThem != true) { toggleFollow() }
        case .admin: ProfileAdminSheet(vm: admin, title: who)
        }
    }

    /// Una hoja no puede abrir otra hasta que se ha ido.
    private func then(_ next: Ask) {
        ask = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { ask = next }
    }
}

// MARK: - Avatar reutilizable

struct AvatarCircle: View {
    let url: String?
    let size: CGFloat
    /// De quién es la foto: con él se pinta la aureola de su título (Álvaro, 2026-10-19). nil = sin aureola.
    var uid: String? = nil
    /// Con él, quien no tiene foto sale con su inicial y su color, igual que en Android.
    var name: String?
    /// Con todas las figuras del efecto dando vueltas; quien lo pide ya les deja sitio alrededor.
    var animated = false
    @State private var image: UIImage?
    @ObservedObject private var badges = UserBadgeStore.shared
    /// Quien solo sabe de quién es (un comentario) no trae la foto: la pone la misma llamada que la aureola.
    private var photo: String? { url ?? uid.flatMap { badges.badges[$0]?.photoUrl } }
    /// Lleva hadas o dragones animados (foto grande con efecto y título visible).
    private var effectRoom: Bool {
        guard !animated, size >= 60, let b = uid.flatMap({ badges.badges[$0] }), !b.titleHidden else { return false }
        return TitleEffectsModel.shared.find(b.titleEffect) != nil
    }
    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                placeholder
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle()).contentShape(Circle())
        .overlay(Circle().stroke(Cumbre.rule, lineWidth: 1))
        .overlay(AvatarRing(badge: uid.flatMap { badges.badges[$0] }, size: size, animated: animated || size >= 60))
        // Con hadas o dragones animados (perfil): hueco encima y debajo para que no se corten ni tapen el nombre.
        .padding(.top, effectRoom ? size * 0.5 : 0)
        .padding(.bottom, effectRoom ? size * 0.42 : 0)
        .onAppear { badges.want(uid) }
        // Caché en disco (igual que las fotos de piedras): el avatar se ve SIN
        // conexión una vez descargado. AsyncImage no persistía en disco → offline
        // quedaba en el placeholder aunque tuviéramos la URL cacheada.
        .task(id: photo) {
            image = nil
            guard let url = photo, !url.isEmpty else { return }
            if let img = await ImageCache.image(url, maxPixel: max(300, Int(size * 3))) { image = img }
        }
    }

    @ViewBuilder private var placeholder: some View {
        if let initial = name?.trimmingCharacters(in: CharacterSet(charactersIn: "@ ")).first {
            ZStack {
                personFill(uid ?? "")
                Text(String(initial).uppercased()).font(.system(size: size * 0.38, weight: .semibold)).foregroundStyle(.white)
            }
        } else {
            Image(systemName: "person.crop.circle.fill").resizable().foregroundStyle(Cumbre.ink3)
        }
    }
}

// MARK: - Lista de seguidores / seguidos

