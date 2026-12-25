import SwiftUI

/// Las fotos y trozos de mapa de la imagen. Se guardan aquí para que, al sacarla, estén ya todas: hasta entonces no se
/// comparte, que saldrían huecos.
@MainActor
final class ShareLoads: ObservableObject {
    @Published private(set) var images: [String: UIImage] = [:]
    @Published private var pending: Set<String> = []
    private var tried: Set<String> = []

    var ready: Bool { pending.isEmpty }

    /// La foto grande; los trozos de mapa y las caras van más pequeños.
    nonisolated static let photoSide = 1600

    nonisolated static func key(_ url: String, _ side: Int) -> String { "\(url)#\(side)" }

    func image(_ url: String, side: Int = photoSide) -> UIImage? { images[Self.key(url, side)] }

    /// Ancho entre alto; nil mientras no ha llegado.
    func ratio(_ url: String) -> CGFloat? { image(url).flatMap { $0.size.height > 0 ? $0.size.width / $0.size.height : nil } }

    func load(_ url: String, side: Int) async {
        let key = Self.key(url, side)
        guard tried.insert(key).inserted else { return }
        pending.insert(key)
        let loaded = await ImageCache.image(url, maxPixel: side)
        images[key] = loaded
        pending.remove(key)
        // Sin conexión no llega: si se vuelve a pedir (otro aspecto), se intenta otra vez.
        if loaded == nil { tried.remove(key) }
    }
}

/// Una imagen dentro de lo que se comparte.
struct ShareImage: View {
    let url: String
    var side = ShareLoads.photoSide
    @EnvironmentObject private var loads: ShareLoads

    var body: some View {
        ZStack {
            if let image = loads.image(url, side: side) { Image(uiImage: image).resizable().interpolation(.high) } else { Color.clear }
        }
        // Fuera de la vista: si se cambia de aspecto a mitad, la descarga sigue y no se queda colgada.
        .onAppear { Task { await loads.load(url, side: side) } }
    }
}
