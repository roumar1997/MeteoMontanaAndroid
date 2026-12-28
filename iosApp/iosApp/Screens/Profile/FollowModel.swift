import SwiftUI
import Shared

enum FollowListMode { case followers, following }

/// A quién sigo, para el botón de cada fila. Las marcas son las de toda la app (`FollowStore`): lo que se cambia en un perfil se nota
/// en las listas. Mientras no se sabe, no hay botón: «Seguir» a quien ya sigues engaña.
@MainActor
final class FollowModel: ObservableObject {
    @Published private(set) var now: FollowMarks
    @Published var failure: String?
    let store = AppDependencies.shared.container.follows
    let me: String?
    private var listening: Task<Void, Never>?

    init() {
        now = store.current
        me = store.me
        listening = Task { [weak self, store] in
            for await marks in store.observe() { self?.now = marks }
        }
    }

    deinit { listening?.cancel() }

    /// A quién sigo, de una vez; nil si no se ha podido saber.
    @discardableResult func load() async -> Set<String>? { (try? await store.load()) ?? nil }

    /// La lista no dice si hay una solicitud pendiente: se pregunta por cada persona que se ve.
    func check(_ uid: String) async { try? await store.check(uid: uid) }

    /// Seguir, dejar de seguir o retirar la solicitud. El botón cambia cuando el servidor lo ha hecho.
    func toggle(_ uid: String) async {
        failure = nil
        do { try await store.toggle(uid: uid) } catch { failure = ErrorPresenter.friendly(error) }
    }
}

/// Seguir a alguien desde la lista. Dejar de seguir y retirar la solicitud se preguntan antes.
struct FollowPill: View {
    let uid: String
    let name: String
    @ObservedObject var model: FollowModel
    @State private var asking = false

    var body: some View {
        Group {
            if uid != model.me, let mark = model.now.markOf(uid: uid) {
                ChoicePill(L(mark == .notFollowing ? "pf_follow" : mark == .following ? "pf_unfollow" : "profile_requested"), mark == .notFollowing) {
                    if mark == .notFollowing { Task { await model.toggle(uid) } } else { asking = true }
                }
                .disabled(model.now.isBusy(uid: uid))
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
                    AvatarCircle(url: photoUrl, size: 42, uid: uid, name: name)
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
