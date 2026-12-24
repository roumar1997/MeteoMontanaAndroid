import SwiftUI
import PhotosUI
import CoreLocation
import ImageIO
import Shared

// Una piedra que empieza por su foto. La cámara guarda dónde se hizo, y con eso se sabe la escuela y el sitio; el punto exacto lo
// afina siempre la persona en el mapa, porque el GPS falla entre 10 y 30 metros.

/// Una foto para una piedra. `at` nil = la foto no dice dónde se hizo (WhatsApp borra ese dato).
struct StoneShot {
    let image: UIImage
    var at: CLLocationCoordinate2D?
    var aspect: String?
}

/// Cámara o galería. Es un objeto, y no estado de la pantalla, porque la cámara y la galería son UIKit y contestan tarde: escribir
/// desde ahí en un `@State` podía caer en una copia ya descartada y la foto se perdía sin decir nada.
@MainActor
final class StoneShooter: ObservableObject {
    @Published private(set) var shot: StoneShot?
    @Published var unreadable = false
    /// Se ha dejado sin elegir ninguna.
    @Published private(set) var cancelled = 0

    func camera() {
        CameraAccess.request { granted in
            guard granted else { return self.cancelled += 1 }
            presentSystemCamera(context: "proponer-piedra", onCancel: { self.cancelled += 1 }) { image in
                // La foto recién hecha no trae dónde: es donde está la persona ahora mismo.
                Task { @MainActor in self.shot = StoneShot(image: image, at: await OneShotPosition.current()) }
            }
        }
    }

    func gallery() {
        presentPhotoPickerResult { result in
            guard let result else { self.cancelled += 1; return }
            Task { @MainActor in
                func aspect(_ degrees: Float?) -> String? { PhotoPlacement.shared.aspectFromCameraDirection(cameraDegrees: degrees.map { KotlinFloat(float: $0) }) }
                if let p = await PhotoExifReader.read(result) {
                    self.shot = StoneShot(image: p.image, at: CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon), aspect: aspect(p.cameraDegrees))
                } else if let p = await PhotoExifReader.readImagen(result) {
                    self.shot = StoneShot(image: p.image, aspect: aspect(p.cameraDegrees))
                } else { self.unreadable = true }
            }
        }
    }

    /// Se consume una vez.
    func take() -> StoneShot? { defer { shot = nil }; return shot }
}

/// La foto, desde que se elige en «Aportar» hasta que se abre su escuela. Se consume una vez: si se quedara puesta, volver a entrar
/// reabriría la propuesta sin pedirlo nadie.
@MainActor
final class PhotoProposalSeedStore: ObservableObject {
    static let shared = PhotoProposalSeedStore()
    private var pending: StoneShot?
    @Published private(set) var pendingSchoolId: String?

    func put(_ shot: StoneShot, schoolId: String) {
        pending = shot
        pendingSchoolId = schoolId
    }

    func take(schoolId: String) -> StoneShot? {
        guard pendingSchoolId == schoolId else { return nil }
        defer { pending = nil; pendingSchoolId = nil }
        return pending
    }
}

/// Dónde se hizo una foto, leído de la fototeca y de su EXIF.
struct PhotoWhere {
    let image: UIImage
    let lat: Double
    let lon: Double
    /// Hacia dónde apuntaba la cámara, si la foto lo trae. La mayoría no.
    let cameraDegrees: Float?
}

/// Lee la foto elegida y de dónde es.
///
/// En iOS **el selector borra la ubicación** salvo que se pida el asset real de
/// la fototeca, y eso exige autorización de lectura. Sin ese paso, esto
/// devolvería siempre nil en fotos que sí tienen coordenadas.
enum PhotoExifReader {

    static func read(_ result: PHPickerResult) async -> PhotoWhere? {
        guard let id = result.assetIdentifier else { return nil }
        guard await autorizado() else { return nil }
        guard let asset = PHAsset.fetchAssets(withLocalIdentifiers: [id], options: nil).firstObject,
              let loc = asset.location else { return nil }

        guard let (imagen, rumbo) = await imagenYRumbo(asset) else { return nil }
        return PhotoWhere(image: imagen,
                          lat: loc.coordinate.latitude,
                          lon: loc.coordinate.longitude,
                          cameraDegrees: rumbo)
    }

    /// Solo la IMAGEN (y el rumbo de la cámara si la foto lo trae), SIN exigir
    /// que tenga ubicación.
    ///
    /// `read` la exige a propósito, porque en "aportar una piedra desde una
    /// foto" la ubicación ES el dato que se busca. Pero al añadir una foto a
    /// mano a una piedra que YA has colocado tú en el mapa, la ubicación no
    /// pinta nada — y exigirla rechazaba fotos perfectamente válidas, como las
    /// que te pasa otra persona (Rodrigo, build 143: "no se pudo cargar la foto"
    /// con una foto que le habían enviado).
    ///
    /// Si la foto no está en la fototeca (sin identificador o sin permiso), se
    /// cae a leer los bytes del propio selector: se pierde el rumbo, pero
    /// funciona — que es lo que importa aquí.
    static func readImagen(_ result: PHPickerResult) async -> (image: UIImage, cameraDegrees: Float?)? {
        if let id = result.assetIdentifier, await autorizado(),
           let asset = PHAsset.fetchAssets(withLocalIdentifiers: [id], options: nil).firstObject,
           let (imagen, rumbo) = await imagenYRumbo(asset) {
            return (imagen, rumbo)
        }
        return await withCheckedContinuation { cont in
            let provider = result.itemProvider
            guard provider.canLoadObject(ofClass: UIImage.self) else {
                cont.resume(returning: nil); return
            }
            provider.loadObject(ofClass: UIImage.self) { objeto, _ in
                cont.resume(returning: (objeto as? UIImage).map { ($0, nil) })
            }
        }
    }

