import SwiftUI
import UIKit

/// Una pestaña dentro de su propio controlador, que le quita por arriba la franja de «sin conexión» y por abajo la cápsula.
/// Se hace en UIKit porque un `safeAreaInset` puesto por fuera no llega a lo que hay dentro de un `NavigationStack` en
/// todas las versiones de iOS: los botones de abajo quedaban debajo de la cápsula.
struct TabRoom<Content: View>: UIViewControllerRepresentable {
    let top: CGFloat
    let bottom: CGFloat
    @ViewBuilder let content: () -> Content

    /// Lo del entorno que no llega solo a otro controlador. También el tema y la letra: la copia del entorno pisa los que pondría UIKit.
    struct Passed: Equatable { let phase: ScenePhase; let locale: Locale; let scheme: ColorScheme; let type: DynamicTypeSize }
    final class Coordinator { var passed: Passed? }
    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIViewController(context: Context) -> UIHostingController<AnyView> {
        let host = UIHostingController(rootView: AnyView(EmptyView()))
        host.view.backgroundColor = .clear
        // El teclado lo aparta cada pantalla; aquí encogería también el mapa de detrás.
        host.safeAreaRegions = .container
        update(host, context)
        return host
    }

    func updateUIViewController(_ host: UIHostingController<AnyView>, context: Context) { update(host, context) }

    private func update(_ host: UIHostingController<AnyView>, _ context: Context) {
        let env = context.environment
        let passed = Passed(phase: env.scenePhase, locale: env.locale, scheme: env.colorScheme, type: env.dynamicTypeSize)
        // Solo si cambia algo que la pantalla lee: volver a poner la raíz la recalcula entera.
        if context.coordinator.passed != passed {
            context.coordinator.passed = passed
            host.rootView = AnyView(TabInset { content() }.environment(\.self, env))
        }
        let room = UIEdgeInsets(top: top, left: 0, bottom: bottom, right: 0)
        if host.additionalSafeAreaInsets != room { host.additionalSafeAreaInsets = room }
    }
}

/// Dice a la pestaña cuánto tapa la cápsula, para las que se colocan midiendo la pantalla entera.
private struct TabInset<Content: View>: View {
    @ObservedObject private var chrome = AppChrome.shared
    @ViewBuilder let content: () -> Content

    private var system: CGFloat {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.flatMap(\.windows).first(where: \.isKeyWindow)?.safeAreaInsets.bottom ?? 0
    }

    var body: some View { content().environment(\.tabBarInset, chrome.hideTabBar ? 0 : MainTabBar.height + system) }
}
