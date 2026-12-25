import SwiftUI
import CoreLocation
import Shared

/// La hoja abierta en la ficha de una escuela. Una sola a la vez: pasar de una a otra es cambiar este valor.
enum SchoolSheet: Identifiable {
    case menu, grade, layers, aspect, people, approaches, search, help, processionary, restrictions, propose, share
    case place(Block), stone(Block, line: String?), editLines(Block, line: String?, photos: [StoneShot] = []), assignSector(Block), manage(Block), delete(Block)
    case placeDetails(SchoolPlacing.Kind, CLLocationCoordinate2D), stonePhoto, stonePhotos, stoneForm, schoolName, schoolStyle, sent(queued: Bool, stone: Bool)
    case same(CLLocationCoordinate2D, [Block]), fix(Block), fixSchool, placeName(Block)
    case day(DayForecast), offlinePhotos(OfertaFotosOffline)

    var id: String {
        switch self {
        case .menu: return "menu"
        case .grade: return "grade"
        case .layers: return "layers"
        case .aspect: return "aspect"
        case .people: return "people"
        case .approaches: return "approaches"
        case .search: return "search"
        case .help: return "help"
        case .processionary: return "processionary"
        case .restrictions: return "restrictions"
        case .propose: return "propose"
        case .share: return "share"
        case .place(let b): return "place-\(b.id)"
        case .stone(let b, _): return "stone-\(b.id)"
        case .editLines(let b, _, _): return "lines-\(b.id)"
        case .assignSector(let b): return "sector-\(b.id)"
        case .manage(let b): return "manage-\(b.id)"
        case .delete(let b): return "delete-\(b.id)"
        case .placeDetails: return "placeDetails"
        case .stonePhoto: return "stonePhoto"
        case .stonePhotos: return "stonePhotos"
        case .stoneForm: return "stoneForm"
        case .same: return "same"
        case .fix(let b): return "fix-\(b.id)"
        case .fixSchool: return "fixSchool"
        case .placeName(let b): return "placeName-\(b.id)"
        case .schoolName: return "schoolName"
        case .schoolStyle: return "schoolStyle"
        case .sent: return "sent"
        case .offlinePhotos: return "offlinePhotos"
        case .day(let d): return "day-\(d.date)"
        }
    }
}

/// Todo lo que se puede hacer con la escuela y no está a la vista.
struct SchoolMenuSheet: View {
    let school: School
    @ObservedObject var vm: SchoolDetailViewModel
    @ObservedObject var presence: PlacePresenceModel
    let approaches: Int
    let onChat: () -> Void
    let onSheet: (SchoolSheet?) -> Void
    let onHelp: () -> Void

    var body: some View {
        FloatingSheet(title: school.name) {
            SheetAction(icon: "bubble.left.and.bubble.right", label: L("fl_menu_chat")) { onSheet(nil); onChat() }
            SheetAction(icon: "mappin", label: L(presence.here ? "fl_menu_leave" : "fl_menu_here"),
                        detail: presence.people.isEmpty ? nil : L("fl_here_now", presence.people.count)) { onSheet(nil); presence.tap() }
            SheetAction(icon: "arrow.triangle.turn.up.right.diamond", label: L("fl_menu_directions")) { onSheet(nil); openDirections(lat: school.lat, lon: school.lon) }
            if approaches > 0 { SheetAction(icon: "figure.walk", label: L("fl_menu_approaches"), detail: "\(approaches)") { onSheet(.approaches) } }
            SheetAction(icon: "square.and.arrow.up", label: L("fl_menu_share")) { onSheet(.share) }
            SheetAction(icon: vm.isSaved ? "checkmark.circle" : "arrow.down.to.line", label: L(vm.isSaved ? "fl_menu_saved" : "fl_menu_save")) {
                onSheet(nil)
                Task { if vm.isSaved { await vm.removeOffline(schoolId: school.id) } else { await vm.saveOffline(school: school) } }
            }
            SheetAction(icon: "ant", label: L(vm.processionaryAlertActive ? "fl_menu_caterpillar_alert" : "fl_menu_caterpillar"),
                        tint: vm.processionaryAlertActive ? Cumbre.bad : Cumbre.terra) { onSheet(.processionary) }
            SheetAction(icon: "questionmark.circle", label: L("fl_help"), action: onHelp)
        }
    }
}

/// Los caminos grabados: tocar uno lo sigue. Quien administra puede borrarlos.
struct ApproachListSheet: View {
    @ObservedObject var loader: ApproachesLoader
    let schoolId: String
    let isAdmin: Bool
    let onFollow: (Approach) -> Void
    @State private var deleting: Approach?

    var body: some View {
        FloatingSheet(title: L("fl_menu_approaches")) {
            ForEach(loader.approaches, id: \.id) { a in
                SheetAction(icon: "figure.walk", label: a.name ?? L("approaches_default_name"), detail: a.summary, action: { onFollow(a) }) {
                    if isAdmin {
                        Button { deleting = a } label: {
                            Image(systemName: "trash").foregroundStyle(Cumbre.bad).frame(width: 44, height: 44).contentShape(Rectangle())
                        }
                        .buttonStyle(.plain).accessibilityLabel(L("Borrar"))
                    }
                }
            }
        }
        .sheet(item: $deleting) { a in
            ConfirmSheet(title: L("¿Borrar «%@»?", a.name ?? L("approaches_default_name")), text: L("Esta acción no se puede deshacer."), confirm: L("Borrar")) {
                Task {
                    await reporting(L("error_unknown")) { try await AppDependencies.shared.container.approachApi.deleteApproach(approachId: a.id) }
                    loader.reload(schoolId: schoolId)
                }
            }
        }
    }
}

extension Approach {
    /// «1,2 km · +80 m · ~20 min · 3 puntos».
    var summary: String {
        var parts: [String] = []
        if let d = distanceM?.intValue { parts.append(d >= 1000 ? "\(ForecastHours.decimal(Double(d) / 1000)) km" : "\(d) m") }
        if let up = ascentM?.intValue { parts.append("+\(up) m") }
        if let min = durationMin?.intValue { parts.append(L("approaches_section_v4_min", min)) }
        if !pins.isEmpty { parts.append(LP("apr_pins", pins.count)) }
        return parts.joined(separator: " · ")
    }
}

/// Los caminos de una escuela.
@MainActor
final class ApproachesLoader: ObservableObject {
    @Published private(set) var approaches: [Approach] = []
    private var loadedSchoolId: String?

    func load(schoolId: String) {
        guard schoolId != loadedSchoolId else { return }
        loadedSchoolId = schoolId
        Task {
            // Es un añadido del mapa: si falla no se dice nada, pero se vuelve a pedir la próxima vez.
            do { approaches = try await AppDependencies.shared.container.getApproaches.invoke(schoolId: schoolId) }
            catch { loadedSchoolId = nil }
        }
    }

    /// Fuerza recargar tras añadir un punto o borrar un camino.
    func reload(schoolId: String) {
        loadedSchoolId = nil
        load(schoolId: schoolId)
    }

    /// El camino comprobado, si lo hay; si no, cualquiera que llegue allí.
    func approach(to blockId: String) -> Approach? {
        let all = approaches.filter { $0.toBlockId == blockId }
        return all.first(where: \.isVerified) ?? all.first
    }
}