    private static func autorizado() async -> Bool {
        let actual = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        if actual == .authorized || actual == .limited { return true }
        return await withCheckedContinuation { cont in
            PHPhotoLibrary.requestAuthorization(for: .readWrite) { nuevo in
                cont.resume(returning: nuevo == .authorized || nuevo == .limited)
            }
        }
    }

    /// La imagen y, del EXIF, hacia dónde apuntaba la cámara.
    private static func imagenYRumbo(_ asset: PHAsset) async -> (UIImage, Float?)? {
        await withCheckedContinuation { cont in
            let opciones = PHImageRequestOptions()
            opciones.isNetworkAccessAllowed = true   // fotos en iCloud
            opciones.isSynchronous = false
            PHImageManager.default().requestImageDataAndOrientation(
                for: asset, options: opciones
            ) { data, _, _, _ in
                guard let data, let img = UIImage(data: data) else {
                    cont.resume(returning: nil); return
                }
                cont.resume(returning: (img, rumboDe(data)))
            }
        }
    }

    private static func rumboDe(_ data: Data) -> Float? {
        guard let src = CGImageSourceCreateWithData(data as CFData, nil),
              let props = CGImageSourceCopyPropertiesAtIndex(src, 0, nil) as? [CFString: Any],
              let gps = props[kCGImagePropertyGPSDictionary] as? [CFString: Any],
              let dir = gps[kCGImagePropertyGPSImgDirection] as? NSNumber else { return nil }
        return dir.floatValue
    }
}

/// «Piedra» desde «Aportar»: con la foto se sabe la escuela sin buscarla; si la foto no lo dice, se elige a mano.
struct SubmitBlockPhotoFlow: View {
    let schools: [School]
    let onOpenSchool: (String) -> Void
    let onDismiss: () -> Void
    @StateObject private var shooter = StoneShooter()
    @State private var asking = true
    @State private var lost: StoneShot?
    @State private var choosing = false

    var body: some View {
        Color.clear
            .photoSourceSheet(isPresented: $asking, onCamera: { shooter.camera() }, onGallery: { shooter.gallery() }, onCancel: onDismiss)
            .onReceive(shooter.$shot.compactMap { $0 }) { use($0) }
            .onChange(of: shooter.cancelled) { _, _ in onDismiss() }
            .sheet(isPresented: $shooter.unreadable, onDismiss: onDismiss) { FloatingSheet(title: L("pr_photo_bad")) { SheetNote(L("pr_photo_unreadable")) } }
            .sheet(isPresented: $choosing, onDismiss: onDismiss) {
                SchoolPickerSheet(title: L("pr_which_school"), note: L("pr_which_school_note")) { school in
                    if let lost { open(school.id, StoneShot(image: lost.image, aspect: lost.aspect)) }
                }
            }
    }

    private func use(_ shot: StoneShot) {
        let radius = PhotoPlacement.shared.RADIO_ESCUELA_KM
        if let at = shot.at, let school = PhotoPlacement.shared.nearestSchoolWithin(lat: at.latitude, lon: at.longitude, schools: schools, radiusKm: radius) {
            open(school.id, shot)
        } else { lost = shot; choosing = true }
    }

    private func open(_ id: String, _ shot: StoneShot) {
        PhotoProposalSeedStore.shared.put(shot, schoolId: id)
        onOpenSchool(id)
    }
}

private var pickerResultCoordKey: UInt8 = 0

/// Selector de fotos que devuelve el RESULTADO, no solo la imagen: hace falta
/// su identificador para poder preguntarle a la fototeca dónde se hizo.
/// - Parameter intentos: reintentos mientras UIKit no pueda presentar.
///
/// Hace falta porque a esto se llega justo despues de CERRAR la hoja de
/// "Aportar": mientras la hoja se esta cerrando, presentar encima no hace nada
/// -- silenciosamente. Se espera a que la animacion termine.
@MainActor
func presentPhotoPickerResult(intentos: Int = 15,
                              onPick: @escaping (PHPickerResult?) -> Void) {
    let libre = topPresentedViewController().map { !$0.isBeingDismissed && $0.presentedViewController == nil } ?? false
    guard let presenter = topPresentedViewController(), libre else {
        guard intentos > 0 else { onPick(nil); return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) {
            presentPhotoPickerResult(intentos: intentos - 1, onPick: onPick)
        }
        return
    }
    var config = PHPickerConfiguration(photoLibrary: .shared())
    config.filter = .images
    config.selectionLimit = 1
    let picker = PHPickerViewController(configuration: config)
    let coord = PickerResultCoordinator(onPick: onPick)
    picker.delegate = coord
    objc_setAssociatedObject(picker, &pickerResultCoordKey, coord, .OBJC_ASSOCIATION_RETAIN)
    presenter.present(picker, animated: true)
}

private final class PickerResultCoordinator: NSObject, PHPickerViewControllerDelegate {
    private let onPick: (PHPickerResult?) -> Void
    init(onPick: @escaping (PHPickerResult?) -> Void) { self.onPick = onPick }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        // La foto se entrega AL CERRAR: si se hace antes, la vista de debajo se
        // recompone con el selector aún encima (lección de la cámara de
        // celebración, build 75).
        picker.dismiss(animated: true) { [onPick] in onPick(results.first) }
    }
}
