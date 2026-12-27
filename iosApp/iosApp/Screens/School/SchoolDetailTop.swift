import SwiftUI
import Shared

/// La cabecera de una escuela, en una sola fila para dejar sitio al mapa (Álvaro, 2026-12-27): su nombre y lo imprescindible. El resto, en
/// `SchoolMoreSheet`. Gemela de `SchoolHeader.kt`.
struct SchoolDetailHeader: View {
    let school: School
    @ObservedObject var vm: SchoolDetailViewModel
    @ObservedObject var finder: SchoolPhotoFinder
    let onBack: () -> Void
    let onSheet: (SchoolSheet) -> Void
    private let cell: CGFloat = 36
    /// Con el nombre entero los iconos se apartan un momento.
    @State private var whole = false

    var body: some View {
        HStack(spacing: 0) {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), action: onBack).frame(width: 40)
            name
            if !whole { icons }
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(.leading, 3).padding(.trailing, 5)
        .floatingBar(radius: Floating.headerRadius)
        .task(id: whole) {
            guard whole, (try? await Task.sleep(for: .seconds(5))) != nil else { return }
            whole = false
        }
    }

    /// Se encoge, baja a dos líneas y, si aun así no cabe, se corta; al tocarlo sale entero.
    private var name: some View {
        let text = school.name.trimmingCharacters(in: .whitespaces)
        return Button { whole.toggle() } label: {
            // Una sola palabra no se parte en dos líneas.
            Text(text).font(Cumbre.serif(whole ? 22 : 19, .bold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                .lineLimit(text.contains(" ") ? 2 : 1).minimumScaleFactor(whole ? 0.6 : 0.7)
                .frame(maxWidth: .infinity, minHeight: 48, maxHeight: 56, alignment: .leading).padding(.trailing, 4).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityAddTraits(.isHeader)
    }

    @ViewBuilder private var icons: some View {
        if vm.processionaryAlertActive { caterpillar.frame(width: cell) }
        SchoolPhotoButton(finder: finder, school: school).frame(width: cell)
        FloatingHeaderIcon(icon: "arrow.triangle.turn.up.right.diamond", label: L("fl_menu_directions")) { openDirections(lat: school.lat, lon: school.lon) }
            .frame(width: cell)
        offline.frame(width: cell)
        FloatingHeaderIcon(icon: vm.isFavorite ? "star.fill" : "star", label: L(vm.isFavorite ? "fl_unfavorite" : "fl_favorite"),
                           tint: vm.isFavorite ? Cumbre.terra : Cumbre.ink2) { vm.toggleFavorite(schoolId: school.id) }
            .frame(width: cell)
        FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("fl_menu_share")) { onSheet(.share) }.frame(width: cell)
    }

    /// La oruga con su «!»: hay aviso de procesionaria. Al tocarla, qué es y qué hacer.
    private var caterpillar: some View {
        Button { onSheet(.processionary) } label: {
            ProcessionaryIcon(tint: Cumbre.bad).frame(width: 23, height: 23)
                .overlay {
                    Text("!").font(.system(size: 11, weight: .bold)).foregroundStyle(.white).frame(width: 15, height: 15)
                        .background(Cumbre.bad, in: Circle()).offset(x: 10, y: -10)
                }
                .frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(L("fl_menu_caterpillar_alert")).accessibilityIdentifier("detail_caterpillar")
    }

    /// Flecha = sin guardar; aro = guardándose; ✓ relleno = guardada con sus fotos, y ✓ hueco si le faltan.
    @ViewBuilder private var offline: some View {
        if let progress = vm.photoProgress {
            ringButton(label: "\(L("esc_saving")) \(Int(progress * 100)) %") { onSheet(.offline) } ring: {
                Circle().stroke(Cumbre.rule, lineWidth: 2.5)
                    .overlay { Circle().trim(from: 0, to: min(max(progress, 0.03), 1)).stroke(Cumbre.terra, style: StrokeStyle(lineWidth: 2.5, lineCap: .round)).rotationEffect(.degrees(-90)) }
            }
        } else if vm.savingOffline {
            ringButton(label: L("esc_saving")) {} ring: { ProgressView().tint(Cumbre.terra) }
        } else if vm.isSaved {
            FloatingHeaderIcon(icon: vm.missingPhotos == 0 ? "checkmark.circle.fill" : "checkmark.circle", label: L("fl_menu_saved"), tint: Cumbre.terra) { onSheet(.offline) }
        } else {
            FloatingHeaderIcon(icon: "arrow.down.to.line", label: L("fl_menu_save")) { Task { await vm.saveOffline(school: school) } }
        }
    }

    private func ringButton<Ring: View>(label: String, action: @escaping () -> Void, @ViewBuilder ring: () -> Ring) -> some View {
        Button(action: action) {
            ring().frame(width: 21, height: 21).frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
    }
}

/// Lo que no cabe en la cabecera. Relleno mientras se esté marcado como que se está allí.
struct SchoolMoreButton: View {
    @ObservedObject var presence: PlacePresenceModel
    let action: () -> Void
    var body: some View {
        FloatingRoundButton(icon: "ellipsis", label: L("fl_menu"), active: presence.here, action: action)
            .accessibilityIdentifier("detail_more")
    }
}

/// Chat, buscar, procesionaria, caminos y ayuda.
struct SchoolMoreSheet: View {
    let school: School
    let alert: Bool
    let hasApproaches: Bool
    let onChat: () -> Void
    let onHelp: () -> Void
    let onSheet: (SchoolSheet) -> Void
    var body: some View {
        FloatingSheet(title: school.name) {
            SheetAction(icon: "bubble.left.and.bubble.right", label: L("fl_menu_chat"), action: onChat)
            SheetAction(icon: "magnifyingglass", label: L("fl_search")) { onSheet(.search) }
            SheetAction(icon: "ladybug", label: L(alert ? "fl_menu_caterpillar_alert" : "fl_menu_caterpillar"), tint: alert ? Cumbre.bad : Cumbre.terra) { onSheet(.processionary) }
            if hasApproaches { SheetAction(icon: "figure.walk", label: L("fl_menu_approaches")) { onSheet(.approaches) } }
            SheetAction(icon: "questionmark.circle", label: L("fl_help"), action: onHelp).accessibilityIdentifier("detail_help")
        }
    }
}

enum SchoolTab: String, CaseIterable {
    case map, blocks, weather, notes

    /// Clave de la guía de esta pestaña (`GuideCatalog`).
    var guideKey: String { "detail_\(rawValue)" }

    var label: String {
        switch self {
        case .map: return L("fl_tab_map")
        case .blocks: return L("fl_tab_guide")
        case .weather: return L("fl_tab_weather")
        case .notes: return L("fl_tab_notes")
        }
    }
}

/// Lo que se ve es de otro momento: sin conexión, o porque el servidor del tiempo no contesta.
struct SchoolStaleBanner: View {
    @ObservedObject var vm: SchoolDetailViewModel
    let onRetry: () -> Void
    var body: some View {
        if vm.offlineForecast {
            HStack(spacing: 8) {
                Text(vm.offlineSince.map { L("school_detail_screen_v2_datos_del_1_s", Self.stamp($0)) } ?? L("network_banner_v2_sin_conexion_usando_datos_guardados"))
                    .font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                .frame(maxWidth: .infinity, alignment: .leading)
                Button(action: onRetry) {
                    Text(L("common_retry")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.terra).frame(minHeight: 40).padding(.horizontal, 6)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 14).padding(.vertical, 6)
            .background(Cumbre.bad.opacity(0.1)).floatingCard()
        }
    }

    private static func stamp(_ millis: Int64) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: LanguageManager.shared.effectiveCode)
        f.dateFormat = "d MMM HH:mm"
        return f.string(from: Date(timeIntervalSince1970: Double(millis) / 1000))
    }
}
