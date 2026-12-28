import CoreLocation
import Shared
import SwiftUI

/// Seguir un camino a pantalla completa: la línea, sus chinchetas y tu punto azul. Sin indicaciones giro a giro.
/// Gemela de `ApproachFollowScreen.kt`; quien administra puede además dejar chinchetas y borrarlo.
struct ApproachFollowView: View {
    let approach: Approach
    let schoolName: String
    var isAdmin = false
    var onChanged: () -> Void = {}
    @Environment(\.dismiss) private var dismiss
    @State private var user: CLLocationCoordinate2D?
    /// Llave de su seguimiento de la posición.
    @State private var locationKey: UUID?
    @State private var pin: ApproachPin?
    @State private var placing = false
    @State private var spot: PinSpot?
    @State private var asksDelete = false

    private var path: [CLLocationCoordinate2D] { parseWallPath(approach.pathJson) }

    var body: some View {
        MapLibreView(
            center: path.first ?? user ?? CLLocationCoordinate2D(latitude: 0, longitude: 0), zoom: 15, markers: markers, style: .satellite,
            onTapMarker: { id in pin = approach.pins.first { $0.id == id } },
            onMapTap: placing ? { spot = PinSpot(at: $0) } : nil,
            fitToCoordinatesOnLoad: path,
            polylines: [CumbrePolyline(id: "approach", coordinates: path, color: UIColor(rgb: approach.isVerified ? 0xC2410C : 0xFFB03A), width: 4, alpha: 1)])
            .ignoresSafeArea()
            .overlay(alignment: .top) { header }
            .overlay(alignment: .bottom) { card }
            .task {
                let bridge = AppDependencies.shared.locationBridge
                guard bridge.hasPermission() else { return }
                locationKey = bridge.startStream { loc in DispatchQueue.main.async { user = CLLocationCoordinate2D(latitude: loc.lat, longitude: loc.lon) } }
            }
            .onDisappear { AppDependencies.shared.locationBridge.stopStream(locationKey) }
            .sheet(item: $pin) { ApproachPinSheet(pin: $0) }
            .sheet(item: $spot) { s in NewApproachPinSheet(approachId: approach.id, at: s.at) { placing = false; onChanged(); dismiss() } }
            .sheet(isPresented: $asksDelete) {
                ConfirmSheet(title: L("¿Borrar «%@»?", title), text: L("Se borra el camino y todas sus chinchetas. No se puede deshacer."), confirm: L("Borrar")) { Task { await delete() } }
            }
    }

    private var title: String { approach.name ?? L("approach_follow_screen_default_name", schoolName) }

    private var header: some View {
        FloatingHeader {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back")) { dismiss() }.frame(width: 40)
            Text(title).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity, alignment: .leading)
            if isAdmin {
                FloatingHeaderIcon(icon: placing ? "xmark" : "mappin.and.ellipse", label: L("Nueva chincheta")) { placing.toggle() }.frame(width: 40)
                FloatingHeaderIcon(icon: "trash", label: L("Borrar"), tint: Cumbre.bad) { asksDelete = true }.frame(width: 40)
            }
        }
        .padding(.horizontal, Floating.side).padding(.vertical, 6)
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: 3) {
            CheckedLabel(verified: approach.isVerified)
            if !approach.summary.isEmpty { Text(approach.summary).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink) }
            SheetNote(placing ? L("Toca el mapa donde quieras dejar la chincheta.") : L(approach.pins.isEmpty ? "apr_follow" : "approach_follow_screen_v3_sigue_la_linea_si_te"))
        }
        .padding(.horizontal, 14).padding(.vertical, 12).frame(maxWidth: .infinity, alignment: .leading).floatingCard().padding(Floating.side)
    }

    private var markers: [CumbreMarker] {
        approach.pins.map { p in
            CumbreMarker(id: p.id, coordinate: CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon), title: p.message ?? "", kind: .dot, color: UIColor(rgb: PinLook.of(p.kind).color))
        } + (user.map { [CumbreMarker(id: "__USER__", coordinate: $0, title: "", kind: .user)] } ?? [])
    }

    private func delete() async {
        guard await reporting(L("error_unknown"), { try await AppDependencies.shared.container.approachApi.deleteApproach(approachId: approach.id) }) != nil else { return }
        onChanged()
        dismiss()
    }
}

