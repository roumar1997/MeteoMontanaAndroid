import Shared
import SwiftUI

/// Las notas que la gente deja en las escuelas.
struct AdminNotesView: View {
    @StateObject private var loader = AdminLoader<[AdminNoteRow]> { try await AppDependencies.shared.container.getAdminNotes.invoke() }
    @ObservedObject private var people = AdminPeople.shared
    @ObservedObject private var schools = AdminSchools.shared
    @State private var query = ""

    var body: some View {
        AdminScreen(title: "Notas", refresh: { await loader.load() }) {
            AdminSearch(hint: "Buscar en las notas", text: $query)
            AdminLoaded(loader, rows: 7) { all in
                let shown = matches(all)
                if shown.isEmpty { AdminEmpty(all.isEmpty ? "Todavía no hay ninguna" : "Ninguna dice eso") } else {
                    AdminList(shown, id: \.id) { n in
                        NavigationLink { AdminNotePage(note: n) } label: { row(n) }.buttonStyle(.plain)
                    }
                }
            }
        }
        .task { await loader.load() }
        .task { await people.load() }
        .task { await schools.load() }
    }

    private func matches(_ all: [AdminNoteRow]) -> [AdminNoteRow] {
        let q = query.trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return all }
        return all.filter { n in [n.text, n.author ?? "", schools.name(n.schoolId) ?? ""].contains { $0.localizedStandardContains(q) } }
    }

    private func row(_ n: AdminNoteRow) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text(n.text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).lineLimit(3)
                Text(adminJoin(schools.name(n.schoolId), people.name(n.uid, fallback: n.author), adminAgo(n.createdAt))).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            AdminChevron()
        }
        .padding(.vertical, 10).contentShape(Rectangle())
    }
}

/// Una nota entera, con su escuela y quién la escribió.
private struct AdminNotePage: View {
    let note: AdminNoteRow
    @ObservedObject private var people = AdminPeople.shared
    @ObservedObject private var schools = AdminSchools.shared

    var body: some View {
        AdminScreen(title: "Nota") {
            PageCard {
                Text(note.text).font(.system(size: 15)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true).textSelection(.enabled)
                Text(adminAgo(note.createdAt)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            }
            AdminRows {
                if let id = note.schoolId?.nilIfBlank {
                    NavigationLink { SchoolDetailLoaderView(schoolId: id) } label: { AdminMenuLabel(icon: "mountain.2", label: "Ver la escuela", value: schools.name(id) ?? "") }.buttonStyle(.plain)
                    RowRule()
                }
                AdminPersonRow(uid: note.uid, name: people.name(note.uid, fallback: note.author), photo: people.photo(note.uid), detail: "Quien la escribió")
            }
        }
    }
}
