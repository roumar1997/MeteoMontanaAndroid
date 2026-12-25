import SwiftUI
import Shared

enum FollowListMode { case followers, following }
enum FollowMark { case none, following, requested }

/// A quién sigo, para el botón de cada fila. Mientras no se sabe, no hay botón: «Seguir» a quien ya sigues engaña.
@MainActor
final class FollowModel: ObservableObject {
    @Published private(set) var marks: [String: FollowMark] = [:]
    @Published private(set) var busy = Set<String>()
    @Published var failure: String?
    let me = AppDependencies.shared.authBridge.currentUid()
    /// nil = aún no se sabe a quién sigo.
    private var followed: Set<String>?
    private let c = AppDependencies.shared.container

    func know(_ uids: Set<String>) {
        followed = uids
        for uid in uids { marks[uid] = .following }
    }

    /// Lo que ya dice otra respuesta del servidor sobre una persona.
    func know(_ uid: String, _ mark: FollowMark) { marks[uid] = mark }

    @discardableResult func load() async -> Set<String>? {
        guard let me, let people = try? await c.getFollowing.invoke(uid: me) else { return nil }
        let uids = Set(people.map { $0.uid })
        know(uids)
        return uids
    }

    /// La lista no dice si hay una solicitud pendiente: se pregunta por cada persona que se ve.
    func check(_ uid: String) async {
        guard uid != me, marks[uid] == nil, let s = try? await c.getFollowStatus.invoke(uid: uid) else { return }
        marks[uid] = Self.mark(s)
    }

    /// Seguir, dejar de seguir o retirar la solicitud. El botón cambia cuando el servidor lo ha hecho.
    func toggle(_ uid: String) async {
        guard let mark = marks[uid], !busy.contains(uid) else { return }
        busy.insert(uid)
        defer { busy.remove(uid) }
        do {
            if mark == .none { _ = try await c.followUser.invoke(uid: uid) } else { _ = try await c.unfollowUser.invoke(uid: uid) }
            // Si es privado queda pedida, no seguida: lo dice el servidor.
            if let s = try? await c.getFollowStatus.invoke(uid: uid) { marks[uid] = Self.mark(s) } else { marks[uid] = mark == .none ? .following : FollowMark.none }
        } catch { failure = ErrorPresenter.friendly(error) }
    }

    static func mark(_ s: FollowStatus) -> FollowMark { s.iFollowThem ? .following : s.requestPending ? .requested : .none }
}

/// Seguir a alguien desde la lista. Dejar de seguir y retirar la solicitud se preguntan antes.
struct FollowPill: View {
    let uid: String
    let name: String
    @ObservedObject var model: FollowModel
    @State private var asking = false

    var body: some View {
        Group {
            if uid != model.me, let mark = model.marks[uid] {
                ChoicePill(L(mark == .none ? "pf_follow" : mark == .following ? "pf_unfollow" : "profile_requested"), mark == .none) {
                    if mark == .none { Task { await model.toggle(uid) } } else { asking = true }
                }
                .disabled(model.busy.contains(uid))
                .sheet(isPresented: $asking) { StopFollowingSheet(name: name, pending: mark == .requested) { Task { await model.toggle(uid) } } }
            } else { Color.clear.frame(width: 1, height: 1) }
        }
        .task(id: uid) { await model.check(uid) }
    }
}

struct StopFollowingSheet: View {
    let name: String
    let pending: Bool
    let onConfirm: () -> Void
    var body: some View {
        ConfirmSheet(title: L(pending ? "pf_cancel_request_title" : "public_profile_unfollow_title", name), text: L(pending ? "pf_cancel_request_note" : "pf_unfollow_note"),
                     confirm: L(pending ? "pf_cancel_request" : "pf_unfollow_confirm"), onConfirm: onConfirm)
    }
}

extension PublicProfile {
    /// El nombre que se enseña de alguien: el suyo, su usuario o «Alguien».
    var shownName: String { displayName?.nilIfBlank ?? username?.nilIfBlank ?? L("w_user") }
}

/// Una persona en una lista: foto, nombre, usuario y lo que se pueda hacer con ella.
struct PersonRow<Trailing: View>: View {
    let uid: String
    let name: String
    let username: String?
    let photoUrl: String?
    var detail: String?
    let onTap: () -> Void
    @ViewBuilder let trailing: () -> Trailing

    init(_ p: PublicProfile, detail: String? = nil, onTap: @escaping () -> Void, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.init(uid: p.uid, name: p.shownName, username: p.username, photoUrl: p.photoUrl, detail: detail, onTap: onTap, trailing: trailing)
    }

    init(uid: String, name: String, username: String?, photoUrl: String?, detail: String? = nil, onTap: @escaping () -> Void, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.uid = uid; self.name = name; self.username = username; self.photoUrl = photoUrl; self.detail = detail; self.onTap = onTap; self.trailing = trailing
    }

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onTap) {
                HStack(spacing: 12) {
                    AvatarCircle(url: photoUrl, size: 42)
                    TwoLines(name, [username?.nilIfBlank.map { "@\($0)" }, detail?.nilIfBlank].compactMap { $0 }.joined(separator: " · "))
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            trailing()
        }
        .padding(.vertical, 8).frame(minHeight: 60)
    }
}
