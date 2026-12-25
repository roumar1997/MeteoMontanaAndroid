import SwiftUI
import Shared

/// La cabecera de una escuela: arriba su nombre entero, con el chat y «Estoy aquí»; debajo, todo lo que se puede hacer con ella, a la
/// vista. Gemela de `SchoolHeader.kt`.
struct SchoolDetailHeader: View {
    let school: School
    @ObservedObject var vm: SchoolDetailViewModel
    @ObservedObject var presence: PlacePresenceModel
    @ObservedObject var finder: SchoolPhotoFinder
    let hasApproaches: Bool
    let onBack: () -> Void
    let onChat: () -> Void
    let onHelp: () -> Void
    let onSheet: (SchoolSheet) -> Void

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), action: onBack).frame(width: 40)
                Text(school.name.trimmingCharacters(in: .whitespaces)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
                    .lineLimit(2).fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 4).padding(.trailing, 6)
                    .accessibilityAddTraits(.isHeader)
                if hasApproaches { FloatingHeaderIcon(icon: "figure.walk", label: L("fl_menu_approaches")) { onSheet(.approaches) }.frame(width: 40) }
                FloatingHeaderIcon(icon: "bubble.left.and.bubble.right", label: L("fl_menu_chat"), action: onChat).frame(width: 44)
                FloatingHeaderIcon(icon: presence.here ? "mappin.circle.fill" : "mappin", label: L(presence.here ? "fl_menu_leave" : "fl_menu_here"),
                                   tint: presence.here ? Cumbre.terra : Cumbre.ink2) { presence.tap() }.frame(width: 40)
            }
            Rectangle().fill(Cumbre.rule).frame(height: 1).padding(.horizontal, 10)
            actions
        }
        .padding(.leading, 3).padding(.trailing, 5)
        .floatingBar(radius: Floating.headerRadius)
    }

    private var actions: some View {
        HStack(spacing: 0) {
            FloatingHeaderIcon(icon: vm.isFavorite ? "star.fill" : "star", label: L(vm.isFavorite ? "fl_unfavorite" : "fl_favorite"),
                               tint: vm.isFavorite ? Cumbre.terra : Cumbre.ink2) { vm.toggleFavorite(schoolId: school.id) }
            offline
            FloatingHeaderIcon(icon: "arrow.triangle.turn.up.right.diamond", label: L("fl_menu_directions")) { openDirections(lat: school.lat, lon: school.lon) }
            Button { onSheet(.processionary) } label: {
                ProcessionaryIcon(tint: vm.processionaryAlertActive ? Cumbre.bad : Cumbre.ink2).frame(width: 25, height: 25)
                    .frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L(vm.processionaryAlertActive ? "fl_menu_caterpillar_alert" : "fl_menu_caterpillar"))
            FloatingHeaderIcon(icon: "magnifyingglass", label: L("fl_search")) { onSheet(.search) }
            SchoolPhotoButton(finder: finder, school: school).frame(maxWidth: .infinity)
            FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("fl_menu_share")) { onSheet(.share) }
            FloatingHeaderIcon(icon: "questionmark.circle", label: L("fl_help"), action: onHelp).accessibilityIdentifier("detail_help")
        }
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
