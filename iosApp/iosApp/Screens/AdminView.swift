import SwiftUI
import Shared
import CoreLocation

// Panel de admin — cola de propuestas de escuela y contribuciones de mejora
// pendientes, con aprobar / rechazar (con motivo). Espejo parcial de
// AdminScreen.kt: el mini-mapa y "VER EN MAPA" llegarán con el bridge de MapLibre.
// Solo accesible si el perfil es admin.

@MainActor
final class AdminViewModel: ObservableObject {
    @Published var submissions: [Submission] = []
    @Published var contributions: [Contribution] = []
    @Published var loading = true
    @Published var working: Set<String> = []   // ids en curso (evita doble tap)
    @Published var stats: AdminStats?
    @Published var logs: [AdminLog] = []
    @Published var pushResult: String?
    @Published var pushBusy = false
    @Published var suggestions: [AdminSuggestionRow]?

    private let c = AppDependencies.shared.container
    private let getSubs = AppDependencies.shared.container.getPendingSubmissions
    private let getContribs = AppDependencies.shared.container.getPendingContributions
    private let approveSub = AppDependencies.shared.container.approveSubmission
    private let rejectSub = AppDependencies.shared.container.rejectSubmission
    private let approveContrib = AppDependencies.shared.container.approveContribution
    private let rejectContrib = AppDependencies.shared.container.rejectContribution

    func load() async {
        loading = true
        submissions = (await reporting(L("error_unknown")) { try await getSubs.invoke(status: nil) }) ?? []
        contributions = (await reporting(L("error_unknown")) { try await getContribs.invoke(status: nil) }) ?? []
        loading = false
    }

    @Published var allSchools: [School] = []

    func loadStats() async { stats = try? await c.getAdminStats.invoke() }
    func loadLogs() async { logs = (await reporting(L("error_unknown")) { try await c.getAdminLogs.invoke(limit: 100) }) ?? [] }
    func loadSchools() async {
        allSchools = (await reporting(L("error_unknown")) { try await c.getSchools.invoke(region: nil, style: nil, rockType: nil,
                                                      lat: nil, lon: nil, radioKm: nil) }) ?? []
    }

    func loadSuggestions() async {
        suggestions = (await reporting(L("error_unknown")) { try await c.getAdminSuggestions.invoke() }) ?? []
    }

    func respondToSuggestion(_ id: String, resolved: Bool?, reply: String?) {
        let resolvedK = resolved.map { KotlinBoolean(bool: $0) }
        Task {
            let answer = await reporting(L("error_unknown"), { [c] in try await c.respondToSuggestion.invoke(id: id, resolved: resolvedK, reply: reply) })
            if let answer, let updated = answer {
                suggestions = suggestions?.map { $0.id == id ? updated : $0 }
            }
        }
    }

    func sendPush(targetUid: String?, title: String, body: String) {
        pushBusy = true; pushResult = nil
        Task {
            if let r = try? await c.sendPush.invoke(targetUid: targetUid, title: title, body: body) {
                pushResult = "Enviado a \(r.sent)/\(r.recipients)"
            } else { pushResult = "Error al enviar" }
            pushBusy = false
        }
    }

    /// Envía el mismo aviso a varias personas elegidas (una llamada por persona).
    func sendPushMany(targetUids: [String], title: String, body: String) {
        pushBusy = true; pushResult = nil
        Task {
            var sent = 0
            for uid in targetUids {
                if let r = try? await c.sendPush.invoke(targetUid: uid, title: title, body: body) { sent += Int(r.sent) }
            }
            pushResult = "Enviado a \(sent) de \(targetUids.count) personas"
            pushBusy = false
        }
    }

    func reviewSubmission(_ id: String, approve: Bool, reason: String?) {
        review(id, { [approveSub, rejectSub] in
            if approve { _ = try await approveSub.invoke(id: id) } else { _ = try await rejectSub.invoke(id: id, reason: reason) }
        }, done: { [weak self] in self?.submissions.removeAll { $0.id == id } })
    }

