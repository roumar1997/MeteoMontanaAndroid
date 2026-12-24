import SwiftUI
import Shared

/// Las cuatro cosas de la app que se pueden mandar a un chat.
private enum SendKind: String, CaseIterable, Identifiable {
    case line, school, board, meetup
    var id: String { rawValue }
    var icon: String {
        switch self {
        case .line: return "mountain.2"
        case .school: return "map"
        case .board: return "square.grid.2x2"
        case .meetup: return "person.2"
        }
    }
}

/// La búsqueda de «Mandar al chat»: espera a que se deje de teclear y se queda con lo último pedido. nil: aún se está cargando.
@MainActor
private final class SendToChatModel: ObservableObject {
    @Published private(set) var lines: [MyLine]?
    @Published private(set) var schools: [SchoolChoice]?
    @Published private(set) var boards: [BoardChoice]?
    @Published private(set) var meetups: [Meetup]?
    private let sendables = AppDependencies.shared.container.chatSendables()

    /// Se llama desde un `.task(id:)`: al escribir otra letra, esta búsqueda se cancela.
    func find(_ kind: SendKind, _ query: String) async {
        if !query.isEmpty { try? await Task.sleep(nanoseconds: 300_000_000) }
        guard !Task.isCancelled else { return }
        switch kind {
        case .line: if let found = try? await sendables.lines(query: query), !Task.isCancelled { lines = found }
        case .school: await findSchools(query)
        case .board: if let found = try? await sendables.boards(query: query), !Task.isCancelled { boards = found }
        case .meetup: if let found = try? await sendables.meetups(query: query), !Task.isCancelled { meetups = found }
        }
    }

    private func findSchools(_ query: String) async {
        let known = AppDependencies.shared.locationBridge.hasPermission()
        let at = known ? ((try? await AppDependencies.shared.container.locationProvider?.current()) ?? nil) : nil
        guard let found = try? await sendables.schools(query: query, lat: at.map { KotlinDouble(value: $0.lat) }, lon: at.map { KotlinDouble(value: $0.lon) }), !Task.isCancelled else { return }
        schools = found
        if let scored = try? await sendables.withScores(shown: found), !Task.isCancelled { schools = scored }
    }
}

/// «Mandar al chat»: primero qué y luego cuál. Devuelve el mensaje ya escrito. Gemela de `SendToChatSheet.kt`.
struct SendToChatSheet: View {
    let onSend: (String) -> Void
    @StateObject private var model = SendToChatModel()
    @State private var kind: SendKind?
    @State private var query = ""
    @FocusState private var searching: Bool

    var body: some View {
        FloatingSheet(title: L(kind.map { "chat_send_\($0.rawValue)_title" } ?? "chat_send_title")) {
            if let kind { search(kind) } else {
                ForEach(SendKind.allCases) { option in
                    PickRow(title: L("chat_send_\(option.rawValue)"), detail: L("chat_send_\(option.rawValue)_hint"), leading: {
                        Image(systemName: option.icon).font(.system(size: 19)).foregroundStyle(Cumbre.terra).frame(width: 28)
                    }, trailing: { MenuChevron() }) { self.kind = option }
                }
            }
        } footer: { EmptyView() }
    }

    @ViewBuilder private func search(_ kind: SendKind) -> some View {
        FloatingSearchField(text: $query, placeholder: L("chat_send_\(kind.rawValue)_search"), focused: $searching)
            .padding(.vertical, 6)
        // Alto fijo de salida: la hoja no da saltos cuando llegan los resultados.
        LazyVStack(alignment: .leading, spacing: 0) { results(kind) }
            .frame(minHeight: UIScreen.main.bounds.height * 0.5, alignment: .top)
            .task(id: query) { await model.find(kind, query) }
    }