private struct PinSpot: Identifiable {
    let id = UUID()
    let at: CLLocationCoordinate2D
}

extension ApproachPin: Identifiable {}

/// Cómo se pinta y se llama cada clase de chincheta. Gemelo de `PinLook.kt`.
enum PinLook: String, CaseIterable {
    case FORK, HAZARD, KEY, LANDMARK
    static func of(_ kind: String) -> PinLook { PinLook(rawValue: kind) ?? .LANDMARK }
    var color: UInt32 {
        switch self { case .FORK: return 0xC2410C; case .HAZARD: return 0xB45309; case .KEY: return 0x8E3FBF; case .LANDMARK: return 0x5A574F }
    }
    var label: String {
        switch self { case .FORK: return L("apr_fork"); case .HAZARD: return L("apr_hazard"); case .KEY: return L("apr_key"); case .LANDMARK: return L("apr_landmark") }
    }
}

private struct CheckedLabel: View {
    let verified: Bool
    var body: some View {
        Text(L(verified ? "apr_verified" : "apr_unverified")).font(.system(size: 13, weight: .semibold)).foregroundStyle(verified ? Cumbre.ok : Cumbre.terra)
    }
}

/// Lo que cuenta una chincheta; la foto se abre grande.
private struct ApproachPinSheet: View {
    let pin: ApproachPin
    @State private var full = false

    var body: some View {
        FloatingSheet(title: PinLook.of(pin.kind).label) {
            VStack(alignment: .leading, spacing: 8) {
                CheckedLabel(verified: pin.status == "VERIFIED")
                if let photo = pin.photoPath?.nilIfBlank {
                    TopoPhotoView(photoUrl: photo, lines: []).clipShape(RoundedRectangle(cornerRadius: 14)).onTapGesture { full = true }
                        .fullScreenCover(isPresented: $full) { FullScreenPhotoView(photoUrl: photo) { full = false } }
                }
                if let text = pin.message?.nilIfBlank { Text(text).font(.system(size: 15)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true) }
            }
        }
    }
}

/// Dejar una chincheta: una foto o unas palabras, nunca vacía. Si no se puede guardar, lo escrito y la foto siguen ahí.
private struct NewApproachPinSheet: View {
    let approachId: String
    let at: CLLocationCoordinate2D
    let onSaved: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var kind = PinLook.LANDMARK
    @State private var message = ""
    @State private var image: UIImage?
    @State private var saving = false
    @State private var failure: String?
    @State private var cameraDenied = false

    var body: some View {
        FloatingSheet(title: L("Nueva chincheta"), subtitle: L("Añade una foto o una nota.")) {
            VStack(alignment: .leading, spacing: 12) {
                FlowLayoutView(spacing: 8) { ForEach(PinLook.allCases, id: \.self) { k in ChoicePill(k.label, kind == k) { kind = k } } }
                if let image { Image(uiImage: image).resizable().scaledToFit().frame(maxHeight: 220).clipShape(RoundedRectangle(cornerRadius: 14)) }
                HStack(spacing: 8) {
                    WideButton(L("photo_source_camera"), look: .soft, icon: "camera") {
                        CameraAccess.request { ok in if ok { presentSystemCamera(context: "approach-pin") { image = $0 } } else { cameraDenied = true } }
                    }
                    .cameraDeniedSheet($cameraDenied)
                    WideButton(L("photo_source_gallery"), look: .soft, icon: "photo") { presentSystemPhotoPicker(context: "approach-pin") { image = $0 } }
                }
                SheetField(L("p. ej. En la bifurcación, a la derecha"), text: $message, maxLines: 6)
                if let failure { Text(failure).font(.system(size: 14)).foregroundStyle(Cumbre.bad) }
            }
        } footer: {
            WideButton(L("common_save"), enabled: !saving && (image != nil || message.nilIfBlank != nil)) { Task { await save() } }
        }
    }

    private func save() async {
        saving = true
        failure = nil
        defer { saving = false }
        do {
            let photo = if let image { try await StorageUploader.uploadApproachPinPhoto(image) } else { String?.none }
            _ = try await AppDependencies.shared.container.approachApi.addPin(approachId: approachId, req: AddApproachPinRequest(
                lat: at.latitude, lon: at.longitude, positionIdx: 0, kind: kind.rawValue, message: message.nilIfBlank, photoPath: photo))
            dismiss()
            onSaved()
        } catch { failure = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
    }
}
