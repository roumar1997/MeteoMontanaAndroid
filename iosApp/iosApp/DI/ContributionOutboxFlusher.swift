import Foundation
import Shared
import UIKit

/// Lo apuntado sin conexión sale solo: al abrir la app, al volver a ella y cuando regresa la red con la app abierta. Qué se manda y
/// cómo lo sabe la parte común (`ContributionQueue`); aquí solo se decide cuándo.
@MainActor
enum ContributionOutboxFlusher {
    private static var running = false
    private static var again = false
    private static var listening = false

    /// Avisa también al empezar, si hay conexión. Una vez por arranque, aunque la pantalla de inicio se rehaga.
    static func start() {
        guard !listening else { return }
        listening = true
        AppDependencies.shared.container.queues.whenOnline { @Sendable in Task { @MainActor in flush() } }
    }

    /// Nunca dos vaciados a la vez: el segundo espera a que acabe el primero.
    static func flush() {
        guard !running else { again = true; return }
        running = true
        Task {
            repeat {
                again = false
                await sendAll()
            } while again
            running = false
        }
    }

    private static func sendAll() async {
        let c = AppDependencies.shared.container
        try? await c.flushJournalOutbox()
        try? await AppDependencies.shared.contributions.flush()
        // Entrenos de rocódromo apuntados sin red (hoy y otros días).
        try? await c.gyms.recordGymSession.syncPending()
        // Chats silenciados sin red, o en versiones que solo los guardaban en el móvil.
        await MutedChats.sync()
    }
}

/// Las piedras a medias de este móvil, nuevas y cambiadas, vistas desde la cola: lo que ya va de camino deja de estar a medias.
final class PhoneDrafts: NSObject, QueuedDrafts {
    func clear(clientKey: String) {
        StoneDraftStore.clear(.new(id: clientKey))
        // Si después se empezó otro cambio en la misma piedra, ese lleva otra clave y se queda.
        StoneDraftStore.clearEdit(sentAs: clientKey)
    }
}

/// Las fotos de las propuestas que esperan conexión.
///
/// iOS cambia la carpeta de la app en cada actualización: de lo guardado solo vale el nombre del fichero, y la ruta se vuelve a
/// montar. Las versiones anteriores guardaban la ruta entera, y se leen igual.
final class OutboxPhotos: NSObject, QueuedPhotos {
    static let folder = "outbox-photos"

    static func url(_ stored: String) -> URL { directory.appendingPathComponent((stored as NSString).lastPathComponent) }

    /// Es una foto de este móvil, no una del servidor.
    static func isLocal(_ path: String) -> Bool { path.contains(folder + "/") }

    /// Ya reducida, como se va a subir. Devuelve lo que se guarda en la cola, o nil si no se ha podido escribir.
    static func keep(_ photo: UIImage) -> String? {
        let name = UUID().uuidString + ".jpg"
        guard let data = StorageUploader.jpeg(photo), (try? data.write(to: directory.appendingPathComponent(name), options: .atomic)) != nil else { return nil }
        return folder + "/" + name
    }

    func read(path: String) -> KotlinByteArray? {
        // Las de versiones anteriores están a tamaño completo.
        guard let image = UIImage(contentsOfFile: Self.url(path).path), let data = StorageUploader.jpeg(image) else { return nil }
        return data.toKotlinByteArray()
    }

    func delete(path: String) { try? FileManager.default.removeItem(at: Self.url(path)) }

    private static var directory: URL {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent(folder, isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }
}
