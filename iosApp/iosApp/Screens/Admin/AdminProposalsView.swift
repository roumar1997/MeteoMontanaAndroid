import Shared
import SwiftUI

/// Lo que manda la gente: pendiente, aprobado y rechazado, por escuela.
struct AdminProposalsView: View {
    let model: AdminModel
    @State private var status: AdminProposalStatus = .pending

    var body: some View {
        AdminScreen(title: "Propuestas", help: "proposals", refresh: { await model.loader(status).load() }) {
            AdminStatusTabs(selected: $status, pending: model.pending, approved: model.approved, rejected: model.rejected)
                .guideTarget("proposals.tabs")
            AdminProposalList(model: model, loader: model.loader(status)).id(status)
        }
        .task(id: status) { await model.loader(status).load() }
        // Para que las otras dos pestañas digan cuántas hay sin tener que abrirlas.
        .task { for s in AdminProposalStatus.allCases { await model.loader(s).loadIfNeeded() } }
    }
}

/// Las tres listas, con cuántas hay debajo de cada una en cuanto se sabe.
private struct AdminStatusTabs: View {
    @Binding var selected: AdminProposalStatus
    @ObservedObject var pending: AdminLoader<[AdminProposal]>
    @ObservedObject var approved: AdminLoader<[AdminProposal]>
    @ObservedObject var rejected: AdminLoader<[AdminProposal]>

    var body: some View {
        WeightedRow(spacing: 0) {
            ForEach(AdminProposalStatus.allCases, id: \.self) { s in
                let on = s == selected
                Button { selected = s } label: {
                    VStack(spacing: 0) {
                        Text(s.label).font(.system(size: 12.5, weight: .semibold))
                        Text(count(s).map { "\($0)" } ?? "–").font(.system(size: 11)).opacity(0.85)
                    }
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .foregroundStyle(on ? .white : Cumbre.ink2).padding(.horizontal, 4).frame(maxWidth: .infinity, minHeight: 42)
                    .background(on ? Cumbre.terraFill : .clear, in: Capsule()).contentShape(Capsule())
                }
                .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
                .rowWeight(1)
            }
        }
        .padding(3).floatingBar()
    }

    private func count(_ s: AdminProposalStatus) -> Int? {
        switch s {
        case .pending: return pending.value?.count
        case .approved: return approved.value?.count
        case .rejected: return rejected.value?.count
        }
    }
}

private struct AdminProposalList: View {
    let model: AdminModel
    @ObservedObject var loader: AdminLoader<[AdminProposal]>
    @State private var filter: AdminProposalFilter = .all

    var body: some View {
        AdminLoaded(loader, rows: 6) { all in
            let kinds = AdminProposalFilter.allCases.filter { f in f == .all || all.contains { $0.filter == f } }
            // Con un solo tipo no hay nada que elegir.
            if kinds.count > 2 {
                AdminChips(options: kinds.map { (key: $0, label: $0.rawValue) }, selected: filter) { filter = $0 }.guideTarget("proposals.kinds")
            }
            let shown = all.filter { filter == .all || $0.filter == filter }
            if all.isEmpty { AdminEmpty("Nada pendiente aquí") } else if shown.isEmpty { AdminEmpty("Ya no queda ninguna de este tipo") }
            ForEach(groups(shown), id: \.title) { g in
                AdminHeading("\(g.title) · \(g.items.count)")
                AdminList(g.items, id: \.id) { p in
                    NavigationLink { AdminProposalPage(model: model, loader: loader, start: p.id) } label: { AdminProposalRow(proposal: p) }.buttonStyle(.plain)
                }
            }
        }
    }

    /// Por escuela, en el orden en que vienen; las escuelas nuevas, juntas.
    private func groups(_ items: [AdminProposal]) -> [(title: String, items: [AdminProposal])] {
        var order: [String] = []
        var bySchool: [String: [AdminProposal]] = [:]
        for p in items {
            let title = p.schoolName ?? "Escuelas nuevas"
            if bySchool[title] == nil { order.append(title) }
            bySchool[title, default: []].append(p)
        }
        return order.map { (title: $0, items: bySchool[$0] ?? []) }
    }
}

private struct AdminProposalRow: View {
    let proposal: AdminProposal
    var body: some View {
        HStack(spacing: 12) {
            Group {
                if let t = proposal.thumb { LineThumb(photoUrl: t.photo, linePath: t.line, grade: t.grade, side: 64) } else {
                    AdminPlacePhoto(proposal: proposal, pin: 24).frame(width: 64, height: 64).clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
            VStack(alignment: .leading, spacing: 2) {
                Label(proposal.kind, systemImage: proposal.icon).labelStyle(AdminSmallLabel()).foregroundStyle(Cumbre.terra)
                Text(proposal.name).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink)
                if !proposal.summary.isEmpty { Text(proposal.summary).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).lineLimit(1) }
                Text(adminJoin(proposal.authorName ?? "Alguien", adminAgo(proposal.pending ? proposal.createdAt : proposal.reviewedAt)))
                    .font(.system(size: 12)).foregroundStyle(Cumbre.ink3).lineLimit(1)
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            if proposal.rejected { AdminTag("No", .bad) }
            AdminChevron()
        }
        .padding(.vertical, 10).contentShape(Rectangle())
    }
}

private struct AdminSmallLabel: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 4) { configuration.icon.font(.system(size: 11)); configuration.title.font(.system(size: 12, weight: .semibold)) }
    }
}

