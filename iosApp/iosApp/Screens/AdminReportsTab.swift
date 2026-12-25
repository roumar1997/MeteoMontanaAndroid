import SwiftUI
import Shared
import CoreLocation

// Pestana DENUNCIAS + ficha de moderacion de usuario. Reparto de AdminView.swift.

struct ModTarget: Identifiable { let id = UUID(); let uid: String }
struct MeetupTarget: Identifiable { let id = UUID(); let meetupId: String }
struct FeedPostTarget: Identifiable { let id = UUID(); let postId: String }

struct AdminReportsTab: View {
    @State private var contentReports: [ContentReportDto] = []
    @State private var meetupReports: [MeetupReport] = []
    @State private var modTarget: ModTarget? = nil
    @State private var meetupTarget: MeetupTarget? = nil
    @State private var feedPostTarget: FeedPostTarget? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                if contentReports.isEmpty && meetupReports.isEmpty {
                    AdminEmptyState(symbol: "checkmark.shield", text: "Sin denuncias pendientes")
                }
                if !contentReports.isEmpty {
                    AdminSectionLabel(text: "Contenido · \(contentReports.count)")
                    ForEach(contentReports, id: \.id) { r in
                        contentCard(r)
                    }
                }
                if !meetupReports.isEmpty {
                    AdminSectionLabel(text: "Quedadas · \(meetupReports.count)").padding(.top, 6)
                    ForEach(meetupReports, id: \.id) { r in
                        meetupCard(r)
                    }
                }
            }
            .padding(16)
        }
        .background(Cumbre.bg)
        .refreshable { await load() }   // tirar para refrescar la cola
        .task { await load() }
        .sheet(item: $modTarget) { t in
            UserModerationSheet(uid: t.uid)
        }
        .fullScreenCover(item: $meetupTarget) { t in
            NavigationStack {
                MeetupDetailView(meetupId: t.meetupId)
                    .toolbar {
                        ToolbarItem(placement: .topBarLeading) {
                            Button("Cerrar") { meetupTarget = nil }
                                .font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.terra)
                        }
                    }
            }
        }
        // Denuncias del feed: VER POST abre el detalle del post (para
        // FEED_COMMENT también; el snapshot ya enseña el texto del comentario).
        .fullScreenCover(item: $feedPostTarget) { t in
            NavigationStack {
                FeedPostDetailView(postIdString: t.postId)
                    .toolbar {
                        ToolbarItem(placement: .topBarLeading) {
                            Button("Cerrar") { feedPostTarget = nil }
                                .font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.terra)
                        }
                    }
            }
        }
    }

    private func load() async {
        let c = AppDependencies.shared.container
        contentReports = (await reporting(L("error_unknown")) { try await c.moderationApi.getContentReports() }) ?? []
        meetupReports = (await reporting(L("error_unknown")) { try await c.getPendingReports.invoke() }) ?? []
    }

    private func resolveContent(_ id: String, _ action: String) {
        Task {
            await reporting(L("error_unknown")) { _ = try await AppDependencies.shared.container.moderationApi
                .resolveContentReport(id: id, action: action) }
            await load()
        }
    }

    private func resolveMeetup(_ id: String, _ action: String) {
        Task {
            await reporting(L("error_unknown")) { _ = try await AppDependencies.shared.container.resolveReport.invoke(id: id, action: action) }
            await load()
        }
    }

    @ViewBuilder private func contentCard(_ r: ContentReportDto) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                AdminChip(text: kindLabel(r.targetType), color: Cumbre.bad, filled: true)
                AdminChip(text: reasonLabel(r.reason).uppercased(), color: Cumbre.bad)
                Spacer()
                Text(String((r.createdAt ?? "").prefix(10))).font(Cumbre.mono(10)).foregroundStyle(Cumbre.ink3)
            }
            Text(r.snapshot ?? "(contenido no disponible)")
                .font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                .padding(10).frame(maxWidth: .infinity, alignment: .leading)
                .background(Cumbre.bg, in: RoundedRectangle(cornerRadius: 14))
            // Lo que contó quien denuncia (desde 2026-11-06; opcional).
            if let d = r.details, !d.isEmpty {
                Text("«\(d)»").font(.system(size: 13).italic()).foregroundStyle(Cumbre.ink2)
            }
            if r.targetType == "FEED_POST" || r.targetType == "FEED_COMMENT" {
                AdminButton(title: "Ver post", symbol: "arrow.up.right.square") { feedPostTarget = FeedPostTarget(postId: r.targetId) }
            }
            HStack(spacing: 8) {
                AdminButton(title: r.targetType == "USER" ? "MARCAR REVISADO" : "RETIRAR CONTENIDO", symbol: "trash", kind: .danger) {
                    resolveContent(r.id, "REMOVE")
                }
                AdminButton(title: "Ignorar", kind: .outline) { resolveContent(r.id, "IGNORE") }
            }
            if let author = r.authorUid {
                AdminButton(title: "Ver autor", symbol: "person.crop.circle", kind: .quiet) { modTarget = ModTarget(uid: author) }
            }
        }
        .adminCard()
    }

    @ViewBuilder private func meetupCard(_ r: MeetupReport) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                AdminChip(text: "Quedada", color: Cumbre.bad, filled: true)
                AdminChip(text: reasonLabel(String(describing: r.reason)).uppercased(), color: Cumbre.bad)
                Spacer()
                Text(String(r.meetupId.prefix(8))).font(Cumbre.mono(10)).foregroundStyle(Cumbre.ink3)
            }
            if let ctx = r.context, !ctx.isEmpty {
                Text(ctx).font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                    .padding(10).frame(maxWidth: .infinity, alignment: .leading)
                    .background(Cumbre.bg, in: RoundedRectangle(cornerRadius: 14))
            }
            AdminButton(title: "Ver quedada", symbol: "arrow.up.right.square") { meetupTarget = MeetupTarget(meetupId: r.meetupId) }
            AdminButton(title: "Eliminar quedada", symbol: "trash", kind: .danger) { resolveMeetup(r.id, "delete") }
            HStack(spacing: 8) {
                AdminButton(title: "OK, revisada", kind: .outline) { resolveMeetup(r.id, "resolve") }
                AdminButton(title: "Desestimar", kind: .outline) { resolveMeetup(r.id, "dismiss") }
            }
            if let author = r.reportedUid {
                AdminButton(title: "Ver autor", symbol: "person.crop.circle", kind: .quiet) { modTarget = ModTarget(uid: author) }
            }
        }
        .adminCard()
    }

    private func kindLabel(_ t: String) -> String {
        switch t {
        case "COMMENT": return "COMENTARIO"
        case "NOTE": return "NOTA"
        case "FEED_POST": return "POST DEL FEED"
        case "FEED_COMMENT": return "COMENTARIO DEL FEED"
        default: return "USUARIO"
        }
    }
    private func reasonLabel(_ r: String) -> String {
        switch r.uppercased() {
        case "SPAM": return "Spam"
        case "OFFENSIVE": return "Ofensivo"
        case "FALSE_INFO": return "Info falsa"
        case "HARASSMENT": return "Acoso"
        case "INAPPROPRIATE", "INAPPROPRIATE_PHOTO": return "Foto inapropiada"
        case "OFFENSIVE_NAME": return "Nombre ofensivo"
        default: return "Otro"
        }
    }
}

