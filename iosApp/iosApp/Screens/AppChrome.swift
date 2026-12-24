import Combine
import SwiftUI

/// Lo que una pantalla puede pedir a la interfaz que la envuelve.
final class AppChrome: ObservableObject {
    static let shared = AppChrome()
    /// Lo que cada pantalla viva pide para el círculo del asistente; manda la última en aparecer.
    @Published fileprivate var assistant: [(id: UUID, room: AssistantRoom)] = []
    var hideAssistant: Bool { assistant.last?.room.hidden ?? false }
    /// Cuánto sube para no tapar lo que haya justo encima de la cápsula.
    var bubbleLift: CGFloat { assistant.last?.room.lift ?? 0 }
    /// Pantallas a las que les estorba la cápsula de pestañas (un chat lleva ahí su campo de escribir). Son varias porque al
    /// volver de una a otra las dos están vivas un momento: con un sí/no, la que se va le devolvería la cápsula a la otra.
    @Published fileprivate var fullScreens: Set<UUID> = []
    var hideTabBar: Bool { !fullScreens.isEmpty }
    /// La pestaña tocada estando ya en ella: su pantalla vuelve arriba del todo.
    let reselected = PassthroughSubject<MainTab, Never>()
}

struct AssistantRoom: Equatable { var lift: CGFloat; var hidden: Bool }

private struct AssistantChrome: ViewModifier {
    let room: AssistantRoom
    @State private var id = UUID()
    func body(content: Content) -> some View {
        content
            .onAppear { AppChrome.shared.assistant.append((id, room)) }
            .onDisappear { AppChrome.shared.assistant.removeAll { $0.id == id } }
            .onChange(of: room) { _, new in
                if let i = AppChrome.shared.assistant.firstIndex(where: { $0.id == id }) { AppChrome.shared.assistant[i].room = new }
            }
    }
}

private struct FullScreenChrome: ViewModifier {
    @State private var id = UUID()
    func body(content: Content) -> some View {
        content
            .onAppear { AppChrome.shared.fullScreens.insert(id) }
            .onDisappear { AppChrome.shared.fullScreens.remove(id) }
    }
}

extension View {
    /// La pantalla usa también el sitio de la cápsula de pestañas y del asistente.
    func hidesFloatingChrome() -> some View { modifier(FullScreenChrome()) }

    /// Sitio para el círculo del asistente: cuánto sube, o que se esconda mientras se ve esto.
    func assistantRoom(lift: CGFloat = 0, hidden: Bool = false) -> some View {
        modifier(AssistantChrome(room: AssistantRoom(lift: lift, hidden: hidden)))
    }

    func onTabReselect(_ tab: MainTab, perform: @escaping () -> Void) -> some View {
        onReceive(AppChrome.shared.reselected) { if $0 == tab { perform() } }
    }
}
