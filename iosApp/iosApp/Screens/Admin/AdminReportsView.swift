import Shared
import SwiftUI

/// Una denuncia: de algo escrito o publicado, de una persona o de una quedada. El servidor las lleva en dos sitios.
struct AdminReport: Identifiable {
    enum Source { case content(ContentReportDto), meetup(MeetupReport) }
    enum Action { case remove, reviewed, ignore }
    let source: Source

    var id: String {
        switch source {
        case .content(let r): return "content-\(r.id)"
        case .meetup(let r): return "meetup-\(r.id)"
        }
    }
    var reason: String {
        switch source {
        case .content(let r): return adminReasonLabel(r.reason)
        case .meetup(let r): return adminReasonLabel(r.reason)
        }
    }
    var kind: String {
        guard case .content(let r) = source else { return "Quedada" }
        switch r.targetType {
        case "COMMENT": return "Comentario"
        case "NOTE": return "Nota"
        case "FEED_POST": return "Publicación"
        case "FEED_COMMENT": return "Comentario del feed"
        case "BETA_LINK": return "Enlace de beta"
        case "USER": return "Persona"
        default: return "Contenido"
        }
    }
    var text: String {
        switch source {
        case .content(let r): return r.snapshot?.nilIfBlank ?? "Ya no se puede leer"
        case .meetup(let r): return r.context?.nilIfBlank ?? "Una quedada"
        }
    }
    var details: String? { if case .content(let r) = source { return r.details?.nilIfBlank } else { return nil } }
    var author: String? {
        switch source {
        case .content(let r): return r.authorUid?.nilIfBlank ?? (r.targetType == "USER" ? r.targetId : nil)
        case .meetup(let r): return r.reportedUid?.nilIfBlank
        }
    }
    var reporter: String {
        switch source {
        case .content(let r): return r.reporterUid
        case .meetup(let r): return r.reporterUid
        }
    }
    var createdAt: String? {
        switch source {
        case .content(let r): return r.createdAt
        case .meetup(let r): return r.createdAt
        }
    }
    /// A una persona no se la retira: se la avisa o se la sanciona. Un enlace de beta tampoco se puede retirar desde aquí: el
    /// servidor daría la denuncia por resuelta sin borrarlo.
    var removeLabel: String? {
        guard case .content(let r) = source else { return "Eliminar la quedada" }
        return r.targetType == "USER" || isBetaLink ? nil : "Retirar el contenido"
    }

    var isBetaLink: Bool { if case .content(let r) = source { return r.targetType == "BETA_LINK" } else { return false } }

    static func pending() async throws -> [AdminReport] {
        let c = AppDependencies.shared.container
        let content = try await c.moderationApi.getContentReports().map { AdminReport(source: .content($0)) }
        let meetups = try await c.getPendingReports.invoke().map { AdminReport(source: .meetup($0)) }
        return (content + meetups).sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
    }

    @MainActor
    func resolve(_ action: Action) async -> Bool {
        let c = AppDependencies.shared.container
        return await adminDo {
            switch source {
            case .content(let r):
                // El servidor solo sabe retirar o ignorar. En una persona, retirar no borra nada: la deja como revisada.
                let keep = action == .ignore || (action == .reviewed && r.targetType != "USER")
                _ = try await c.moderationApi.resolveContentReport(id: r.id, action: keep ? "IGNORE" : "REMOVE")
            case .meetup(let r):
                _ = try await c.resolveReport.invoke(id: r.id, action: action == .remove ? "delete" : (action == .reviewed ? "resolve" : "dismiss"))
            }
        }
    }
}

func adminReasonLabel(_ code: String) -> String {
    switch code.uppercased() {
    case "SPAM": return "Spam"
    case "OFFENSIVE": return "Ofensivo"
    case "FALSE_INFO": return "Información falsa"
    case "HARASSMENT": return "Acoso"
    case "INAPPROPRIATE", "INAPPROPRIATE_PHOTO": return "Foto inapropiada"
    case "OFFENSIVE_NAME": return "Nombre ofensivo"
    default: return "Otro motivo"
    }
}

struct AdminReportsView: View {
    let loader: AdminLoader<[AdminReport]>
    @ObservedObject private var people = AdminPeople.shared

    var body: some View {
        AdminScreen(title: "Denuncias", refresh: { await loader.load() }) {
            AdminLoaded(loader, rows: 4) { reports in
                if reports.isEmpty { AdminEmpty("Sin denuncias pendientes") }
                ForEach(reports) { r in
                    NavigationLink { AdminReportPage(report: r, loader: loader) } label: { card(r) }.buttonStyle(.plain)
                }
            }
        }
        .task { await loader.load() }
        .task { await people.load() }
    }

    private func card(_ r: AdminReport) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                AdminTag(r.reason, .bad)
                Spacer(minLength: 0)
                Text(adminJoin(r.kind, adminAgo(r.createdAt))).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.trailing)
            }
            Text(r.text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).lineLimit(4).multilineTextAlignment(.leading)
            Text(people.name(r.author)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard().contentShape(Rectangle())
    }
}

