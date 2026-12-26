import Shared
import SwiftUI

/// Lo que se sabe de una persona y lo que se puede hacer con ella.
@MainActor
final class AdminPersonModel: ObservableObject {
    let uid: String
    let moderation: AdminLoader<UserModerationDto>
    @Published private(set) var given: ContributorItem?
    /// nil = no se ha podido leer (el interruptor no sale en vez de mentir).
    @Published private(set) var assistant: Bool?
    private let c = AppDependencies.shared.container

    init(uid: String) {
        self.uid = uid
        moderation = AdminLoader {
            guard let m = try await AppDependencies.shared.container.moderationApi.getUserModeration(uid: uid) else { throw AdminMissing() }
            return m
        }
    }

    /// No hay ficha de esa persona.
    struct AdminMissing: Error {}

    func load() async {
        async let mod: Void = moderation.load()
        async let people: Void = AdminPeople.shared.load()
        async let rest: Void = loadRest()
        _ = await (mod, people, rest)
    }

    private func loadRest() async {
        await Task {
            if let list = try? await self.c.getContributors.invoke(uid: self.uid) {
                self.given = list.first ?? ContributorItem(uid: self.uid, name: nil, approved: 0, rejected: 0, pending: 0, lastAt: nil, trusted: false)
            }
            self.assistant = (try? await self.c.getUserAssistantAccess.invoke(uid: self.uid))?.boolValue
        }.value
    }

    /// Los interruptores cambian al tocarlos; si falla, vuelven a su sitio y se dice.
    func setAssistant(_ on: Bool) async {
        let before = assistant
        assistant = on
        if await !adminDo({ _ = try await self.c.setUserAssistantAccess.invoke(uid: self.uid, enabled: on) }) { assistant = before }
    }

    func setTrust(_ on: Bool) async {
        let before = given
        given = before?.doCopy(uid: uid, name: before?.name, approved: before?.approved ?? 0, rejected: before?.rejected ?? 0, pending: before?.pending ?? 0,
                               lastAt: before?.lastAt, trusted: on)
        if await !adminDo({ _ = try await self.c.setUserTrust.invoke(uid: self.uid, trusted: on) }) { given = before }
    }

    /// Avisar, suspender, banear…: el servidor devuelve la ficha ya cambiada. false = no se ha hecho, y se ha dicho.
    func moderate(_ done: String, _ work: @escaping @MainActor (KtorModerationApi) async throws -> UserModerationDto?) async -> Bool {
        let api = c.moderationApi
        guard let answer = await adminTry({ try await work(api) }) else { return false }
        guard let updated = answer else {
            ErrorPresenter.shared.show(L("error_unknown"))
            return false
        }
        moderation.set(updated)
        ErrorPresenter.shared.show(done, error: false)
        return true
    }
}

/// La ficha de una persona, para los admins.
struct AdminPersonView: View {
    @StateObject private var model: AdminPersonModel
    @ObservedObject private var people = AdminPeople.shared
    private let uid: String

    init(uid: String) {
        self.uid = uid
        _model = StateObject(wrappedValue: AdminPersonModel(uid: uid))
    }

    var body: some View {
        AdminScreen(title: "Persona", refresh: { await model.load() }) {
            AdminLoaded(model.moderation, rows: 5) { m in
                header(m)
                switches
                if let g = model.given {
                    HStack(spacing: 8) {
                        AdminNumber(value: "\(g.approved)", label: "aprobadas")
                        AdminNumber(value: "\(g.rejected)", label: "rechazadas")
                        AdminNumber(value: "\(g.pending)", label: "pendientes")
                    }
                    .padding(14).floatingCard()
                }
                AdminHeading("Moderar")
                AdminModerateRows(model: model, person: m)
                AdminHeading("Más")
                AdminRows {
                    NavigationLink { AdminTitleView(uid: uid) } label: { AdminMenuLabel(icon: "sparkles", label: "Título especial") }.buttonStyle(.plain)
                    RowRule()
                    NavigationLink { AdminHistoryView(actorUid: uid, name: name(m)) } label: { AdminMenuLabel(icon: "clock.arrow.circlepath", label: "Lo que ha cambiado") }
                        .buttonStyle(.plain)
                }
                AdminHeading("Historial")
                AdminPersonHistory(person: m)
            }
        }
        .task { await model.load() }
    }

    private func name(_ m: UserModerationDto) -> String { m.displayName?.nilIfBlank ?? adminName(username: m.username, displayName: nil) }

