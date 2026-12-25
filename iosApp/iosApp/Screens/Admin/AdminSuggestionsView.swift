import Shared
import SwiftUI

/// Lo que escribe la gente desde la ayuda. Responder le avisa y la da por atendida.
struct AdminSuggestionsView: View {
    let model: AdminModel
    let loader: AdminLoader<[AdminSuggestionRow]>
    @State private var showDone = false
    @State private var answering: Target?

    private struct Target: Identifiable { let row: AdminSuggestionRow; var id: String { row.id } }

    var body: some View {
        AdminScreen(title: "Sugerencias", refresh: { await loader.load() }) {
            AdminLoaded(loader, rows: 4) { rows in
                let waiting = rows.filter { !$0.resolved }, done = rows.filter(\.resolved)
                if waiting.isEmpty { AdminEmpty("Todas atendidas") }
                ForEach(waiting, id: \.id) { card($0) }
                if !done.isEmpty {
                    Button { withAnimation { showDone.toggle() } } label: {
                        AdminMenuLabel(icon: showDone ? "chevron.up" : "chevron.down", label: "Atendidas", value: "\(done.count)", chevron: false)
                    }
                    .buttonStyle(.plain).padding(.horizontal, 14).floatingCard()
                    if showDone { ForEach(done, id: \.id) { card($0) } }
                }
            }
        }
        .task { await loader.load() }
        .task { await AdminPeople.shared.load() }
        .sheet(item: $answering) { t in AdminAnswerSheet(model: model, row: t.row) }
    }

    private func card(_ s: AdminSuggestionRow) -> some View {
        AdminSuggestionCard(row: s, onAnswer: { answering = Target(row: s) }, onDone: { Task { _ = await model.answer(s.id, resolved: true, reply: nil) } })
    }
}

private struct AdminSuggestionCard: View {
    let row: AdminSuggestionRow
    let onAnswer: () -> Void
    let onDone: () -> Void
    @ObservedObject private var people = AdminPeople.shared

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(row.message).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
            NavigationLink { AdminPersonView(uid: row.uid) } label: {
                Text(adminJoin(people.name(row.uid, fallback: row.displayName ?? row.email), adminAgo(row.createdAt), platform))
                    .font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.leading).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if let reply = row.adminReply?.nilIfBlank { AdminQuote(label: "Tu respuesta", text: reply) }
            FlowLayoutView(spacing: 6) {
                ChoicePill(row.adminReply?.nilIfBlank == nil ? "Responder" : "Responder otra vez", !row.resolved, action: onAnswer)
                if !row.resolved { ChoicePill("Atendida", false, action: onDone) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard()
    }

    private var platform: String {
        let name = ["ios": "iPhone", "android": "Android"][row.platform.lowercased()] ?? row.platform
        return [name, row.appVersion ?? ""].filter { !$0.isEmpty }.joined(separator: " ")
    }
}

private struct AdminAnswerSheet: View {
    let model: AdminModel
    let row: AdminSuggestionRow
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var busy = false

    var body: some View {
        FloatingSheet(title: "Responder", subtitle: "Le llega un aviso con tu respuesta.") {
            VStack(alignment: .leading, spacing: 12) {
                AdminQuote(text: row.message)
                SheetField("Tu respuesta", text: $text, maxLines: 8)
            }
            .padding(.top, 6)
        } footer: {
            WideButton("Enviar", enabled: !busy && text.nilIfBlank != nil) {
                busy = true
                Task {
                    let done = await model.answer(row.id, resolved: nil, reply: text.trimmingCharacters(in: .whitespacesAndNewlines))
                    busy = false
                    if done { dismiss() }
                }
            }
        }
    }
}