    /// "EDITAR Y APROBAR": aprueba con el bloquesJson retocado por el admin.
    func approveContributionEdited(_ id: String, editedBloquesJson: String) {
        review(id, { [approveContrib] in _ = try await approveContrib.invoke(id: id, editedBloquesJson: editedBloquesJson) },
               done: { [weak self] in self?.contributions.removeAll { $0.id == id } })
    }

    func reviewContribution(_ id: String, approve: Bool, reason: String?) {
        review(id, { [approveContrib, rejectContrib] in
            if approve { _ = try await approveContrib.invoke(id: id, editedBloquesJson: nil) } else { _ = try await rejectContrib.invoke(id: id, reason: reason) }
        }, done: { [weak self] in self?.contributions.removeAll { $0.id == id } })
    }

    /// Solo se quita de la lista lo que el servidor ha confirmado: si falla, la propuesta sigue pendiente y se dice.
    private func review(_ id: String, _ work: @escaping () async throws -> Void, done: @escaping () -> Void) {
        working.insert(id)
        Task {
            do { try await work(); done() } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
            working.remove(id)
        }
    }
}

private enum ContribFilter: String, CaseIterable {
    case todas = "TODAS", piedras = "PIEDRAS", sectores = "SECTORES"
    case parkings = "PARKINGS", mover = "MOVER"
    func matches(_ t: String) -> Bool {
        switch self {
        case .todas: return true
        case .piedras: return t.uppercased() == "BOULDER"
        case .sectores: return t.uppercased() == "SECTOR"
        case .parkings: return t.uppercased() == "PARKING"
        case .mover: return t.uppercased() == "POSITION_CORRECTION"
        }
    }
}

struct AdminView: View {
    /// Si viene true (desde el push de una denuncia) abre en la pestaña DENUNCIAS.
    var openDenuncias: Bool = false
    @StateObject private var vm = AdminViewModel()
    @State private var rejecting: RejectTarget?
    @State private var filter: ContribFilter = .todas

    private var filteredContributions: [Contribution] {
        vm.contributions.filter { filter.matches($0.type) }
    }
    private var groupedBySchool: [(school: String, items: [Contribution])] {
        let groups = Dictionary(grouping: filteredContributions, by: { $0.schoolName })
        return groups.keys.sorted().map { (school: $0, items: groups[$0] ?? []) }
    }

    /// La sección abierta (nil = la portada). Se EMPUJA en la pila de navegación: el «atrás» de arriba a la izquierda
    /// vuelve a la portada, y desde la portada al perfil (Álvaro, 2026-10-18: «hay dos atrás»).
    @State private var tab: AdminTab? = nil
    /// Para abrir la sección del push UNA sola vez (onAppear se repite al volver de una sección).
    @State private var openedFromPush = false

    var body: some View {
        AdminHome(vm: vm, openTab: { tab = $0 })
            .background(Cumbre.bg.ignoresSafeArea())
            .navigationTitle("Admin")
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(item: $tab) { t in
                section(t)
                    .background(Cumbre.bg.ignoresSafeArea())
                    .navigationTitle(t.title)
                    .navigationBarTitleDisplayMode(.inline)
                    .task {
                        if t == .stats, vm.stats == nil { await vm.loadStats() }
                        if t == .actividad, vm.logs.isEmpty { await vm.loadLogs() }
                        if t == .gestionar, vm.allSchools.isEmpty { await vm.loadSchools() }
                        if t == .sugerencias { await vm.loadSuggestions() }
                    }
            }
            .onAppear {
                if openDenuncias && !openedFromPush { openedFromPush = true; tab = .denuncias }
            }
            .task { await vm.load(); await vm.loadSuggestions() }
            .sheet(item: $rejecting) { target in
                RejectReasonSheet { reason in
                    if target.isSubmission { vm.reviewSubmission(target.id, approve: false, reason: reason) }
                    else { vm.reviewContribution(target.id, approve: false, reason: reason) }
                }
            }
    }

