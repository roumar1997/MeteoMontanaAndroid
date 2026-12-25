import Shared
import SwiftUI

/// Todos los usuarios, o los que han entrado en un periodo.
struct AdminUsersView: View {
    enum Filter: Hashable { case active(AdminSpan), all, new }

    @State private var filter: Filter
    @State private var query = ""
    @StateObject private var model = AdminUsersModel()
    @StateObject private var assistant = AssistantFlagStore()

    init(start: Filter) { _filter = State(initialValue: start) }

    private static let options: [(key: Filter, label: String)] =
        AdminSpan.allCases.map { (key: Filter.active($0), label: $0.label) } + [(key: .all, label: "Todos"), (key: .new, label: "Nuevos")]

    var body: some View {
        AdminScreen(title: "Usuarios", refresh: { await model.loader(filter).load() }) {
            AdminSearch(hint: "Nombre o usuario", text: $query)
            AdminChips(options: Self.options, selected: filter) { filter = $0 }
            AdminLoaded(model.loader(filter), rows: 8) { users in
                let shown = visible(users)
                AdminLead(adminCount(shown.count, "persona", "personas"))
                if shown.isEmpty { AdminEmpty(query.isEmpty ? "Nadie en este periodo" : "Nadie se llama así") } else {
                    AdminList(shown, id: \.uid) { row($0) }
                }
            }
            .id(filter)
        }
        .task(id: filter) { await model.loader(filter).load() }
    }

    private func visible(_ users: [AdminUserRow]) -> [AdminUserRow] {
        var list = users
        if case .active = filter { list.sort { ($0.lastSeen ?? "") > ($1.lastSeen ?? "") } } else { list.sort { ($0.createdAt ?? "") > ($1.createdAt ?? "") } }
        if filter == .new {
            let since = Date().addingTimeInterval(-7 * 86400)
            list = list.filter { (adminDate($0.createdAt) ?? .distantPast) >= since }
        }
        let q = query.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "@", with: "")
        guard !q.isEmpty else { return list }
        return list.filter { ($0.username ?? "").localizedStandardContains(q) || ($0.displayName ?? "").localizedStandardContains(q) }
    }

    /// En «Todos» y «Nuevos» lo que cuenta es cuándo llegó; en los demás, cuándo entró por última vez.
    private func row(_ u: AdminUserRow) -> some View {
        var when = u.lastSeen == nil ? "sin entradas apuntadas" : adminAgo(u.lastSeen)
        if filter == .new || filter == .all, u.createdAt != nil { when = "llegó \(adminAgo(u.createdAt))" }
        let given = u.contributionCount > 0 ? adminCount(Int(u.contributionCount), "aportación", "aportaciones") : nil
        return AdminPersonRow(uid: u.uid, name: u.displayName?.nilIfBlank ?? adminName(u), photo: u.photoPath,
                              detail: adminJoin(u.username.map { "@" + $0 }, when, given)) {
            if u.reportCount > 0 { AdminTag(adminCount(Int(u.reportCount), "denuncia", "denuncias"), .bad) }
            if u.isAdmin { AdminTag("Admin", .hot) } else if assistant.flags[u.uid] == true { AdminTag("IA", .hot) }
        }
        .onAppear { if !u.isAdmin { assistant.want(u.uid) } }
    }
}

/// Una lectura por periodo; «Todos» y «Nuevos» salen de la misma.
@MainActor
private final class AdminUsersModel: ObservableObject {
    private var loaders: [Int32: AdminLoader<[AdminUserRow]>] = [:]

    func loader(_ filter: AdminUsersView.Filter) -> AdminLoader<[AdminUserRow]> {
        var days: Int32 = 0
        if case .active(let span) = filter { days = span.rawValue }
        if let l = loaders[days] { return l }
        let l = AdminLoader<[AdminUserRow]> { [days] in
            let c = AppDependencies.shared.container
            if days > 0 { return try await c.getAdminActiveUsers.invoke(days: days) }
            let rows = try await c.getAdminUsers.invoke()
            AdminPeople.shared.set(rows)
            return rows
        }
        loaders[days] = l
        return l
    }
}

/// Si cada persona tiene el asistente de IA activado a mano (se pide al aparecer su fila y se recuerda).
@MainActor
final class AssistantFlagStore: ObservableObject {
    @Published private(set) var flags: [String: Bool] = [:]
    private var asked: Set<String> = []

    func want(_ uid: String) {
        guard !asked.contains(uid) else { return }
        asked.insert(uid)
        Task {
            if let on = try? await AppDependencies.shared.container.getUserAssistantAccess.invoke(uid: uid) {
                flags[uid] = on.boolValue
            } else { asked.remove(uid) }
        }
    }
}
