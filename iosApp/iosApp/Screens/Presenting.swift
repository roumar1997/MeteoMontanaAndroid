import SwiftUI
import UIKit

/// Abrir por UIKit la cámara, la galería, un aviso o la hoja de compartir. iOS descarta sin avisar lo que se presenta mientras otra
/// pantalla se abre o se cierra, y casi siempre se llega aquí justo al cerrar una hoja: se espera a que acabe y, si no acaba, se dice.
@MainActor
enum Presenting {
    private static let every = 0.12

    static func whenFree(tries: Int = 20, show: @escaping (UIViewController) -> Void, giveUp: (() -> Void)? = nil) {
        if let top = topPresentedViewController(), isStill(top) { return show(top) }
        guard tries > 0 else {
            if let giveUp { giveUp() } else { failed("pp_open_failed") }
            return
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + every) { whenFree(tries: tries - 1, show: show, giveUp: giveUp) }
    }

    /// Lo mismo para lo que abre SwiftUI: vuelve cuando ya no se mueve nada, o cuando se cansa de esperar.
    static func free() async {
        for _ in 0..<20 {
            try? await Task.sleep(nanoseconds: UInt64(every * 1_000_000_000))
            if let top = topPresentedViewController(), isStill(top) { return }
        }
    }

    static func failed(_ key: String) { ErrorPresenter.shared.show(L(key)) }

    private static func isStill(_ top: UIViewController) -> Bool {
        !top.isBeingPresented && !top.isBeingDismissed && top.presentedViewController == nil && !isMoving(top)
    }

    /// Una página entrando o saliendo, también dentro de una pestaña.
    private static func isMoving(_ vc: UIViewController) -> Bool { vc.transitionCoordinator != nil || vc.children.contains { isMoving($0) } }
}

extension View {
    /// Sin permiso de cámara: iOS no vuelve a preguntar, hay que ir a Ajustes.
    func cameraDeniedSheet(_ shown: Binding<Bool>, onClose: @escaping () -> Void = {}) -> some View {
        sheet(isPresented: shown, onDismiss: onClose) {
            FloatingSheet(title: L("Cumbre necesita acceso a la cámara")) {
                SheetNote(L("Activa el permiso de cámara en Ajustes para añadir la foto de celebración."))
            } footer: {
                WideButton(L("pf_settings")) {
                    shown.wrappedValue = false
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                }
            }
        }
    }
}
