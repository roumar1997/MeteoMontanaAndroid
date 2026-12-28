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
            let since = c.follows.moment()
            if let s = try? await c.getFollowStatus.invoke(uid: p.uid) {
                status = s
                c.follows.know(uid: p.uid, status: s, since: since)
            }
            if p.locked { posts = nil } else if let n = try? await c.getFeedPostCount.invoke(uid: p.uid) { posts = n.intValue }
        } catch is CancellationError {
            return
        } catch { if profile == nil { self.error = ErrorPresenter.friendly(error) } }
    }

    /// Seguir, dejar de seguir o retirar la solicitud; después se vuelve a leer, porque puede abrirse o cerrarse el perfil.
    func toggleFollow() async {
        guard let p = profile, let s = status, !busy else { return }
        busy = true
        defer { busy = false }
        do {
            // Lo que dice el botón que se ha tocado.
            c.follows.know(uid: p.uid, status: s, since: Int64.max)
            status = FollowMark.companion.afterTap(status: s, isPublic: p.isPublic)
            try await c.follows.toggle(uid: p.uid)
            await load(p.uid)
        } catch { status = s; failure = ErrorPresenter.friendly(error) }
    }
}
