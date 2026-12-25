import Shared
import SwiftUI

/// Quién entró en un punto de la gráfica: una hora de hoy, un día o una semana. Por días se puede ir al anterior y al siguiente.
struct AdminWhoView: View {
    let point: PeoplePoint
    /// nil = el día que se tocó.
    @State private var day: String?

    private var from: String { day ?? point.from }
    private var single: Bool { point.hour == nil && point.from == point.to }
    private var isLast: Bool { from >= todayIso() }

    var body: some View {
        AdminScreen(title: "Quién entró") {
            if single {
                HStack(spacing: 8) {
                    WideButton("Día anterior", look: .soft, icon: "chevron.left") { move(-1) }
                    WideButton("Siguiente", look: .soft, enabled: !isLast, icon: "chevron.right") { move(1) }
                }
            }
            AdminWhoList(from: from, to: single ? from : point.to, hour: point.hour?.intValue).id(from)
        }
    }

    private func move(_ days: Int) {
        guard let date = adminDate(from), let next = Calendar.current.date(byAdding: .day, value: days, to: date) else { return }
        day = todayIso(next)
    }
}

private struct AdminWhoList: View {
    struct Entry { let user: ActiveUserRow; let times: Int }
    struct Found { let entries: [Entry]; let opens: Int }

    let from: String
    let to: String
    let hour: Int?
    @StateObject private var loader: AdminLoader<Found>

    init(from: String, to: String, hour: Int?) {
        self.from = from; self.to = to; self.hour = hour
        _loader = StateObject(wrappedValue: AdminLoader { try await AdminWhoList.read(from: from, to: to, hour: hour) })
    }

    var body: some View {
        AdminLoaded(loader) { found in
            lead(found).font(.system(size: 14)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true).padding(.horizontal, 4)
            if found.entries.isEmpty { AdminEmpty("No entró nadie") } else {
                AdminList(found.entries, id: \.user.uid) { e in
                    AdminPersonRow(uid: e.user.uid, name: e.user.displayName?.nilIfBlank ?? adminName(username: e.user.username, displayName: nil), photo: e.user.photoPath,
                                   detail: adminJoin(e.user.username.map { "@" + $0 }, adminCount(e.times, "vez", "veces"), adminAgo(e.user.lastSeen)))
                }
            }
        }
        .task { await loader.loadIfNeeded() }
    }

    private func lead(_ f: Found) -> Text {
        let people = adminCount(f.entries.count, "persona", "personas")
        if let hour {
            return Text("Hoy a \(hour == 1 ? "la 1" : "las \(hour)")").bold() + Text(": \(people). Es la hora de su última entrada; las veces son de todo el día.")
        }
        return Text(when).bold() + Text(": \(people) y \(adminCount(f.opens, "apertura", "aperturas")).")
    }

    private var when: String {
        guard let a = adminDate(from), let b = adminDate(to) else { return "Ese día" }
        if from != to { return "Del \(adminDay(a)) al \(adminDay(b))" }
        return Calendar.current.isDateInToday(a) ? "Hoy" : "El \(adminDay(a))"
    }

    /// El servidor da un día por petición: una semana son siete, juntando a cada persona.
    private static func read(from: String, to: String, hour: Int?) async throws -> Found {
        var users: [String: ActiveUserRow] = [:]
        var times: [String: Int] = [:]
        var opens = 0
        var day = from
        while day <= to {
            let activity = try await AppDependencies.shared.container.getDailyActivity.invoke(date: day)
            opens += Int(activity.totalOpens)
            for u in activity.users {
                users[u.uid] = u
                times[u.uid, default: 0] += Int(u.openCount)
            }
            guard let date = adminDate(day), let next = Calendar.current.date(byAdding: .day, value: 1, to: date) else { break }
            day = todayIso(next)
        }
        let kept = users.values.filter { u in
            guard let hour else { return true }
            return adminDate(u.lastSeen).map { Calendar.current.component(.hour, from: $0) == hour } ?? false
        }
        let entries = kept.sorted { ($0.lastSeen ?? "") > ($1.lastSeen ?? "") }.map { Entry(user: $0, times: times[$0.uid] ?? 1) }
        return Found(entries: entries, opens: opens)
    }
}

/// Una persona en una lista del panel: tocarla abre su ficha.
struct AdminPersonRow<Trail: View>: View {
    let uid: String
    let name: String
    let photo: String?
    let detail: String
    @ViewBuilder var trail: () -> Trail
    var body: some View {
        NavigationLink { AdminPersonView(uid: uid) } label: {
            AdminLine(title: name, detail: detail) { AvatarCircle(url: photo, size: 42, uid: uid) } trail: {
                trail()
                AdminChevron()
            }
        }
        .buttonStyle(.plain)
    }
}

extension AdminPersonRow where Trail == EmptyView {
    init(uid: String, name: String, photo: String?, detail: String) {
        self.init(uid: uid, name: name, photo: photo, detail: detail, trail: { EmptyView() })
    }
}