/// Una propuesta entera: qué cambia, cómo queda, quién la manda y, si está pendiente, qué se decide. Se pasa a la anterior y a la
/// siguiente con las flechas, y al decidir se salta a la que viene.
struct AdminProposalPage: View {
    @ObservedObject var model: AdminModel
    @ObservedObject var loader: AdminLoader<[AdminProposal]>
    @State private var current: String
    @State private var rejecting: AdminProposal?
    @State private var editing: AdminProposal?

    init(model: AdminModel, loader: AdminLoader<[AdminProposal]>, start: String) {
        self.model = model; self.loader = loader
        _current = State(initialValue: start)
    }

    private var items: [AdminProposal] { loader.value ?? [] }
    private var index: Int? { items.firstIndex { $0.id == current } }

    var body: some View {
        let proposal = index.map { items[$0] }
        AdminScreen(title: proposal?.kind ?? "Propuesta", help: "proposal") {
            if let proposal, let index {
                top(proposal, index)
                AdminProposalBody(proposal: proposal).id(proposal.id)
            } else {
                AdminEmpty("Ya está revisada")
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if let proposal, proposal.pending { bar(proposal) }
        }
        .sheet(item: $rejecting) { p in AdminRejectSheet { reason in decide(p, .reject(reason)) } }
        .fullScreenCover(item: $editing) { p in
            if let c = p.change { AdminEditApproveSheet(contribution: c) { json in editing = nil; decide(p, .approveEdited(json)) } }
        }
    }

    private func top(_ p: AdminProposal, _ i: Int) -> some View {
        HStack(spacing: 4) {
            Text(p.pending ? adminJoin("\(i + 1) de \(items.count)", p.authorName ?? "Alguien", adminAgo(p.createdAt))
                 : adminJoin(p.rejected ? "Rechazada" : "Aprobada", p.reviewer.map { "por \($0)" }, adminAgo(p.reviewedAt)))
                .font(.system(size: 13)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
            arrow("chevron.left", "Anterior", to: i - 1)
            arrow("chevron.right", "Siguiente", to: i + 1)
        }
        .padding(.leading, 4)
    }

    private func arrow(_ icon: String, _ label: String, to i: Int) -> some View {
        let there = items.indices.contains(i)
        return Button { if there { current = items[i].id } } label: {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(width: 38, height: 38)
                .background(Cumbre.paper, in: Circle()).padding(3).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!there).opacity(there ? 1 : 0.35).accessibilityLabel(label)
    }

    private func bar(_ p: AdminProposal) -> some View {
        let busy = model.working.contains(p.id)
        let editable = p.change.map { !AdminEditApprove.editableFaces(of: $0).isEmpty } ?? false
        return WeightedRow(spacing: 6) {
            AdminBarButton(label: "Rechazar", fill: Cumbre.bad.opacity(0.14), ink: Cumbre.bad) { rejecting = p }.rowWeight(1)
            if editable { AdminBarButton(label: "Editar", fill: Cumbre.paper, ink: Cumbre.ink) { editing = p }.rowWeight(1) }
            AdminBarButton(label: "Aprobar", fill: Cumbre.ok, ink: Cumbre.cardBg, busy: busy) { decide(p, .approve) }.rowWeight(1.25)
        }
        .disabled(busy).padding(5).floatingBar().guideTarget("proposal.decide")
        .padding(.horizontal, Floating.side).padding(.vertical, 8)
    }

    /// La que viene se elige antes: al decidir, esta sale de la lista.
    private func decide(_ p: AdminProposal, _ decision: AdminModel.Decision) {
        let i = items.firstIndex { $0.id == p.id } ?? 0
        let next = items.indices.contains(i + 1) ? items[i + 1].id : (i > 0 ? items[i - 1].id : nil)
        Task {
            guard await model.decide(p, decision) else { return }
            if case .reject = decision { ErrorPresenter.shared.show("Rechazada", error: false) } else { ErrorPresenter.shared.show("Aprobada", error: false) }
            if current == p.id, let next { current = next }
        }
    }
}

private struct AdminBarButton: View {
    let label: String
    let fill: Color
    let ink: Color
    var busy = false
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            ZStack {
                Text(label).font(.system(size: 14, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7).opacity(busy ? 0 : 1)
                if busy { ProgressView().tint(ink) }
            }
            .foregroundStyle(ink).padding(.horizontal, 8).frame(maxWidth: .infinity, minHeight: 44)
            .background(fill, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// Por qué se rechaza: le llega a quien la mandó.
struct AdminRejectSheet: View {
    let onConfirm: (String?) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var reason = ""
    private let common = ["La foto no se ve bien", "Ya existe", "Falta información"]

    var body: some View {
        FloatingSheet(title: "Rechazar", subtitle: "Le llega este motivo a quien la mandó.") {
            VStack(alignment: .leading, spacing: 12) {
                FlowLayoutView(spacing: 6) { ForEach(common, id: \.self) { c in ChoicePill(c, reason == c) { reason = reason == c ? "" : c } } }
                SheetField("Motivo (opcional)", text: $reason, maxLines: 5)
            }
            .padding(.top, 6)
        } footer: {
            WideButton("Rechazar", look: .danger) { dismiss(); onConfirm(reason.nilIfBlank) }
        }
    }
}
