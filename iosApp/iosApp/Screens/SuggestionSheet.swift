import Shared
import SwiftUI

/// Una idea o un fallo, escrito con tus palabras. Si no se puede enviar, lo escrito sigue ahí.
struct SuggestionSheet: View {
    private enum Phase { case writing, sending, sent, failed }
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var phase = Phase.writing

    var body: some View {
        FloatingSheet(title: L("help_sheet_v2_sugerir_algo_o_reportar_un")) {
            if phase == .sent { SheetNote(L("help_sheet_gracias_lo_hemos_recibido")) } else {
                SheetNote(L("help_sheet_v2_cuentanos_que_te_gustaria_que"))
                SheetField(L("help_sheet_escribe_aqui"), text: $text, maxLines: 8).padding(.vertical, 8)
                if phase == .failed { Text(L("help_sheet_v2_no_se_pudo_enviar_intentalo")).font(.system(size: 14)).foregroundStyle(Cumbre.bad) }
            }
        } footer: {
            if phase == .sent { WideButton(L("common_close")) { dismiss() } } else {
                WideButton(L("help_sheet_v2_enviar"), enabled: text.nilIfBlank != nil && phase != .sending) { Task { await send() } }
            }
        }
    }

    private func send() async {
        phase = .sending
        do {
            _ = try await AppDependencies.shared.container.submitSuggestion.invoke(
                message: text.trimmingCharacters(in: .whitespacesAndNewlines), platform: "IOS",
                appVersion: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String)
            phase = .sent
        } catch { phase = .failed }
    }
}
