import Shared
import SwiftUI

/// Cómo está el servidor. Los números viven en su memoria: vuelven a cero con cada actualización.
struct AdminHealthView: View {
    let loader: AdminLoader<AdminHealth>
    @Environment(\.openURL) private var openURL

    var body: some View {
        AdminScreen(title: "Salud", refresh: { await loader.load() }) {
            AdminLoaded(loader, rows: 5) { h in
                status(h)
                HStack(spacing: 8) {
                    AdminNumber(value: "\(h.errors24h)", label: "errores 24 h", tint: h.errors24h > 0 ? Cumbre.bad : Cumbre.ink)
                    AdminNumber(value: "\(h.activeUsersToday)", label: "usuarios hoy")
                    AdminNumber(value: h.pendingContributions < 0 ? "–" : "\(h.pendingContributions)", label: "pendientes")
                }
                .padding(14).floatingCard()
                if h.assistantDailyLimit > 0 { assistant(h) }
                if !h.topErrors.isEmpty { errors(h.topErrors) }
                if !h.recentFailures.isEmpty { failures(h.recentFailures) }
                if !h.slowest.isEmpty { slowest(h.slowest) }
                AdminLead("Estos números empiezan de cero cada vez que se actualiza el servidor.")
            }
            WideButton("Abrir Crashlytics", look: .soft, icon: "arrow.up.right.square") {
                if let url = URL(string: "https://console.firebase.google.com/project/climbingteams/crashlytics") { openURL(url) }
            }
        }
        .task { await loader.load() }
    }

