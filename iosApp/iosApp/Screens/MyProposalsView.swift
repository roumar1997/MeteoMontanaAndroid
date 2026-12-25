import Shared
import SwiftUI

/// Una propuesta mía, sea una escuela nueva o un cambio dentro de una que ya existe.
enum MyProposal: Identifiable {
    case school(Submission), change(Contribution, ProposalCard)

    var id: String { switch self { case .school(let s): return "s\(s.id)"; case .change(let c, _): return "c\(c.id)" } }
    var status: String { switch self { case .school(let s): return s.status; case .change(let c, _): return c.status } }
    var createdAt: String? { switch self { case .school(let s): return s.createdAt; case .change(let c, _): return c.createdAt } }
    var reason: String? { switch self { case .school(let s): return s.reviewReason; case .change(let c, _): return c.reviewReason } }
    var card: ProposalCard? { if case .change(_, let card) = self { return card } else { return nil } }
    var icon: String { card?.type.icon ?? "plus" }

    var title: String {
        guard let card else { return L("sb_type_school") }
        return card.type == .lines ? changesIn(card.target) : card.type.label
    }

    /// Qué cambia: las líneas, el nombre nuevo o cuánto se mueve.
    var facts: String? {
        guard let card else { return nil }
        let target = card.type == .lines ? nil : card.target.map { stoneName($0) }
        var change: String?
        if let name = card.newName {
            change = card.target != nil || card.type == .name ? L("pp_new_name", name) : name
        } else if let meters = card.movedMeters {
            change = L("pp_moved", meters.intValue)
        } else if card.lines > 0 {
            let names = card.lineNames.prefix(3).joined(separator: ", ")
            change = LP("pr_lines_count", Int(card.lines)) + (names.isEmpty ? "" : ": " + names + (card.lineNames.count > 3 ? "…" : ""))
        }
        return joined([target, change])
    }

    /// Dónde está.
    var place: String? {
        switch self {
        case .school(let s): return joined([s.proposedName, s.proposedRegion])
        case .change(let c, _): return joined([c.schoolName])
        }
    }

    /// A dónde lleva tocarla. Una escuela propuesta solo se puede abrir cuando ya existe.
    var stop: ProposalStop? {
        switch self {
        case .school(let s): return s.createdSchoolId.map { ProposalStop(schoolId: $0) }
        case .change(let c, let card): return ProposalStop(schoolId: c.schoolId, blockId: card.blockId)
        }
    }

    private func joined(_ parts: [String?]) -> String? {
        var seen: [String] = []
        for p in parts.compactMap({ $0?.trimmingCharacters(in: .whitespaces) }) where !p.isEmpty && !seen.contains(p) { seen.append(p) }
        return seen.isEmpty ? nil : seen.joined(separator: " · ")
    }
}

/// La escuela a la que lleva una fila, con lo que se abre al llegar.
struct ProposalStop: Identifiable, Hashable {
    let schoolId: String
    var blockId: String?
    var draft: StoneDraftStore.Key?
    var id: String { "\(schoolId)|\(blockId ?? "")|\(draft?.id ?? "")" }
}

/// «Cambios en Piedra 12», o sin decir cuál si no se sabe.
func changesIn(_ stone: String?) -> String {
    guard let stone, !stone.trimmingCharacters(in: .whitespaces).isEmpty else { return L("sb_type_lines") }
    return L("pp_changes_in", stoneName(stone))
}

extension ProposalType {
    var icon: String { isCorrection ? "pencil" : "mappin" }

    var label: String {
        switch self {
        case .stone: return L("my_submissions_screen_v3_piedra_nueva")
        case .lines: return L("sb_type_lines")
        case .line: return L("sb_type_line")
        case .parking: return L("pr_new_parking")
        case .sector: return L("pr_new_sector")
        case .position: return L("pr_fix_position")
        case .name: return L("pr_fix_name")
        case .placeName: return L("pr_place_name_fixed")
        case .style: return L("pr_fix_style")
        case .inSector: return L("sb_type_in_sector")
        default: return L("sb_type_other")
        }
    }
}

@MainActor
final class MyProposalsModel: ObservableObject {
    @Published private(set) var proposals: [MyProposal]?
    @Published private(set) var error: String?
    private var schools: [Submission] = []
    private var changes: [MyProposal] = []
    private let container = AppDependencies.shared.container

