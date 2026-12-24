import Combine
import SwiftUI

/// Lo que una pantalla puede pedir a la interfaz que la envuelve.
final class AppChrome: ObservableObject {
    static let shared = AppChrome()
    /// true = esconder el círculo del asistente (p. ej. en un formulario con botones abajo).
    @Published var hideAssistant = false
    /// true = esconder la cápsula de pestañas (un chat lleva su campo de escribir ahí).
    @Published var hideTabBar = false
    /// Cuánto sube la burbuja para no tapar lo que haya justo encima de la cápsula.
    @Published var bubbleLift: CGFloat = 0
    /// La pestaña tocada estando ya en ella: su pantalla vuelve arriba del todo.
    let reselected = PassthroughSubject<MainTab, Never>()
}

extension View {
    func onTabReselect(_ tab: MainTab, perform: @escaping () -> Void) -> some View {
        onReceive(AppChrome.shared.reselected) { if $0 == tab { perform() } }
    }
}