    private func status(_ h: AdminHealth) -> some View {
        let fine = h.errors24h == 0
        return HStack(spacing: 14) {
            Image(systemName: fine ? "checkmark.circle.fill" : "exclamationmark.triangle.fill").font(.system(size: 28)).foregroundStyle(fine ? Cumbre.ok : Cumbre.warn)
            VStack(alignment: .leading, spacing: 2) {
                Text(fine ? "Todo funciona" : "Funciona, con errores").font(.system(size: 17, weight: .bold)).foregroundStyle(Cumbre.ink)
                Text("Arriba desde hace \(uptime(Int(h.uptimeMinutes)))").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(14).floatingCard()
    }

    private func uptime(_ minutes: Int) -> String {
        if minutes >= 1440 { return adminCount(minutes / 1440, "día", "días") }
        return minutes >= 60 ? adminCount(minutes / 60, "hora", "horas") : adminCount(minutes, "minuto", "minutos")
    }

    private func assistant(_ h: AdminHealth) -> some View {
        let part = Double(h.assistantUsedToday) / Double(h.assistantDailyLimit)
        return PageCard {
            HStack {
                Text("Asistente hoy").font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink)
                Spacer(minLength: 8)
                Text("\(h.assistantUsedToday) de \(h.assistantDailyLimit)").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            AdminBar(part: part, tint: part >= 0.8 ? Cumbre.warn : Cumbre.ok)
        }
    }

    @ViewBuilder private func errors(_ list: [EndpointErrors]) -> some View {
        AdminHeading("Dónde fallan")
        AdminList(list, id: \.endpoint) { e in
            HStack(alignment: .top, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    TwoLines(e.endpoint, e.lastSummary ?? "")
                    if let at = e.last { Text("El último, \(adminAgo(at))").font(.system(size: 12)).foregroundStyle(Cumbre.ink3) }
                }
                AdminTag("\(e.count)", .bad)
            }
            .padding(.vertical, 10)
        }
    }

    @ViewBuilder private func failures(_ list: [FailureEvent]) -> some View {
        AdminHeading("Últimos fallos")
        VStack(spacing: 0) {
            ForEach(list.indices, id: \.self) { i in
                if i > 0 { RowRule() }
                HStack(alignment: .top, spacing: 10) {
                    TwoLines(list[i].endpoint, adminJoin(list[i].summary, adminAgo(list[i].at)))
                    AdminTag("\(list[i].status)")
                }
                .padding(.vertical, 10)
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
    }

    private func slowest(_ list: [EndpointLatency]) -> some View {
        let most = Double(max(list.map { Int($0.avgMs) }.max() ?? 1, 1))
        return PageCard("Lo más lento") {
            ForEach(list, id: \.endpoint) { l in
                VStack(alignment: .leading, spacing: 5) {
                    HStack(alignment: .firstTextBaseline) {
                        Text(l.endpoint).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        Spacer(minLength: 8)
                        Text("\(l.avgMs) ms").font(.system(size: 13, weight: .semibold)).foregroundStyle(l.avgMs > 1500 ? Cumbre.warn : Cumbre.ink2).fixedSize()
                    }
                    AdminBar(part: Double(l.avgMs) / most, tint: l.avgMs > 1500 ? Cumbre.warn : Cumbre.terra)
                    Text("Máximo \(l.maxMs) ms en \(adminCount(Int(l.calls), "llamada", "llamadas"))").font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                }
                .padding(.vertical, 4)
            }
        }
    }
}

/// Arreglos que se lanzan a mano.
struct AdminMaintenanceView: View {
    @State private var busy = false
    @State private var result: String?

    var body: some View {
        AdminScreen(title: "Mantenimiento") {
            PageCard {
                TwoLines("Rellenar grados", "Calcula la dificultad de las líneas que se guardaron sin ella. Se puede repetir sin problema.")
                WideButton(busy ? "Ejecutando…" : "Ejecutar", look: .soft, enabled: !busy) { Task { await run() } }
                if let result { AdminQuote(label: "Hecho", text: result) }
            }
        }
    }

    private func run() async {
        busy = true
        defer { busy = false }
        guard let r = await adminTry({ try await AppDependencies.shared.container.backfillGradeScore.invoke() }) else { return }
        result = "\(r.updated) puestas al día de \(r.total). \(r.unrecognized) con un grado que no se reconoce."
    }
}

/// Lo que hacen los admins: qué, cuándo y quién.
struct AdminLogsView: View {
    @StateObject private var loader = AdminLoader<[AdminLog]> { try await AppDependencies.shared.container.getAdminLogs.invoke(limit: 50) }
    @ObservedObject private var people = AdminPeople.shared

    var body: some View {
        AdminScreen(title: "Actividad de admins", refresh: { await loader.load() }) {
            AdminLoaded(loader, rows: 8) { logs in
                if logs.isEmpty { AdminEmpty("Sin actividad reciente") } else { AdminList(logs, id: \.id) { row($0) } }
            }
        }
        .task { await loader.load() }
        .task { await people.load() }
    }

    private func row(_ l: AdminLog) -> some View {
        let what = AdminLogText.describe(l.action)
        return HStack(alignment: .top, spacing: 12) {
            Image(systemName: what.icon).font(.system(size: 16)).foregroundStyle(what.bad ? Cumbre.bad : Cumbre.terra).frame(width: 38, height: 38)
                .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                TwoLines(what.text, detail(l))
                Text(adminJoin(people.name(l.actorUid), adminAgo(l.createdAt))).font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
            }
        }
        .padding(.vertical, 10)
    }

    /// Sobre quién o qué: a una persona se la nombra; lo demás, lo que apuntó el servidor.
    private func detail(_ l: AdminLog) -> String {
        let who = l.targetType.lowercased() == "user" ? people.byUid[l.targetId].map { adminName($0) } : nil
        return adminJoin(who, l.details.map(AdminLogText.detail))
    }
}

/// Los códigos que apunta el servidor, dichos en claro.
enum AdminLogText {
    struct What { let text: String; let icon: String; var bad = false }

    private static let known: [String: What] = [
        "APPROVE_SCHOOL_SUBMISSION": What(text: "Aprobó una escuela", icon: "checkmark"),
        "REJECT_SCHOOL_SUBMISSION": What(text: "Rechazó una escuela", icon: "xmark", bad: true),
        "SEND_PUSH": What(text: "Envió una notificación", icon: "bell"),
        "REORDER_SECTOR_BLOCKS": What(text: "Reordenó las piedras de un sector", icon: "arrow.up.arrow.down"),
        "BACKFILL_BACKUP_BEFORE_SECTOR_ORDER": What(text: "Copia de seguridad antes de numerar", icon: "externaldrive"),
        "MERGE_LOOSE_BLOCKS_INTO_SECTOR": What(text: "Juntó piedras sueltas en un sector", icon: "square.stack.3d.down.right"),
        "RESTORE_CONTENT": What(text: "Restauró una versión anterior", icon: "arrow.uturn.backward"),
        "GRANT_TRUST": What(text: "Marcó a alguien de confianza", icon: "checkmark.shield"),
        "REVOKE_TRUST": What(text: "Quitó la confianza a alguien", icon: "shield.slash", bad: true),
        "CREATE_RESTRICTION": What(text: "Puso una restricción", icon: "exclamationmark.triangle"),
        "UPDATE_RESTRICTION": What(text: "Cambió una restricción", icon: "exclamationmark.triangle"),
        "DELETE_RESTRICTION": What(text: "Quitó una restricción", icon: "trash", bad: true),
        "SET_FEATURE_FLAG": What(text: "Encendió o apagó una función", icon: "switch.2"),
        "UPDATE_GYM": What(text: "Editó un rocódromo", icon: "dumbbell"),
        "SAVE_TITLE_EFFECT": What(text: "Guardó un efecto de título", icon: "sparkles"),
        "SET_SPECIAL_TITLE": What(text: "Puso un título especial", icon: "sparkles"),
        "REMOVE_SPECIAL_TITLE": What(text: "Quitó un título especial", icon: "sparkles"),
        "RENAME_USER": What(text: "Cambió el nombre a alguien", icon: "pencil")
    ]

    static func describe(_ action: String) -> What {
        let words = action.replacingOccurrences(of: "_", with: " ").lowercased()
        return known[action] ?? What(text: words.prefix(1).uppercased() + words.dropFirst(), icon: "circle")
    }

    static func detail(_ text: String) -> String {
        var t = text
        for (code, plain) in [("Created school: ", "Escuela creada: "), ("Rejected: ", "Motivo: "), ("title='", "Título: '"), (" sent=", ", enviada a ")] {
            t = t.replacingOccurrences(of: code, with: plain)
        }
        // «la-cascaravana» → «La Cascaravana».
        return t.contains("-") && !t.contains(" ") && t.count < 60 && t.lowercased() == t ? adminSlug(t) : t
    }
}