    func load() async {
        error = nil
        async let s = try? container.getMySubmissions.invoke()
        async let c = try? container.getMyContributions.invoke()
        let (gotSchools, gotChanges) = await (s, c)
        // Sin red no debe verse «no tienes propuestas»: si fallan las dos, se queda lo anterior o sale el error.
        guard gotSchools != nil || gotChanges != nil else {
            if proposals == nil { error = L("error_unknown") }
            return
        }
        schools = gotSchools ?? schools
        if let gotChanges {
            let cards = (try? await container.queues.places.cards(proposals: gotChanges)) ?? gotChanges.map { ProposalCard.companion.of(c: $0, block: nil) }
            changes = zip(gotChanges, cards).map { MyProposal.change($0, $1) }
        }
        proposals = (schools.map(MyProposal.school) + changes).sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
    }
}

/// Lo que está sin enviar en este móvil y, debajo, todo lo que he propuesto, lo más nuevo primero: qué es, qué cambia y cómo va.
/// Gemela de `MySubmissionsScreen.kt`.
struct MyProposalsView: View {
    @StateObject private var model = MyProposalsModel()
    @StateObject private var unsent = UnsentModel()
    @State private var opened: ProposalStop?

    var body: some View {
        FullListPage(title: L("sb_my_proposals"), onRefresh: { await model.load() }) {
            UnsentSections(model: unsent) { opened = $0 }
            if let all = model.proposals {
                if all.isEmpty {
                    if unsent.isEmpty { EmptyNotice(icon: "mappin", title: L("submissions_empty_proposals"), note: L("submissions_empty_message")) }
                } else {
                    if !unsent.isEmpty { FieldLabel(L("pp_sent")) }
                    HStack(alignment: .lastTextBaseline, spacing: 8) {
                        Text("\(all.count)").font(Cumbre.serif(28, .bold)).foregroundStyle(Cumbre.ink)
                        Text(LP("ac_contributions", all.count)).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                        Spacer(minLength: 0)
                    }
                    .padding(14).floatingCard().padding(.bottom, 8)
                    ForEach(all) { p in ProposalRow(proposal: p, onOpen: p.stop.map { stop in { opened = stop } }).padding(.bottom, 8) }
                }
            } else if let error = model.error {
                VStack(spacing: 12) {
                    Text(error).font(.system(size: 14)).foregroundStyle(Cumbre.bad).multilineTextAlignment(.center)
                    WideButton(L("sb_retry")) { Task { await model.load() } }
                }
                .padding(24)
            } else { ProgressView().padding(40) }
        }
        .task { await model.load() }
        .task { await unsent.watch() }
        // También al volver de seguir una: puede haberse enviado o cambiado.
        .onAppear { unsent.refresh() }
        // Lo que acaba de salir de la cola ya está en el servidor.
        .onChange(of: unsent.waiting.count) { before, now in if now < before { Task { await model.load() } } }
        .navigationDestination(item: $opened) { stop in
            SchoolDetailLoaderView(schoolId: stop.schoolId, openVia: stop.blockId, start: stop.draft.map { SchoolStart.draft($0) })
        }
    }
}

private struct ProposalRow: View {
    let proposal: MyProposal
    let onOpen: (() -> Void)?

    var body: some View {
        ProposalCardRow(photo: proposal.card?.photo.map { RowPhoto.server($0) }, icon: proposal.icon, onOpen: onOpen) {
            RowTitle(proposal.title)
            if let facts = proposal.facts { RowNote(facts) }
            if let place = proposal.place { RowNote(place) }
            if let reason = proposal.reason, !reason.trimmingCharacters(in: .whitespaces).isEmpty {
                RowNote(L("my_submissions_screen_v2_motivo_1_s", reason), color: Cumbre.bad)
            }
            HStack(spacing: 8) {
                status
                if let at = proposal.createdAt { Text(feedRelativeTime(at)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2) }
            }
        } trailing: {
            if onOpen != nil { Image(systemName: "chevron.right").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2).frame(maxHeight: .infinity) }
        }
    }

    private var status: MeetupTag {
        switch proposal.status.uppercased() {
        case "APPROVED": return MeetupTag(L("w_approved"), color: Cumbre.ok, fill: Cumbre.ok.opacity(0.15))
        case "REJECTED": return MeetupTag(L("w_rejected"), color: Cumbre.bad, fill: Cumbre.bad.opacity(0.12))
        default: return MeetupTag(L("w_pending"), color: Cumbre.onSoftTerra, fill: Cumbre.softTerra)
        }
    }
}