/// Ficha de moderación de un usuario (VER AUTOR): historial de denuncias +
/// consecuencias (aviso, suspensión temporal, baneo de login reversible).
struct UserModerationSheet: View {
    let uid: String
    @Environment(\.dismiss) private var dismiss
    @State private var mod: UserModerationDto? = nil
    @State private var loading = true
    @State private var reason = ""
    @State private var pending: PendingSanction?

    var body: some View {
        NavigationStack {
            ScrollView {
                if loading || mod == nil {
                    ProgressView().padding(.top, 40)
                        .frame(maxWidth: .infinity, minHeight: 320)
                } else if let m = mod {
                    VStack(alignment: .leading, spacing: 14) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(m.username.map { "@" + $0 } ?? (m.displayName ?? String(m.uid.prefix(10))))
                                .font(Cumbre.serif(20, .semibold)).foregroundStyle(Cumbre.ink)
                            Text(statusLine(m))
                                .font(.system(size: 12))
                                .foregroundStyle(m.banned ? Cumbre.bad : Cumbre.ink3)
                        }

                        // Orden pedido por Álvaro (TestFlight 351): avisar → nombre → sanciones → historial.
                        section(L("Avisar")) {
                            AdminTeamMessageSection(uid: uid) { updated in onUpdated(updated) }
                        }
                        section(L("Nombre y usuario")) {
                            AdminNameSection(uid: uid, username: m.username, displayName: m.displayName) { updated in
                                onUpdated(updated)
                            }
                        }
                        section(L("Sanciones"), tint: Cumbre.bad) { sanctions(m) }
                        section(L("Historial")) { history(m) }
                    }
                    .padding(16)
                }
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .navigationTitle("Moderación")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Cerrar") { dismiss() }.foregroundStyle(Cumbre.terra)
                }
            }
        }
        .task { await reload() }
        .confirmationDialog(pending?.title ?? "", isPresented: Binding(get: { pending != nil },
                                                                       set: { if !$0 { pending = nil } }),
                            titleVisibility: .visible, presenting: pending) { p in
            Button(p.confirm, role: p.grave ? .destructive : nil) { apply(p.op) }
            Button(L("Cancelar"), role: .cancel) {}
        } message: { p in
            Text(p.message)
        }
    }

    /// Una sanción esperando el «sí» del admin.
    private struct PendingSanction {
        let title: String
        let message: String
        let confirm: String
        let grave: Bool
        let op: () async -> UserModerationDto?
    }

    /// Tarjeta con título de sección (tokens del panel: AdminSectionLabel + adminCard).
    private func section<Content: View>(_ title: String, tint: Color? = nil,
                                        @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            AdminSectionLabel(text: title)
            VStack(alignment: .leading, spacing: 10) { content() }.adminCard(tint: tint)
        }
    }

    @ViewBuilder private func sanctions(_ m: UserModerationDto) -> some View {
        Text(L("Todas piden confirmación. El motivo se guarda para pruebas."))
            .font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
        AdminField(placeholder: L("Motivo"), text: $reason, axis: .vertical, lines: 1...4)
        actionButton(L("Enviar aviso"), Cumbre.terra) {
            ask(L("¿Enviar un aviso?"), L("Le llega un aviso formal y suma en su ficha."), L("Enviar aviso"), grave: false) {
                (await reporting(L("error_unknown")) { try await api().warnUser(uid: uid, reason: reasonOrNil()) }) ?? nil
            }
        }
        HStack(spacing: 8) {
            ForEach([7, 30], id: \.self) { days in
                actionButton(L("Suspender %@ d", "\(days)"), Cumbre.bad) {
                    ask(L("¿Suspender %@ días?", "\(days)"), L("No podrá entrar en la app durante %@ días.", "\(days)"),
                        L("Suspender"), grave: true) {
                        (await reporting(L("error_unknown")) { try await api().suspendUser(uid: uid, days: Int32(days), reason: reasonOrNil()) }) ?? nil
                    }
                }
            }
        }
        if m.banned {
            actionButton(L("Desbanear"), Cumbre.terra) {
                ask(L("¿Desbanear la cuenta?"), L("Podrá volver a entrar en la app."), L("Desbanear"), grave: false) {
                    (await reporting(L("error_unknown")) { try await api().unbanUser2(uid: uid, reason: reasonOrNil()) }) ?? nil
                }
            }
        } else {
            actionButton(L("Banear cuenta"), Cumbre.bad, filled: true) {
                ask(L("¿Banear la cuenta?"), L("No podrá entrar en la app hasta que la desbanees."), L("Banear"), grave: true) {
                    (await reporting(L("error_unknown")) { try await api().banUser2(uid: uid, reason: reasonOrNil()) }) ?? nil
                }
            }
        }
    }

    @ViewBuilder private func history(_ m: UserModerationDto) -> some View {
        Text(L("Denuncias")).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ink3)
        if m.reports.isEmpty {
            Text(L("Sin denuncias de contenido registradas.")).font(.system(size: 13)).foregroundStyle(Cumbre.ink3)
        } else {
            ForEach(Array(m.reports.prefix(8).enumerated()), id: \.offset) { _, rep in
                VStack(alignment: .leading, spacing: 1) {
                    Text("\(rep.type) · \(rep.reason)")
                        .font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.bad)
                    if let s = rep.snapshot {
                        Text(s).font(.system(size: 13)).foregroundStyle(Cumbre.ink).lineLimit(2)
                    }
                }
            }
        }
        // Acciones ya aplicadas (auditoría con motivo).
        if !m.actions.isEmpty {
            Text(L("Lo que le ha hecho el equipo")).font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(Cumbre.ink3).padding(.top, 6)
            ForEach(Array(m.actions.enumerated()), id: \.offset) { _, act in
                VStack(alignment: .leading, spacing: 1) {
                    Text(actionLabel(act.action) + (act.createdAt.map { " · " + String($0.prefix(10)) } ?? ""))
                        .font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    if let rs = act.reason, !rs.isEmpty {
                        Text(act.action == "MESSAGE" ? rs : "Motivo: \(rs)").font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                    }
                    if let s = act.snapshot, !s.isEmpty {
                        Text(s).font(.system(size: 12)).foregroundStyle(Cumbre.ink3).lineLimit(2)
                    }
                }
            }
        }
    }

    private func ask(_ title: String, _ message: String, _ confirm: String, grave: Bool,
                     _ op: @escaping () async -> UserModerationDto?) {
        pending = PendingSanction(title: title, message: message, confirm: confirm, grave: grave, op: op)
    }

    private func onUpdated(_ updated: UserModerationDto?) {
        if let updated { mod = updated } else { Task { await reload() } }
    }

    private func statusLine(_ m: UserModerationDto) -> String {
        var s = "\(m.reportCount) denuncia(s) · \(m.warnings) aviso(s)"
        if m.banned { s += " · BANEADO" }
        if let su = m.suspendedUntil { s += " · suspendido hasta \(String(su.prefix(10)))" }
        return s
    }

    private func api() -> KtorModerationApi { AppDependencies.shared.container.moderationApi }

    private func reasonOrNil() -> String? {
        let t = reason.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.isEmpty ? nil : t
    }
    private func actionLabel(_ a: String) -> String {
        switch a {
        case "WARN": return "Aviso"
        case "SUSPEND": return "Suspensión"
        case "BAN": return "Baneo"
        case "UNBAN": return "Desbaneo"
        case "DELETE_NOTE": return "Nota borrada"
        case "DELETE_COMMENT": return "Comentario borrado"
        case "DELETE_MEETUP": return "Quedada borrada"
        case "MESSAGE": return "Mensaje del Equipo Cumbre"
        case "RESET_USERNAME": return "Nombre de usuario restablecido"
        case "RESET_NAME": return "Nombre restablecido"
        case "RENAME_USER": return "Nombre cambiado por el equipo"
        case "DELETE_FEED_POST": return "Publicación borrada"
        case "DELETE_FEED_COMMENT": return "Comentario de Comunidad borrado"
        case "DELETE_BETA_LINK": return "Enlace de beta borrado"
        default: return a
        }
    }

    private func reload() async {
        loading = true
        mod = (await reporting(L("error_unknown")) { try await api().getUserModeration(uid: uid) }) ?? nil
        loading = false
    }

    private func apply(_ op: @escaping () async -> UserModerationDto?) {
        Task {
            let updated = await op()
            if let updated { mod = updated } else { await reload() }
        }
    }

    @ViewBuilder private func actionButton(_ label: String, _ color: Color, filled: Bool = false,
                                           _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(filled ? Color.white : color)
                .lineLimit(1).minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity).padding(.vertical, 10)
                .background(filled ? color : Color.clear, in: Capsule())
                .overlay(Capsule().stroke(color, lineWidth: 1))
        }.buttonStyle(.plain)
    }
}
