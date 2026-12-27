import SwiftUI
import CoreLocation
import Shared

/// La hoja abierta en la ficha de una escuela. Una sola a la vez: pasar de una a otra es cambiar este valor.
enum SchoolSheet: Identifiable {
    case offline, grade, layers, aspect, people, approaches, search, help, more, processionary, restrictions, propose, share
    case place(Block), stone(Block, line: String?), editLines(Block, line: String?, photos: [StoneShot] = [], resuming: Bool = false), assignSector(Block), manage(Block), delete(Block)
    case placeDetails(SchoolPlacing.Kind, CLLocationCoordinate2D), stonePhoto, stonePhotos, stoneForm, schoolName, schoolStyle, sent(queued: Bool, stone: Bool)
    case same(CLLocationCoordinate2D, [Block]), fix(Block), fixSchool, placeName(Block)
    case day(DayForecast), offlinePhotos(OfertaFotosOffline)

    var id: String {
        switch self {
        case .offline: return "offline"
        case .grade: return "grade"
        case .layers: return "layers"
        case .aspect: return "aspect"
        case .people: return "people"
        case .approaches: return "approaches"
        case .search: return "search"
        case .help: return "help"
        case .more: return "more"
        case .processionary: return "processionary"
        case .restrictions: return "restrictions"
        case .propose: return "propose"
        case .share: return "share"
        case .place(let b): return "place-\(b.id)"
        case .stone(let b, _): return "stone-\(b.id)"
        case .editLines(let b, _, _, _): return "lines-\(b.id)"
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

/// Qué hay guardado de la escuela, traer las fotos que falten o quitarla del móvil.
struct OfflineSheet: View {
    let school: School
    @ObservedObject var vm: SchoolDetailViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FloatingSheet(title: L("fl_menu_saved")) {
            SheetNote(L("esc_saved_note"))
            if let progress = vm.photoProgress {
                SheetNote("\(L("fotos_offline_dialogs_v2_guardando_las_fotos")) · \(Int(progress * 100)) %").padding(.top, 8)
                ProgressView(value: min(max(progress, 0), 1)).tint(Cumbre.terra).padding(.vertical, 12)
            } else {
                if let missing = vm.missingPhotos {
                    SheetNote(missing == 0 ? L("esc_photos_saved") : LP("esc_photos_missing", missing)).padding(.top, 6)
                    if missing > 0 {
                        SheetAction(icon: "arrow.down.to.line", label: L("esc_download_photos")) { dismiss(); Task { await vm.downloadPhotos(schoolId: school.id) } }
                    }
                }
                SheetAction(icon: "trash", label: L("esc_remove_saved"), tint: Cumbre.bad) { dismiss(); Task { await vm.removeOffline(schoolId: school.id) } }
            }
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
                SheetAction(icon: "figure.walk", label: a.name ?? L("approaches_default_name"), detail: [L(a.isVerified ? "apr_verified" : "apr_unverified"), a.summary].filter { !$0.isEmpty }.joined(separator: " · "), action: { onFollow(a) }) {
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
