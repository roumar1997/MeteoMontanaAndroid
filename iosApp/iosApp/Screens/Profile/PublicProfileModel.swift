import SwiftUI
import Shared

/// El perfil de otra persona. `uid` puede ser su uid o su usuario (las menciones solo conocen el usuario): en cuanto llega,
/// todo lo demás va con el uid de verdad.
@MainActor
final class PublicProfileModel: ObservableObject {
    @Published private(set) var profile: PublicProfile?
    @Published private(set) var status: FollowStatus?
    @Published private(set) var error: String?
    @Published private(set) var busy = false
    @Published private(set) var posts: Int?
    /// Seguir, bloquear… que no se ha podido hacer.
    @Published var failure: String?
    private let c = AppDependencies.shared.container
    private let me = AppDependencies.shared.authBridge.currentUid()

    var isMe: Bool { profile?.uid == me }

    var person: ProfilePerson? {
        profile.map {
            ProfilePerson(uid: $0.uid, own: false, name: $0.displayName?.nilIfBlank ?? $0.username ?? "", handle: ProfilePerson.handle($0.username, uid: $0.uid),
                          photoUrl: $0.photoUrl, following: status?.following, followers: status?.followers, followsMe: status?.theyFollowMe ?? false, locked: $0.locked)
        }
    }

    /// Refresca sin vaciar; el error solo sale si no había nada.
    func load(_ uid: String) async {
        error = nil
        do {
            let p = try await c.getPublicProfile.invoke(uid: profile?.uid ?? uid)
            profile = p
            if let s = try? await c.getFollowStatus.invoke(uid: p.uid) { status = s }
            if p.locked { posts = nil } else if let n = try? await c.getFeedPostCount.invoke(uid: p.uid) { posts = n.intValue }
        } catch is CancellationError {
            return
        } catch { if profile == nil { self.error = ErrorPresenter.friendly(error) } }
    }

    /// Seguir, dejar de seguir o retirar la solicitud; después se vuelve a leer, porque puede abrirse o cerrarse el perfil.
    func toggleFollow() async {
        guard let uid = profile?.uid, let s = status, !busy else { return }
        busy = true
        defer { busy = false }
        do {
            if s.iFollowThem || s.requestPending { _ = try await c.unfollowUser.invoke(uid: uid) } else { _ = try await c.followUser.invoke(uid: uid) }
            await load(uid)
        } catch { failure = ErrorPresenter.friendly(error) }
    }
}