/// Una denuncia entera: qué es, de quién y qué se hace.
private struct AdminReportPage: View {
    let report: AdminReport
    let loader: AdminLoader<[AdminReport]>
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var people = AdminPeople.shared
    @StateObject private var person: AdminPersonModel
    @State private var confirm = false
    @State private var warn = false
    @State private var busy = false

    init(report: AdminReport, loader: AdminLoader<[AdminReport]>) {
        self.report = report; self.loader = loader
        _person = StateObject(wrappedValue: AdminPersonModel(uid: report.author ?? ""))
    }

    var body: some View {
        AdminScreen(title: "Denuncia") {
            HStack(spacing: 8) {
                AdminTag(report.reason, .bad)
                Text(adminJoin(report.kind, adminAgo(report.createdAt))).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .padding(.leading, 4)
            AdminQuote(text: report.text)
            if let d = report.details { AdminQuote(label: "Lo que cuenta \(people.name(report.reporter))", text: d) } else { AdminLead("La manda \(people.name(report.reporter)).") }
            see
            if let uid = report.author {
                AdminHeading("De quién es")
                AdminReportedRow(uid: uid, name: people.name(uid), photo: people.photo(uid), loader: person.moderation)
            }
            AdminHeading("Qué hacemos")
            if report.isBetaLink { AdminLead("El enlace se borra en la ficha de su línea; aquí solo se cierra la denuncia.") }
            actions.disabled(busy).opacity(busy ? 0.5 : 1)
        }
        .task { await people.load() }
        .task { if report.author != nil { await person.moderation.loadIfNeeded() } }
        .sheet(isPresented: $confirm) {
            ConfirmSheet(title: report.removeLabel ?? "", text: "Deja de verse para todo el mundo.", confirm: "Retirar") { resolve(.remove, "Retirado") }
        }
        .sheet(isPresented: $warn) {
            AdminSanctionSheet(title: "Avisar a esta persona", text: "Le llega un aviso formal y suma en su ficha.", confirm: "Enviar aviso") { why, _ in
                await person.moderate("Aviso enviado") { try await $0.warnUser(uid: person.uid, reason: why) }
            }
        }
    }

    /// Ir a verlo donde está publicado.
    @ViewBuilder private var see: some View {
        switch report.source {
        case .meetup(let r):
            AdminRows { NavigationLink { MeetupDetailView(meetupId: r.meetupId) } label: { AdminMenuLabel(icon: "arrow.up.right.square", label: "Ver la quedada") }.buttonStyle(.plain) }
        case .content(let r):
            // De un comentario solo llega su identificador, no el de la publicación: no se puede abrir.
            if r.targetType == "FEED_POST" {
                AdminRows { NavigationLink { FeedPostDetailView(postIdString: r.targetId) } label: { AdminMenuLabel(icon: "arrow.up.right.square", label: "Ver la publicación") }.buttonStyle(.plain) }
            }
        }
    }

    private var actions: some View {
        AdminRows {
            if let label = report.removeLabel {
                row("trash", label, tint: Cumbre.bad) { confirm = true }
                RowRule()
            }
            if let uid = report.author {
                row("exclamationmark.bubble", "Avisar a esta persona") { warn = true }
                RowRule()
                NavigationLink { AdminPersonView(uid: uid) } label: { AdminMenuLabel(icon: "person.badge.shield.checkmark", label: "Sancionar") }.buttonStyle(.plain)
                RowRule()
            }
            row("checkmark", "Revisada, sin hacer nada") { resolve(.reviewed, "Revisada") }
            RowRule()
            row("xmark", "Ignorar") { resolve(.ignore, "Ignorada") }
        }
    }

    private func row(_ icon: String, _ label: String, tint: Color = Cumbre.terra, action: @escaping () -> Void) -> some View {
        Button(action: action) { AdminMenuLabel(icon: icon, label: label, tint: tint, chevron: false) }.buttonStyle(.plain)
    }

    private func resolve(_ action: AdminReport.Action, _ done: String) {
        guard !busy else { return }
        busy = true
        Task {
            let ok = await report.resolve(action)
            busy = false
            guard ok else { return }
            loader.set((loader.value ?? []).filter { $0.id != report.id })
            ErrorPresenter.shared.show(done, error: false)
            dismiss()
        }
    }
}

private struct AdminReportedRow: View {
    let uid: String
    let name: String
    let photo: String?
    @ObservedObject var loader: AdminLoader<UserModerationDto>
    var body: some View {
        AdminRows { AdminPersonRow(uid: uid, name: name, photo: photo, detail: detail) }
    }
    private var detail: String {
        guard let m = loader.value else { return "" }
        return adminJoin(adminCount(Int(m.reportCount), "denuncia", "denuncias"), adminCount(Int(m.warnings), "aviso", "avisos"), m.banned ? "baneada" : nil)
    }
}
