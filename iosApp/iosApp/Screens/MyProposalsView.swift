import Shared
import SwiftUI

/// Una propuesta mía, sea una escuela nueva o un cambio dentro de una que ya existe.
enum MyProposal: Identifiable {
    case school(Submission), change(Contribution)

    var id: String { switch self { case .school(let s): return "s\(s.id)"; case .change(let c): return "c\(c.id)" } }
    var status: String { switch self { case .school(let s): return s.status; case .change(let c): return c.status } }
    var createdAt: String? { switch self { case .school(let s): return s.createdAt; case .change(let c): return c.createdAt } }
    var reason: String? { switch self { case .school(let s): return s.reviewReason; case .change(let c): return c.reviewReason } }

    var icon: String {
        switch self {
        case .school: return "plus"
        case .change(let c): return ProposalType.companion.of(c: c).isCorrection ? "pencil" : "mappin"
        }
    }

    var title: String {
        guard case .change(let c) = self else { return L("sb_type_school") }
        switch ProposalType.companion.of(c: c) {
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

    /// El nombre de lo propuesto, si lo tiene, y dónde está.
    var place: String {
        let parts: [String?]
        switch self {
        case .school(let s): parts = [s.proposedName, s.proposedRegion]
        case .change(let c): parts = [c.name, c.schoolName]
        }
        var seen: [String] = []
        for p in parts.compactMap({ $0?.trimmingCharacters(in: .whitespaces) }) where !p.isEmpty && !seen.contains(p) { seen.append(p) }
        return seen.joined(separator: " · ")
    }
}

@MainActor
final class MyProposalsModel: ObservableObject {
    @Published private(set) var proposals: [MyProposal]?
    @Published private(set) var error: String?
    private var schools: [Submission] = []
    private var changes: [Contribution] = []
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
        changes = gotChanges ?? changes
        proposals = (schools.map(MyProposal.school) + changes.map(MyProposal.change)).sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
    }
}

/// Todo lo que he propuesto, lo más nuevo primero: qué es, en qué escuela y cómo va. Gemela de `MySubmissionsScreen.kt`.
struct MyProposalsView: View {
    @StateObject private var model = MyProposalsModel()

    var body: some View {
        FullListPage(title: L("sb_my_proposals"), onRefresh: { await model.load() }) {
            if let all = model.proposals {
                if all.isEmpty { EmptyNotice(icon: "mappin", title: L("submissions_empty_proposals"), note: L("submissions_empty_message")) } else {
                    HStack(alignment: .lastTextBaseline, spacing: 8) {
                        Text("\(all.count)").font(Cumbre.serif(28, .bold)).foregroundStyle(Cumbre.ink)
                        Text(LP("ac_contributions", all.count)).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                        Spacer(minLength: 0)
                    }
                    .padding(14).floatingCard().padding(.bottom, 8)
                    ForEach(all) { ProposalRow(proposal: $0).padding(.bottom, 8) }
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
    }
}

private struct ProposalRow: View {
    let proposal: MyProposal

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: proposal.icon).font(.system(size: 18)).foregroundStyle(Cumbre.onSoftTerra).frame(width: 40, height: 40).background(Cumbre.softTerra, in: Circle())
            VStack(alignment: .leading, spacing: 3) {
                Text(proposal.title).font(.system(size: 15.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                Text(proposal.place).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                if let reason = proposal.reason, !reason.trimmingCharacters(in: .whitespaces).isEmpty {
                    Text(L("my_submissions_screen_v2_motivo_1_s", reason)).font(.system(size: 13)).foregroundStyle(Cumbre.bad)
                }
                HStack(spacing: 8) {
                    status
                    if let at = proposal.createdAt { Text(feedRelativeTime(at)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2) }
                }
            }
            .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(14).floatingCard()
    }

    private var status: MeetupTag {
        switch proposal.status.uppercased() {
        case "APPROVED": return MeetupTag(L("w_approved"), color: Cumbre.ok, fill: Cumbre.ok.opacity(0.15))
        case "REJECTED": return MeetupTag(L("w_rejected"), color: Cumbre.bad, fill: Cumbre.bad.opacity(0.12))
        default: return MeetupTag(L("w_pending"), color: Cumbre.onSoftTerra, fill: Cumbre.softTerra)
        }
    }
}
