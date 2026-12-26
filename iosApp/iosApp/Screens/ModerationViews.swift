import Shared
import SwiftUI

/// Moderación desde la UI: denunciar contenido (el servidor guarda una copia) y bloquear a alguien. `hiddenIds` oculta AL
/// INSTANTE lo denunciado para quien denuncia (Apple lo exige); el filtrado permanente lo hace el servidor.
/// Guarda claves «TIPO:id»: los ids de publicación son enteros pequeños que chocaban con los de notas y comentarios.
@MainActor
final class ModerationStore: ObservableObject {
    static let shared = ModerationStore()
    @Published private(set) var hiddenIds: Set<String> = []
    @Published private(set) var blocked: Set<String> = []

    private var api: KtorModerationApi { AppDependencies.shared.container.moderationApi }
    private var follows: FollowStore { AppDependencies.shared.container.follows }
    /// La lista vive en la parte común: los chats también la usan.
    private var people: BlockedPeople { AppDependencies.shared.container.blockedPeople }

    /// Los de la cuenta con la que se está, también antes de volver a preguntar al servidor.
    var blockedNow: Set<String> { people.current.uids }

    func loadBlocked() async {
        try? await people.refresh()
        blocked = people.current.uids
    }

    /// Si ha llegado al servidor. Sigue aunque se cierre la hoja, y lo denunciado solo se esconde cuando ha llegado.
    func report(targetType: String, targetId: String, reason: String, details: String? = nil, alsoBlockUid: String? = nil) async -> Bool {
        await Task {
            do {
                try await api.report(targetType: targetType, targetId: targetId, reason: reason, details: details)
                if let uid = alsoBlockUid { try await people.block(uid: uid); follows.blocked(uid: uid); blocked.insert(uid) }
                hiddenIds.insert("\(targetType):\(targetId)")
                return true
            } catch { return false }
        }.value
    }

    func block(_ uid: String) async {
        let done: Bool? = await reporting(L("error_unknown")) { try await people.block(uid: uid); return true }
        if done == true { follows.blocked(uid: uid); blocked.insert(uid) }
    }

    func unblock(_ uid: String) async {
        let done: Bool? = await reporting(L("error_unknown")) { try await people.unblock(uid: uid); return true }
        if done == true { blocked.remove(uid) }
    }
}

/// Denunciar: qué pasa, algún detalle si se quiere y, de paso, bloquear a quien lo puso. Solo dice «Gracias por avisar»
/// cuando la denuncia ha llegado. Gemela de `ReportDialog.kt`.
struct ReportSheet: View {
    private enum Step { case writing, sending, sent, failed }

    let title: String
    /// Nombre del autor (para bloquearle); nil = sin esa opción.
    var authorLabel: String?
    /// Devuelve si ha llegado al servidor.
    let onReport: (_ reason: String, _ alsoBlock: Bool, _ details: String?) async -> Bool
    @Environment(\.dismiss) private var dismiss
    @State private var reason: String?
    @State private var details = ""
    @State private var alsoBlock = false
    @State private var step = Step.writing

    /// El código lo entiende el servidor.
    private static let reasons = [
        ("SPAM", "report_reason_spam"), ("OFFENSIVE", "report_reason_offensive"), ("HARASSMENT", "report_reason_harassment"),
        ("INAPPROPRIATE_PHOTO", "report_reason_photo"), ("OFFENSIVE_NAME", "report_reason_name"), ("FALSE_INFO", "report_reason_false_info"),
        ("OTHER", "report_reason_other")
    ]

    var body: some View {
        if step == .sent {
            FloatingSheet(title: L("report_sent_title")) { SheetNote(L("report_sent_body")) } footer: { WideButton(L("report_ok")) { dismiss() } }
        } else {
            form
        }
    }

    private var form: some View {
        FloatingSheet(title: title, subtitle: L("report_why")) {
            FlowLayoutView(spacing: 6) {
                ForEach(Self.reasons, id: \.0) { code, label in ChoicePill(L(label), reason == code) { reason = code } }
            }
            .padding(.vertical, 6)
            SheetField(text: $details, hint: L("report_details_hint"), maxLines: 5, leading: { EmptyView() }, trailing: { EmptyView() })
                .onChange(of: details) { _, v in if v.count > 500 { details = String(v.prefix(500)) } }
            if let authorLabel {
                SheetToggle(icon: "person.badge.minus", label: L("report_dialog_also_block", authorLabel), on: alsoBlock) { alsoBlock.toggle() }
            }
            SheetNote(L("report_dialog_un_admin_lo_revisara")).padding(.top, 8)
        } footer: {
            VStack(alignment: .leading, spacing: 8) {
                if step == .failed { Text(L("report_failed")).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true) }
                WideButton(L(step == .sending ? "pr_sending" : "report_send"), enabled: reason != nil && step != .sending) { send() }
            }
        }
    }

    private func send() {
        guard let reason else { return }
        step = .sending
        let text = details.trimmingCharacters(in: .whitespacesAndNewlines)
        Task { step = await onReport(reason, alsoBlock, text.isEmpty ? nil : text) ? .sent : .failed }
    }
}
