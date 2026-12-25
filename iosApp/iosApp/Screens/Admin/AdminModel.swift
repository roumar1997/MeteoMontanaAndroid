import Shared
import SwiftUI

/// Lo que comparten la portada del panel y sus colas: propuestas, denuncias, sugerencias, rocódromos y los números.
@MainActor
final class AdminModel: ObservableObject {
    let pending = AdminLoader { try await AdminModel.proposals("PENDING") }
    let approved = AdminLoader { try await AdminModel.proposals("APPROVED") }
    let rejected = AdminLoader { try await AdminModel.proposals("REJECTED") }
    let reports = AdminLoader { try await AdminReport.pending() }
    let suggestions = AdminLoader<[AdminSuggestionRow]> { try await AppDependencies.shared.container.getAdminSuggestions.invoke() }
    let gyms = AdminLoader<[GymReport]> { try await AppDependencies.shared.container.gyms.listPendingGymReports.execute() }
    let stats = AdminLoader<AdminStats> { try await AppDependencies.shared.container.getAdminStats.invoke() }
    let health = AdminLoader<AdminHealth> { try await AppDependencies.shared.container.getAdminHealth.invoke() }

    /// Los ids que se están decidiendo: no se puede tocar dos veces.
    @Published private(set) var working: Set<String> = []

    func loadHome() async {
        async let a: Void = pending.load()
        async let b: Void = reports.load()
        async let c: Void = suggestions.load()
        async let d: Void = loadGyms()
        async let e: Void = stats.load()
        async let f: Void = health.load()
        async let g: Void = AdminPeople.shared.load()
        _ = await (a, b, c, d, e, f, g)
    }

    private func loadGyms() async { if FeatureFlagsModel.shared.flags.isGymsEnabled { await gyms.load() } }

    func loader(_ status: AdminProposalStatus) -> AdminLoader<[AdminProposal]> {
        switch status {
        case .pending: return pending
        case .approved: return approved
        case .rejected: return rejected
        }
    }

    /// Las pendientes, por escuela y con las escuelas nuevas delante; las ya revisadas, la última primero.
    private static func proposals(_ status: String) async throws -> [AdminProposal] {
        let c = AppDependencies.shared.container
        let asked = status == "PENDING" ? nil : status
        let schools = try await c.getPendingSubmissions.invoke(status: asked).map { AdminProposal($0) }
        let changes = try await c.getPendingContributions.invoke(status: asked).map { AdminProposal($0) }
        guard asked == nil else { return (schools + changes).sorted { ($0.reviewedAt ?? "") > ($1.reviewedAt ?? "") } }
        return schools + changes.sorted { ($0.schoolName ?? "", $0.createdAt ?? "") < ($1.schoolName ?? "", $1.createdAt ?? "") }
    }

    enum Decision { case approve, approveEdited(String), reject(String?) }

    /// Solo sale de la lista lo que el servidor ha confirmado: si falla, sigue pendiente y se dice.
    func decide(_ p: AdminProposal, _ decision: Decision) async -> Bool {
        guard !working.contains(p.id) else { return false }
        working.insert(p.id)
        defer { working.remove(p.id) }
        let c = AppDependencies.shared.container
        let done = await adminDo {
            switch (p.source, decision) {
            case (.school(let s), .reject(let reason)): _ = try await c.rejectSubmission.invoke(id: s.id, reason: reason)
            case (.school(let s), _): _ = try await c.approveSubmission.invoke(id: s.id)
            case (.change(let x), .reject(let reason)): _ = try await c.rejectContribution.invoke(id: x.id, reason: reason)
            case (.change(let x), .approve): _ = try await c.approveContribution.invoke(id: x.id, editedBloquesJson: nil)
            case (.change(let x), .approveEdited(let json)): _ = try await c.approveContribution.invoke(id: x.id, editedBloquesJson: json)
            }
        }
        if done { pending.set((pending.value ?? []).filter { $0.id != p.id }) }
        return done
    }

    /// Contesta o da por atendida una sugerencia; false = no ha llegado (y se ha dicho).
    func answer(_ id: String, resolved: Bool?, reply: String?) async -> Bool {
        let answer = await adminTry {
            try await AppDependencies.shared.container.respondToSuggestion.invoke(id: id, resolved: resolved.map { KotlinBoolean(bool: $0) }, reply: reply)
        }
        guard let answer else { return false }
        if let updated = answer { suggestions.set((suggestions.value ?? []).map { $0.id == id ? updated : $0 }) }
        return true
    }

    func resolveGym(_ report: GymReport, apply: Bool) async {
        let key = "gym-\(report.id)"
        guard !working.contains(key) else { return }
        working.insert(key)
        defer { working.remove(key) }
        let c = AppDependencies.shared.container.gyms
        let done = await adminDo {
            if apply { _ = try await c.applyGymReport.execute(id: report.id) } else { _ = try await c.rejectGymReport.execute(id: report.id) }
        }
        if done { gyms.set((gyms.value ?? []).filter { $0.id != report.id }) }
    }
}

enum AdminProposalStatus: CaseIterable {
    case pending, approved, rejected
    var label: String {
        switch self {
        case .pending: return "Pendientes"
        case .approved: return "Aprobadas"
        case .rejected: return "Rechazadas"
        }
    }
}
