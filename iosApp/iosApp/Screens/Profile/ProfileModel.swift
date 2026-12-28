import SwiftUI
import Shared

/// De quién es el perfil que se ve. Gemelo de `ProfilePerson` (Android).
struct ProfilePerson: Equatable {
    let uid: String
    let own: Bool
    let name: String
    let handle: String
    let photoUrl: String?
    /// nil = todavía no se sabe: se enseña «—», nunca un cero inventado.
    var following: Int64?
    var followers: Int64?
    var premium = false
    var followsMe = false
    /// Privado y no me ha aceptado: solo se ve la cabecera.
    var locked = false
    /// Le tengo bloqueado.
    var blocked = false
    /// Sin conexión no se puede cambiar la foto.
    var offline = false

    /// Como lo piden las pantallas del diario: nil = lo mío.
    var uidOrNil: String? { own ? nil : uid }

    static func handle(_ username: String?, uid: String) -> String { username?.nilIfBlank ?? String(uid.prefix(8)) }
}

/// Mi perfil: quién soy y a quién sigo. Primero lo último guardado y, en cuanto llega, lo de ahora.
@MainActor
final class ProfileModel: ObservableObject {
    @Published private(set) var profile: PrivateProfile?
    @Published private(set) var followers: Int64?
    @Published private(set) var following: Int64?
    @Published private(set) var offline = false
    @Published private(set) var error: String?
    /// Solo admins: propuestas y aportaciones por revisar.
    @Published private(set) var pendingReview = 0

    private let c = AppDependencies.shared.container
    private let auth = AppDependencies.shared.authBridge

    var person: ProfilePerson? {
        profile.map {
            ProfilePerson(uid: $0.uid, own: true, name: $0.displayName ?? $0.username ?? "", handle: ProfilePerson.handle($0.username, uid: $0.uid),
                          photoUrl: photo($0), following: following, followers: followers, premium: $0.isPremium, offline: offline)
        }
    }

    /// Refresca sin vaciar lo que se ve.
    func load() async {
        if profile == nil, let saved = ProfileCache.shared.load(), saved.profile.uid == auth.currentUid() {
            profile = saved.profile
            followers = saved.followers
            following = saved.following
        }
        error = nil
        do {
            let p = try await c.getMyProfile.invoke()
            profile = p
            offline = false
            // Si los seguidores no llegan, se conservan los de antes y no se guardan ceros inventados.
            if let follow = try? await c.getFollowStatus.invoke(uid: p.uid) {
                followers = follow.followers
                following = follow.following
            }
            ProfileCache.shared.save(profile: p, followers: followers, following: following)
            await countPending(p)
        } catch is CancellationError {
            return
        } catch {
            if profile == nil { profile = minimal() }
            offline = true
            if profile == nil { self.error = ErrorPresenter.friendly(error) }
        }
    }

    private func countPending(_ p: PrivateProfile) async {
        guard p.isAdmin else { pendingReview = 0; return }
        async let submissions = try? c.getPendingSubmissions.invoke(status: nil)
        async let contributions = try? c.getPendingContributions.invoke(status: nil)
        let counts = await (submissions?.count, contributions?.count)
        if counts.0 != nil || counts.1 != nil { pendingReview = (counts.0 ?? 0) + (counts.1 ?? 0) }
    }

    /// Sin conexión y sin nada guardado: lo que se sabe de la cuenta con la que se ha entrado.
    private func minimal() -> PrivateProfile? {
        auth.currentUid().map {
            PrivateProfile(uid: $0, email: auth.currentEmail(), username: nil, displayName: auth.currentDisplayName(), photoUrl: auth.currentPhotoUrl(),
                           bio: nil, topGrade: nil, isPublic: true, isAdmin: false, isPremium: false, gender: nil, gearJson: nil)
        }
    }

    /// Sin foto propia, la de la cuenta de Google.
    private func photo(_ p: PrivateProfile) -> String? { p.photoUrl?.nilIfBlank ?? auth.currentPhotoUrl()?.nilIfBlank }
}
