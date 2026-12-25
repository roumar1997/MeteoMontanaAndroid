import Combine
import SwiftUI

/// Lo que una pantalla puede pedir a la interfaz que la envuelve.
final class AppChrome: ObservableObject {
    static let shared = AppChrome()
    /// Lo que cada pantalla viva pide para el círculo del asistente.
    @Published fileprivate var assistant = AssistantRooms()
    var hideAssistant: Bool { assistant.current.hidden }
    /// Cuánto sube para no tapar lo que haya justo encima de la cápsula.
    var bubbleLift: CGFloat { assistant.current.lift }
    /// Pantallas a las que les estorba la cápsula de pestañas (un chat lleva ahí su campo de escribir). Son varias porque al
    /// volver de una a otra las dos están vivas un momento: con un sí/no, la que se va le devolvería la cápsula a la otra.
    @Published fileprivate var fullScreens: Set<UUID> = []
    var hideTabBar: Bool { !fullScreens.isEmpty }
    /// La pestaña tocada estando ya en ella: su pantalla vuelve arriba del todo.
    let reselected = PassthroughSubject<MainTab, Never>()
}

struct AssistantRoom: Equatable { var lift: CGFloat = 0; var hidden = false }

/// Las pantallas que se ven y lo que pide cada una; manda la última en aparecer. SwiftUI puede avisar dos veces de que algo
/// aparece y no siempre en el mismo orden que sus cambios: cada pantalla está una sola vez y siempre con su último valor.
struct AssistantRooms: Equatable {
    private struct Entry: Equatable { let id: UUID; var room: AssistantRoom }
    private var shown: [Entry] = []
    var current: AssistantRoom { shown.last?.room ?? AssistantRoom() }

    mutating func appear(_ id: UUID, _ room: AssistantRoom) {
        disappear(id)
        shown.append(Entry(id: id, room: room))
    }
    mutating func change(_ id: UUID, _ room: AssistantRoom) {
        if let i = shown.firstIndex(where: { $0.id == id }) { shown[i].room = room }
    }
    mutating func disappear(_ id: UUID) { shown.removeAll { $0.id == id } }
}

private struct AssistantChrome: ViewModifier {
    /// Lo último pedido, también lo que cambió antes de aparecer.
    private final class Last { var room: AssistantRoom?; let id = UUID() }
    let room: AssistantRoom
    @State private var last = Last()
    func body(content: Content) -> some View {
        content
            .onChange(of: room, initial: true) { _, new in last.room = new; edit { $0.change(last.id, new) } }
            .onAppear { edit { $0.appear(last.id, last.room ?? room) } }
            .onDisappear { edit { $0.disappear(last.id) } }
    }

    private func edit(_ change: (inout AssistantRooms) -> Void) {
        var next = AppChrome.shared.assistant
        change(&next)
        if next != AppChrome.shared.assistant { AppChrome.shared.assistant = next }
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
