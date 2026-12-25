import SwiftUI

/// Cómo va una lectura del servidor. «No se ha podido leer» y «no hay nada» son cosas distintas.
enum AdminLoad<Value> {
    case loading
    case failed(String)
    case ready(Value)

    var value: Value? { if case .ready(let v) = self { return v } else { return nil } }
}

/// Lee algo del servidor y recuerda cómo ha ido. Lo ya leído se queda en pantalla mientras se vuelve a leer, aunque falle.
@MainActor
final class AdminLoader<Value>: ObservableObject {
    @Published private(set) var state: AdminLoad<Value> = .loading
    private let read: @MainActor () async throws -> Value

    init(_ read: @escaping @MainActor () async throws -> Value) { self.read = read }

    var value: Value? { state.value }

    /// En su propia tarea: SwiftUI cancela la de la pantalla al abrir otra encima, y la lectura se quedaba a medias.
    func load() async { await Task { await self.fetch() }.value }

    func loadIfNeeded() async { if value == nil { await load() } }

    func set(_ value: Value) { state = .ready(value) }

    private func fetch() async {
        if case .failed = state { state = .loading }
        do { state = .ready(try await read()) } catch {
            if error.isCancellation { return }
            let text = ErrorPresenter.friendly(error)
            if value == nil { state = .failed(text) } else { ErrorPresenter.shared.show(text) }
        }
    }
}

/// Lo leído; mientras llega, el hueco de las filas, y si falla, qué ha pasado y volver a probar.
struct AdminLoaded<Value, Content: View>: View {
    @ObservedObject var loader: AdminLoader<Value>
    var rows: Int
    @ViewBuilder let content: (Value) -> Content
    init(_ loader: AdminLoader<Value>, rows: Int = 5, @ViewBuilder content: @escaping (Value) -> Content) {
        self.loader = loader; self.rows = rows; self.content = content
    }

    var body: some View {
        switch loader.state {
        case .loading: SkeletonList(count: rows) { SkeletonPersonRow() }
        case .failed(let text):
            MessageCard(title: "No se ha podido cargar", text: text, action: L("pf_retry")) { Task { await loader.load() } }
        case .ready(let value): VStack(alignment: .leading, spacing: 10) { content(value) }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private final class AdminBox<T> { var value: T? }

/// Hace algo en el servidor que ya no se corta aunque se salga de la pantalla. nil = ha fallado, y se ha dicho.
@MainActor
func adminTry<T>(_ work: @escaping @MainActor () async throws -> T) async -> T? {
    let box = AdminBox<T>()
    await Task { box.value = await reporting(L("error_unknown")) { try await work() } }.value
    return box.value
}

/// Lo mismo cuando no devuelve nada: true = hecho.
@MainActor
func adminDo(_ work: @escaping @MainActor () async throws -> Void) async -> Bool { await adminTry(work) != nil }
