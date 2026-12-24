import SwiftUI
import Shared

/// La cabecera de una escuela: volver, nombre, favorita, buscar, foto y el resto en el menú. Gemela de `SchoolDetailTop.kt`.
struct SchoolDetailHeader: View {
    let school: School
    @ObservedObject var vm: SchoolDetailViewModel
    @ObservedObject var finder: SchoolPhotoFinder
    let onBack: () -> Void
    let onSheet: (SchoolSheet) -> Void

    var body: some View {
        FloatingHeader {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), action: onBack).frame(width: 40)
            Text(school.name.trimmingCharacters(in: .whitespaces)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
                .lineLimit(1).minimumScaleFactor(0.6).frame(maxWidth: .infinity, alignment: .leading).padding(.trailing, 6)
                .accessibilityAddTraits(.isHeader)
            FloatingHeaderIcon(icon: vm.isFavorite ? "star.fill" : "star", label: L(vm.isFavorite ? "fl_unfavorite" : "fl_favorite"),
                               tint: vm.isFavorite ? Cumbre.terra : Cumbre.ink) { vm.toggleFavorite(schoolId: school.id) }.frame(width: 38)
            FloatingHeaderIcon(icon: "magnifyingglass", label: L("fl_search")) { onSheet(.search) }.frame(width: 38)
            SchoolPhotoButton(finder: finder, school: school)
            FloatingHeaderIcon(icon: "ellipsis", label: L("fl_menu")) { onSheet(.menu) }.frame(width: 38).accessibilityIdentifier("detail_menu")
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
                VStack(alignment: .leading, spacing: 1) {
                    Text(L("school_detail_screen_sin_conexion")).font(Cumbre.mono(11, .bold)).foregroundStyle(Cumbre.bad)
                    if let since = vm.offlineSince {
                        Text(L("school_detail_screen_v2_datos_del_1_s", Self.stamp(since))).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                    }
                }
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