    @ViewBuilder private func results(_ kind: SendKind) -> some View {
        let base = ShareBase.url
        let blank = query.nilIfBlank == nil
        switch kind {
        case .line:
            if blank, model.lines?.isEmpty == false { SheetNote(L("chat_send_line_mine")).padding(.top, 4) }
            list(model.lines, id: { $0.hit.stableId }) { line in
                let hit = line.hit
                let detail = [hit.schoolName, stoneName(hit.blockName), startTypeLabel(hit.startType)?.lowercased() ?? "", line.done ? L("chat_send_done") : ""]
                PickRow(title: hit.lineName ?? hit.blockName, detail: detail.filter { !$0.isEmpty }.joined(separator: " · "),
                        leading: { LineThumb(photoUrl: hit.photoPath, linePath: hit.linePath, grade: hit.grade, side: 50) }, trailing: { SplitGradePill(grade: hit.grade, lineId: hit.lineId) }) {
                    onSend(ChatCaptions.shared.line(line: hit, base: base))
                }
            }
        case .school:
            list(model.schools, id: { $0.school.id }) { c in
                PickRow(title: c.school.name, detail: [c.km.map { "\($0.intValue) km" }, c.school.region].compactMap { $0 }.joined(separator: " · "),
                        leading: { MiniSatellite(lat: c.school.lat, lon: c.school.lon, side: 46) }, trailing: { if let s = c.score { ScoreTag(score: s.intValue) } }) {
                    onSend(ChatCaptions.shared.school(school: c.school, base: base))
                }
            }
        case .board:
            if blank, model.boards?.isEmpty == true { SheetNote(L("chat_send_board_type")).padding(.vertical, 10) } else {
                list(model.boards, id: { "\($0.board.wire)·\($0.name)·\($0.angle?.intValue ?? -1)·\($0.grade)" }) { b in
                    PickRow(title: b.name, detail: [ChatCaptions.shared.boardName(wire: b.board.wire), b.angle.map { "\($0.intValue)°" }].compactMap { $0 }.joined(separator: " · "),
                            leading: { tile("square.grid.2x2") }, trailing: { GradePill(grade: b.grade) }) { onSend(ChatCaptions.shared.board(b: b, base: base)) }
                }
            }
        case .meetup:
            if blank, model.meetups?.isEmpty == true { SheetNote(L("chat_send_meetup_empty")).padding(.vertical, 10) } else {
                list(model.meetups, id: { $0.id }) { m in
                    PickRow(title: m.name, detail: ([m.placeName ?? m.schoolName].compactMap { $0 } + m.days.prefix(3).map { MeetupDays.label($0) }).joined(separator: " · "),
                            leading: { tile("person.2") }, trailing: { EmptyView() }) { onSend(ChatCaptions.shared.meetup(meetup: m, base: base)) }
                }
            }
        }
    }

    @ViewBuilder private func list<T, Row: View>(_ items: [T]?, id: @escaping (T) -> String, @ViewBuilder row: @escaping (T) -> Row) -> some View {
        if let items {
            if items.isEmpty { SheetNote(L("chat_send_none")).padding(.vertical, 12) } else {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in row(item).id(id(item)) }
            }
        } else { ProgressView().frame(maxWidth: .infinity).padding(28) }
    }

    private func tile(_ icon: String) -> some View {
        RoundedRectangle(cornerRadius: 12).fill(Cumbre.paper).frame(width: 46, height: 46).overlay(Image(systemName: icon).font(.system(size: 19)).foregroundStyle(Cumbre.terra))
    }
}

private struct PickRow<Leading: View, Trailing: View>: View {
    let title: String
    let detail: String
    @ViewBuilder let leading: () -> Leading
    @ViewBuilder let trailing: () -> Trailing
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    leading()
                    VStack(alignment: .leading, spacing: 1) {
                        Text(title).font(.system(size: 15.5, weight: .bold)).foregroundStyle(Cumbre.ink)
                        if !detail.isEmpty { Text(detail).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
                    }
                    .lineLimit(2).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                    trailing()
                }
                .frame(minHeight: 58).padding(.vertical, 4)
                RowRule()
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
