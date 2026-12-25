import Shared
import SwiftUI

/// Hoja de ayuda de una pantalla: de qué va, qué se puede hacer en ella y cómo avisarnos de un fallo o una idea.
/// El contenido viene del catálogo compartido: es el mismo texto que en Android.
struct HelpSheet: View {
    let topicKey: String
    @State private var suggesting = false
    @State private var hintsBack = false

    var body: some View {
        let topic = HelpCatalog.shared.byKey(key: topicKey, lang: LanguageManager.shared.effectiveCode, hidden: notOnIOS)
        FloatingSheet(title: topic?.title ?? "", subtitle: topic?.intro) {
            ForEach(Array((topic?.items ?? []).enumerated()), id: \.offset) { _, item in
                HStack(alignment: .top, spacing: 12) {
                    Image(systemName: Self.icon(item.icon)).font(.system(size: 17)).foregroundStyle(Cumbre.onSoftTerra).frame(width: 38, height: 38).background(Cumbre.softTerra, in: Circle())
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.title).font(.system(size: 15.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        Text(item.body).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                    }
                    .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.vertical, 8)
            }
            RowRule().padding(.top, 8)
            SheetAction(icon: "exclamationmark.bubble", label: L("help_sheet_v2_sugerir_algo_reportar_un_fallo")) { suggesting = true }
            SheetAction(icon: "arrow.uturn.backward", label: L("profile_show_hints"), detail: hintsBack ? L("help_sheet_v3_pistas_reactivadas_vuelve_a_cada") : nil) {
                Hints.resetAll()
                hintsBack = true
            }
        }
        .sheet(isPresented: $suggesting) { SuggestionSheet() }
    }

    /// El icono de iOS para cada nombre del catálogo.
    static func icon(_ name: String) -> String {
        switch name {
        case "filter": return "slider.horizontal.3"
        case "calendar": return "calendar"
        case "star": return "star"
        case "compare": return "arrow.left.arrow.right"
        case "map": return "map"
        case "search": return "magnifyingglass"
        case "plus": return "plus.circle"
        case "clock": return "clock"
        case "download": return "arrow.down.circle"
        case "tick": return "checkmark.circle"
        case "edit": return "pencil"
        case "wall": return "rectangle.split.3x1"
        case "book": return "book"
        case "person": return "person.2"
        case "bell": return "bell"
        case "chat": return "bubble.left"
        case "reply": return "arrowshape.turn.up.left"
        case "wifioff": return "wifi.slash"
        case "camera": return "camera"
        default: return "info.circle"
        }
    }
}