    private func header(_ m: UserModerationDto) -> some View {
        NavigationLink { PublicProfileView(uid: uid) } label: {
            HStack(spacing: 14) {
                AvatarCircle(url: people.photo(uid), size: 58, uid: uid)
                VStack(alignment: .leading, spacing: 4) {
                    Text(name(m)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                    if let u = m.username { Text("@" + u).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2) }
                    status(m)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                AdminChevron()
            }
            .padding(14).floatingCard().contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityHint("Abre su perfil")
    }

    private func status(_ m: UserModerationDto) -> some View {
        if m.banned { return AdminTag("Baneada", .bad) }
        if let until = adminDate(m.suspendedUntil), until > Date() { return AdminTag("Suspendida hasta el \(adminDay(until))", .warn) }
        if m.reportCount > 0 || m.warnings > 0 {
            return AdminTag(adminJoin(adminCount(Int(m.reportCount), "denuncia", "denuncias"), adminCount(Int(m.warnings), "aviso", "avisos")), .warn)
        }
        return AdminTag("Sin problemas", .ok)
    }

    @ViewBuilder private var switches: some View {
        if model.assistant != nil || model.given != nil {
            AdminRows {
                if let on = model.assistant {
                    SwitchRow("Asistente de IA", on ? "Puede usarlo" : "No lo tiene", on) { v in Task { await model.setAssistant(v) } }
                }
                if model.assistant != nil && model.given != nil { RowRule() }
                if let g = model.given {
                    SwitchRow("De confianza", "Lo que propone se publica sin revisión", g.trusted) { v in Task { await model.setTrust(v) } }
                }
            }
        }
    }
}

/// Lo que se puede hacer: cada cosa abre su hoja y pide confirmación.
private struct AdminModerateRows: View {
    @ObservedObject var model: AdminPersonModel
    let person: UserModerationDto
    @State private var sheet: Sheet?

    enum Sheet: Int, Identifiable {
        case message, names, warn, suspend, ban, unban
        var id: Int { rawValue }
    }

    var body: some View {
        AdminRows {
            row("exclamationmark.bubble", "Enviar un aviso", .warn)
            RowRule()
            row("envelope", "Mensaje del Equipo Cumbre", .message)
            RowRule()
            row("pencil", "Cambiar nombre o usuario", .names)
            RowRule()
            row("clock", "Suspender unos días", .suspend, tint: Cumbre.bad)
            RowRule()
            if person.banned { row("lock.open", "Quitar el baneo", .unban) } else { row("nosign", "Banear", .ban, tint: Cumbre.bad) }
        }
        .sheet(item: $sheet) { s in
            switch s {
            case .message: AdminMessageSheet(model: model)
            case .names: AdminNamesSheet(model: model, person: person)
            case .warn:
                AdminSanctionSheet(title: "Enviar un aviso", text: "Le llega un aviso formal y suma en su ficha.", confirm: "Enviar aviso") { why, _ in
                    await model.moderate("Aviso enviado") { try await $0.warnUser(uid: model.uid, reason: why) }
                }
            case .suspend:
                AdminSanctionSheet(title: "Suspender unos días", text: "Podrá entrar y mirar, pero no publicar ni comentar hasta que acabe.", confirm: "Suspender", grave: true, days: [7, 30]) { why, days in
                    await model.moderate("Suspendida \(days) días") { try await $0.suspendUser(uid: model.uid, days: Int32(days), reason: why) }
                }
            case .ban:
                AdminSanctionSheet(title: "Banear", text: "No podrá entrar en la app hasta que le quites el baneo.", confirm: "Banear", grave: true) { why, _ in
                    await model.moderate("Baneada") { try await $0.banUser2(uid: model.uid, reason: why) }
                }
            case .unban:
                AdminSanctionSheet(title: "Quitar el baneo", text: "Podrá volver a entrar en la app.", confirm: "Quitar el baneo") { why, _ in
                    await model.moderate("Baneo quitado") { try await $0.unbanUser2(uid: model.uid, reason: why) }
                }
            }
        }
    }

    private func row(_ icon: String, _ label: String, _ target: Sheet, tint: Color = Cumbre.terra) -> some View {
        Button { sheet = target } label: { AdminMenuLabel(icon: icon, label: label, tint: tint) }.buttonStyle(.plain)
    }
}

/// Confirmar una sanción, con su motivo (queda guardado) y, si toca, cuántos días.
struct AdminSanctionSheet: View {
    let title: String
    let text: String
    let confirm: String
    var grave = false
    var days: [Int] = []
    let action: (String?, Int) async -> Bool
    @Environment(\.dismiss) private var dismiss
    @State private var reason = ""
    @State private var chosen: Int?
    @State private var busy = false

    var body: some View {
        FloatingSheet(title: title, subtitle: text) {
            VStack(alignment: .leading, spacing: 12) {
                if !days.isEmpty {
                    FlowLayoutView(spacing: 6) {
                        ForEach(days, id: \.self) { d in ChoicePill("\(d) días", d == (chosen ?? days[0])) { chosen = d } }
                    }
                }
                SheetField("Motivo (se guarda en su ficha)", text: $reason, maxLines: 5)
            }
            .padding(.top, 6)
        } footer: {
            WideButton(confirm, look: grave ? .danger : .primary, enabled: !busy) {
                busy = true
                Task {
                    let done = await action(reason.nilIfBlank, chosen ?? days.first ?? 0)
                    busy = false
                    if done { dismiss() }
                }
            }
        }
    }
}

/// Escribirle como «Equipo Cumbre», no con la cuenta de quien lo manda.
private struct AdminMessageSheet: View {
    let model: AdminPersonModel
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var busy = false

    /// Se cargan en el cuadro y se pueden retocar antes de enviar.
    private static let templates: [(title: String, text: String)] = [
        ("Cambiar nombre", "Hola. Tu nombre de usuario no cumple las normas de la comunidad. Por favor, cámbialo desde tu perfil (Editar perfil). Si no, lo cambiaremos nosotros. Gracias."),
        ("Recordar normas", "Hola. Te escribimos para recordarte que en Cumbre hay que tratar a todo el mundo con respeto. Gracias por ayudar a cuidar la comunidad."),
        ("Foto inapropiada", "Hola. Una de tus fotos no cumple las normas de la comunidad y la hemos retirado. Si tienes dudas, contesta a este mensaje desde la ayuda de la app.")
    ]

    var body: some View {
        FloatingSheet(title: "Mensaje del Equipo Cumbre", subtitle: "Llega firmado por el equipo, no por ti: por notificación y en su campana.") {
            VStack(alignment: .leading, spacing: 12) {
                FlowLayoutView(spacing: 6) { ForEach(Self.templates, id: \.title) { t in ChoicePill(t.title, text == t.text) { text = t.text } } }
                SheetField("Escribe el mensaje…", text: $text, maxLines: 8)
                    .onChange(of: text) { _, v in if v.count > 500 { text = String(v.prefix(500)) } }
            }
            .padding(.top, 6)
        } footer: {
            WideButton("Enviar", enabled: !busy && text.nilIfBlank != nil) {
                let body = text.trimmingCharacters(in: .whitespacesAndNewlines)
                busy = true
                Task {
                    let done = await model.moderate("Mensaje enviado") { try await $0.sendTeamMessage(uid: model.uid, body: body) }
                    busy = false
                    if done { dismiss() }
                }
            }
        }
    }
}

/// Ponerle el nombre y el usuario que elijas, o uno neutro.
private struct AdminNamesSheet: View {
    let model: AdminPersonModel
    let person: UserModerationDto
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var username = ""
    @State private var busy = false
    @State private var error: String?
    @State private var reset: Reset?

    enum Reset: Int, Identifiable {
        case username, name
        var id: Int { rawValue }
    }

    var body: some View {
        FloatingSheet(title: "Cambiar nombre o usuario", subtitle: adminJoin(person.displayName, person.username.map { "@" + $0 })) {
            VStack(alignment: .leading, spacing: 12) {
                AdminLabeledField(label: "Nombre nuevo", hint: person.displayName ?? "", text: $name)
                    .onChange(of: name) { _, v in if v.count > 120 { name = String(v.prefix(120)) } }
                AdminLabeledField(label: "Usuario nuevo", hint: person.username.map { "@" + $0 } ?? "", text: $username)
                    .textInputAutocapitalization(.never).autocorrectionDisabled()
                    .onChange(of: username) { _, v in
                        let clean = v.lowercased().replacingOccurrences(of: "@", with: "")
                        if clean != v { username = clean }
                    }
                if let error { Text(error).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true) }
                RowRule()
                SheetAction(icon: "arrow.counterclockwise", label: "Ponerle un usuario neutro", detail: nil) { reset = .username }
                SheetAction(icon: "arrow.counterclockwise", label: "Llamarle «Escalador»", detail: nil) { reset = .name }
            }
            .padding(.top, 6)
        } footer: {
            WideButton(busy ? "Guardando…" : "Guardar", enabled: !busy && (name.nilIfBlank != nil || username.nilIfBlank != nil)) { Task { await save() } }
        }
        .sheet(item: $reset) { r in
            ConfirmSheet(title: r == .username ? "Usuario neutro" : "Nombre neutro",
                         text: r == .username ? "Se cambia @\(person.username ?? "") por uno como escalador_1234 y le llega un mensaje explicándolo."
                            : "Se cambia «\(person.displayName ?? "")» por «Escalador» y le llega un mensaje explicándolo.",
                         confirm: "Cambiarlo") { Task { await neutral(r) } }
        }
    }

    private func neutral(_ r: Reset) async {
        let done = await model.moderate("Cambiado") { api in
            if r == .username { return try await api.resetUsername(uid: model.uid) }
            return try await api.resetDisplayName(uid: model.uid)
        }
        if done { dismiss() }
    }

    private func save() async {
        busy = true
        defer { busy = false }
        error = nil
        let newName = name.trimmingCharacters(in: .whitespacesAndNewlines).nilIfBlank, newUser = username.trimmingCharacters(in: .whitespacesAndNewlines).nilIfBlank
        guard let r = await adminTry({ try await AppDependencies.shared.container.moderationApi.renameUser(uid: model.uid, username: newUser, displayName: newName) }) else { return }
        if let m = r.moderation {
            model.moderation.set(m)
            ErrorPresenter.shared.show("Guardado", error: false)
            dismiss()
            return
        }
        switch r.error ?? "" {
        case "taken": error = "Ese usuario ya lo tiene otra persona."
        case "invalid": error = "El usuario tiene que tener de 3 a 20 caracteres: minúsculas, números o _."
        default: error = "No se ha podido guardar. Prueba otra vez."
        }
    }
}

/// Lo que ha pasado con esa persona: lo que le ha hecho el equipo y las denuncias que ha recibido.
private struct AdminPersonHistory: View {
    let person: UserModerationDto
    private struct Entry { let title: String; let text: String; let at: String?; let report: Bool }

