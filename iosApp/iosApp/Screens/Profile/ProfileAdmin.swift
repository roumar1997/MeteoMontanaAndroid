import SwiftUI
import Shared

/// Lo que un admin puede ver y cambiar de otra persona: asistente, aportaciones, confianza y denuncias. Solo en el iPhone.
@MainActor
final class ProfileAdminModel: ObservableObject {
    struct Info { var assistant: Bool; var contributions: ContributorItem; var moderation: UserModerationDto? }

    /// nil = no soy admin, es mi propio perfil o no se ha podido leer.
    @Published private(set) var state: Info?
    @Published private(set) var saving = false
    @Published var failure: String?
    private(set) var uid = ""
    private let c = AppDependencies.shared.container

    /// Denuncias y avisos (y uno más si está fuera de la app), para el número del escudo.
    var alerts: Int { state?.moderation.map { Int($0.reportCount) + Int($0.warnings) + ($0.banned ? 1 : 0) } ?? 0 }

    func load(_ uid: String) async {
        self.uid = uid
        guard let me = try? await c.getMyProfile.invoke(), me.isAdmin, me.uid != uid, let enabled = try? await c.getUserAssistantAccess.invoke(uid: uid) else { return }
        let list = (try? await c.getContributors.invoke(uid: uid)) ?? []
        let none = ContributorItem(uid: uid, name: nil, approved: 0, rejected: 0, pending: 0, lastAt: nil, trusted: false)
        state = Info(assistant: enabled.boolValue, contributions: list.first ?? none, moderation: await moderation())
    }

    func refreshModeration() async { if let m = await moderation() { state?.moderation = m } }

    private func moderation() async -> UserModerationDto? { (try? await c.moderationApi.getUserModeration(uid: uid)) ?? nil }

    /// Si falla, el interruptor vuelve a su sitio y se dice.
    func setTrust(_ trusted: Bool) async {
        guard let before = state?.contributions else { return }
        state?.contributions = before.doCopy(uid: before.uid, name: before.name, approved: before.approved, rejected: before.rejected, pending: before.pending,
                                             lastAt: before.lastAt, trusted: trusted)
        do { _ = try await c.setUserTrust.invoke(uid: uid, trusted: trusted) } catch {
            state?.contributions = before
            failure = ErrorPresenter.friendly(error)
        }
    }

    func setAssistant(_ on: Bool) async {
        guard let before = state?.assistant, !saving else { return }
        state?.assistant = on
        saving = true
        defer { saving = false }
        do { state?.assistant = try await c.setUserAssistantAccess.invoke(uid: uid, enabled: on).boolValue } catch {
            state?.assistant = before
            failure = ErrorPresenter.friendly(error)
        }
    }
}

struct ProfileAdminSheet: View {
    @ObservedObject var vm: ProfileAdminModel
    let title: String
    @State private var console = false

    var body: some View {
        FloatingSheet(title: L("Administrar"), subtitle: title) {
            if let s = vm.state {
                VStack(alignment: .leading, spacing: 10) {
                    SwitchRow(L("Asistente de IA"), L(s.assistant ? "Activado para este usuario" : "Desactivado para este usuario"), s.assistant) { on in Task { await vm.setAssistant(on) } }
                        .disabled(vm.saving)
                    RowRule()
                    SwitchRow(L("De confianza"), L("Lo que proponga se publica sin revisión (llega sola con 20 aprobadas)."), s.contributions.trusted) { on in Task { await vm.setTrust(on) } }
                    SheetNote(L("Aportaciones: %@ aprobadas · %@ rechazadas · %@ pendientes", s.contributions.approved, s.contributions.rejected, s.contributions.pending))
                    if let m = s.moderation {
                        RowRule()
                        SheetAction(icon: "shield", label: L("Denuncias: %@ · Avisos: %@", m.reportCount, m.warnings), detail: m.banned ? L("Fuera de la app") : nil,
                                    tint: vm.alerts > 0 ? Cumbre.bad : Cumbre.ok) { console = true }
                    }
                    if let failure = vm.failure { Text(failure).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true) }
                    SpecialTitleAdminCard(uid: vm.uid)
                }
            }
        }
        // Entera desde el principio: a media altura no se veía el título especial.
        .presentationDetents([.large])
        // Cuelga de ESTA hoja: colgada del perfil, SwiftUI no la abría hasta cerrar esta.
        .sheet(isPresented: $console, onDismiss: { Task { await vm.refreshModeration() } }, content: { UserModerationSheet(uid: vm.uid) })
    }
}
