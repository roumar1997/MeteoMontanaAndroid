import Shared
import SwiftUI

/// Mandar una notificación a todos o a unas personas, viendo antes cómo queda.
struct AdminPushView: View {
    @State private var recipients: [PublicProfile] = []
    @State private var toAll = true
    @State private var query = ""
    @State private var found: [PublicProfile] = []
    @State private var title = ""
    @State private var message = ""
    @State private var busy = false
    @State private var confirm = false

    private var ready: Bool { title.nilIfBlank != nil && message.nilIfBlank != nil && (toAll || !recipients.isEmpty) }
    private var audience: String { toAll ? "todos" : adminCount(recipients.count, "persona", "personas") }

    var body: some View {
        AdminScreen(title: "Enviar una notificación") {
            preview
            AdminLead("Así la verán en el móvil.")
            AdminHeading("Para quién")
            FlowLayoutView(spacing: 6) {
                ChoicePill("Todos", toAll) { toAll = true }
                ChoicePill("Elegir personas", !toAll) { toAll = false }
            }
            if !toAll { people }
            PageCard {
                AdminLabeledField(label: "Título", hint: "Novedades en Cumbre", text: $title)
                AdminLabeledField(label: "Mensaje", hint: "Lo que quieres contar", text: $message, maxLines: 8)
            }
            WideButton(busy ? "Enviando…" : "Enviar a \(audience)", enabled: ready && !busy, icon: "paperplane") { confirm = true }
        }
        .task(id: query) { await search() }
        .sheet(isPresented: $confirm) {
            ConfirmSheet(title: "Enviar a \(audience)", text: toAll ? "Le llega a toda la gente que usa Cumbre. No se puede deshacer." : "Les llega a \(names). No se puede deshacer.",
                         confirm: "Enviar") { Task { await send() } }
        }
    }

    private var names: String { recipients.map(name).joined(separator: ", ") }
    private func name(_ u: PublicProfile) -> String { adminName(username: u.username, displayName: u.displayName) }

    private var preview: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: "mountain.2.fill").font(.system(size: 17)).foregroundStyle(.white).frame(width: 38, height: 38)
                .background(Cumbre.terraFill, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                HStack { Text("Cumbre").font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2); Spacer(minLength: 0); Text("ahora").font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
                Text(title.nilIfBlank ?? "Título").font(.system(size: 14.5, weight: .bold)).foregroundStyle(title.nilIfBlank == nil ? Cumbre.ink3 : Cumbre.ink)
                Text(message.nilIfBlank ?? "Mensaje").font(.system(size: 14)).foregroundStyle(message.nilIfBlank == nil ? Cumbre.ink3 : Cumbre.ink)
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .padding(14).floatingCard()
    }

    @ViewBuilder private var people: some View {
        if !recipients.isEmpty {
            FlowLayoutView(spacing: 6) {
                ForEach(recipients, id: \.uid) { u in
                    FloatingPill(name(u), active: true, trailing: "xmark") { recipients.removeAll { $0.uid == u.uid } }.accessibilityHint("Quitar")
                }
            }
        }
        AdminSearch(hint: "Nombre o usuario", text: $query)
        let shown = found.filter { f in !recipients.contains { $0.uid == f.uid } }
        if !shown.isEmpty {
            AdminList(shown, id: \.uid) { u in
                Button { recipients.append(u); query = "" } label: {
                    AdminLine(title: u.displayName?.nilIfBlank ?? name(u), detail: u.username.map { "@" + $0 } ?? "") { AvatarCircle(url: u.photoUrl, size: 38, uid: u.uid) } trail: {
                        Image(systemName: "plus.circle.fill").font(.system(size: 20)).foregroundStyle(Cumbre.terra)
                    }
                }
                .buttonStyle(.plain)
            }
        }
    }

    /// Un momento después de dejar de escribir. Sin la @: no está en ningún nombre.
    private func search() async {
        let q = query.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "@", with: "")
        guard q.count >= 2 else { found = []; return }
        try? await Task.sleep(nanoseconds: 250_000_000)
        guard !Task.isCancelled else { return }
        let list = await reporting(L("error_unknown")) { try await AppDependencies.shared.container.searchUsers.invoke(query: q, limit: 10) }
        if !Task.isCancelled, let list { found = list }
    }

    /// A varias personas son varios envíos: solo se quedan elegidas aquellas a las que no ha llegado.
    private func send() async {
        busy = true
        defer { busy = false }
        let head = title, body = message
        let c = AppDependencies.shared.container
        if toAll {
            guard let r = await adminTry({ try await c.sendPush.invoke(targetUid: nil, title: head, body: body) }) else { return }
            finish("Enviada a \(r.sent) de \(adminCount(Int(r.recipients), "persona", "personas"))")
            return
        }
        var failed: [PublicProfile] = []
        for u in recipients {
            let done = await adminDo { _ = try await c.sendPush.invoke(targetUid: u.uid, title: head, body: body) }
            if !done { failed.append(u) }
        }
        let sent = recipients.count - failed.count
        recipients = failed
        if failed.isEmpty { finish("Enviada a \(adminCount(sent, "persona", "personas"))") } else {
            ErrorPresenter.shared.show("No ha llegado a \(failed.map(name).joined(separator: ", "))")
        }
    }

    private func finish(_ text: String) {
        ErrorPresenter.shared.show(text, error: false)
        title = ""; message = ""
    }
}