    private var entries: [Entry] {
        let actions = person.actions.map { a in
            Entry(title: adminActionLabel(a.action), text: adminJoin(a.reason, a.snapshot.map { "«\($0)»" }), at: a.createdAt, report: false)
        }
        let reports = person.reports.map { r in
            Entry(title: "Denuncia: \(adminReasonLabel(r.reason).lowercased())", text: r.snapshot.map { "«\($0)»" } ?? "", at: r.createdAt, report: true)
        }
        return (actions + reports).sorted { ($0.at ?? "") > ($1.at ?? "") }
    }

    var body: some View {
        let all = entries
        if all.isEmpty { AdminLead("Sin denuncias ni avisos.") } else {
            VStack(spacing: 0) {
                ForEach(all.indices, id: \.self) { i in
                    if i > 0 { RowRule() }
                    AdminLine(title: all[i].title, detail: adminJoin(all[i].text, adminAgo(all[i].at))) {
                        Image(systemName: all[i].report ? "flag" : "person.badge.shield.checkmark").font(.system(size: 16))
                            .foregroundStyle(all[i].report ? Cumbre.bad : Cumbre.terra).frame(width: 24)
                    } trail: { EmptyView() }
                }
            }
            .padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
        }
    }
}

func adminActionLabel(_ code: String) -> String {
    let labels = [
        "WARN": "Aviso", "SUSPEND": "Suspensión", "BAN": "Baneo", "UNBAN": "Baneo quitado", "DELETE_NOTE": "Nota borrada",
        "DELETE_COMMENT": "Comentario borrado", "DELETE_MEETUP": "Quedada borrada", "MESSAGE": "Mensaje del Equipo Cumbre",
        "RESET_USERNAME": "Usuario neutro", "RESET_NAME": "Nombre neutro", "RENAME_USER": "Nombre cambiado por el equipo",
        "DELETE_FEED_POST": "Publicación borrada", "DELETE_FEED_COMMENT": "Comentario del feed borrado", "DELETE_BETA_LINK": "Enlace de beta borrado"
    ]
    return labels[code] ?? code.replacingOccurrences(of: "_", with: " ").capitalized
}

/// La ficha como hoja, para abrirla desde el perfil de la persona.
struct UserModerationSheet: View {
    let uid: String
    var body: some View { NavigationStack { AdminPersonView(uid: uid) } }
}