    @ViewBuilder private func section(_ t: AdminTab) -> some View {
        switch t {
            case .propuestas: propuestasContent
            case .denuncias: AdminReportsTab()
            case .gestionar: GestionarTab(vm: vm)
            case .stats: AdminStatsTab(stats: vm.stats, onGoToTab: { tab = $0 })
            case .actividad: AdminLogsTab(logs: vm.logs)
            case .sugerencias: AdminSuggestionsTab(
                rows: vm.suggestions,
                onRespond: { id, resolved, reply in vm.respondToSuggestion(id, resolved: resolved, reply: reply) })
            case .push: AdminPushTab(vm: vm)
            case .historial: AdminHistoryTab()
            case .aportaciones: AdminContributorsTab()
            case .salud: AdminHealthTab()
        }
    }

    private var propuestasContent: some View {
        Group {
            if vm.loading {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if vm.submissions.isEmpty && vm.contributions.isEmpty {
                AdminEmptyState(symbol: "checkmark.seal", text: "Nada pendiente de revisar.")
                    .frame(maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 0, pinnedViews: [.sectionHeaders]) {
                        if !vm.submissions.isEmpty {
                            Section {
                                ForEach(vm.submissions, id: \.id) { s in
                                    SubmissionAdminCard(
                                        submission: s,
                                        busy: vm.working.contains(s.id),
                                        onApprove: { vm.reviewSubmission(s.id, approve: true, reason: nil) },
                                        onReject: { rejecting = RejectTarget(id: s.id, isSubmission: true) }
                                    )
                                    .proposalCard()
                                }
                            } header: { sectionHeader("ESCUELAS NUEVAS · \(vm.submissions.count)") }
                        }
                        if !vm.contributions.isEmpty {
                            Section {
                                // Chips de filtro por tipo.
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 6) {
                                        ForEach(ContribFilter.allCases, id: \.self) { f in
                                            let on = filter == f
                                            Button { filter = f } label: {
                                                Text(f.rawValue.sentenceCased).font(.system(size: 12.5, weight: .semibold))
                                                    .foregroundStyle(on ? .white : Cumbre.ink2)
                                                    .padding(.horizontal, 12).padding(.vertical, 7)
                                                    .background(on ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
                                                    .overlay(Capsule().stroke(on ? Color.clear : Cumbre.rule, lineWidth: 1))
                                            }.buttonStyle(.plain)
                                        }
                                    }.padding(.horizontal, 16).padding(.vertical, 8)
                                }
                                ForEach(groupedBySchool, id: \.school) { group in
                                    Text("\(group.school.uppercased()) · \(group.items.count)")
                                        .font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.terra)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(.horizontal, 16).padding(.top, 14).padding(.bottom, 2)
                                    ForEach(group.items, id: \.id) { c in
                                        ContributionAdminCard(
                                            contribution: c,
                                            busy: vm.working.contains(c.id),
                                            onApprove: { vm.reviewContribution(c.id, approve: true, reason: nil) },
                                            onReject: { rejecting = RejectTarget(id: c.id, isSubmission: false) },
                                            onApproveEdited: { edited in vm.approveContributionEdited(c.id, editedBloquesJson: edited) }
                                        )
                                        .proposalCard()
                                    }
                                }
                            } header: { sectionHeader("MEJORAS · \(filteredContributions.count)") }
                        }
                    }
                }
            }
        }
    }

    private func sectionHeader(_ t: String) -> some View {
        Text(t).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink3)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16).padding(.vertical, 8)
            .background(Cumbre.bg)
    }
}

private struct RejectTarget: Identifiable { let id: String; let isSubmission: Bool }

extension View {
    /// Una propuesta como tarjeta redondeada con aire alrededor (en vez de filas pegadas con una línea).
    func proposalCard() -> some View {
        self
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .padding(.horizontal, 12).padding(.vertical, 6)
    }
}
