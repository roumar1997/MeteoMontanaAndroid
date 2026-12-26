import SwiftUI
import UIKit

// Volver deslizando desde el borde izquierdo, en toda la app. Las pantallas llevan su propia cabecera y esconden la del
// sistema; iOS apaga entonces el gesto, y hay que volver a encenderlo (Álvaro, 2026-12-25).

extension UINavigationController: @retroactive UIGestureRecognizerDelegate {
    override open func viewDidLoad() {
        super.viewDidLoad()
        interactivePopGestureRecognizer?.delegate = self
    }

    public func gestureRecognizerShouldBegin(_ gesture: UIGestureRecognizer) -> Bool {
        guard gesture === interactivePopGestureRecognizer else { return true }
        guard viewControllers.count > 1, transitionCoordinator == nil else { return false }
        guard let ask = BackGesture.asking.last?.action else { return true }
        // La pantalla de arriba tiene algo a medias: decide ella, como con su flecha.
        letGoOfTouch(gesture)
        DispatchQueue.main.async(execute: ask)
        return false
    }

    /// Sin volver, el mismo dedo seguiría contando como un toque en lo que tenía debajo: abría el dibujo por detrás de la pregunta.
    private func letGoOfTouch(_ gesture: UIGestureRecognizer) {
        var under = view.hitTest(gesture.location(in: view), with: nil)
        while let touched = under {
            for other in touched.gestureRecognizers ?? [] where other !== gesture && other.isEnabled {
                other.isEnabled = false
                other.isEnabled = true
            }
            under = touched === view ? nil : touched.superview
        }
    }

    /// Mapas, listas y filas de chips esperan a saber si el dedo ha salido del borde.
    public func gestureRecognizer(_ gesture: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
        gesture === interactivePopGestureRecognizer && viewControllers.count > 1
    }
}

@MainActor
enum BackGesture {
    fileprivate(set) static var asking: [(id: UUID, action: () -> Void)] = []
}

private struct AsksBeforeLeaving: ViewModifier {
    let action: () -> Void
    @State private var id = UUID()
    func body(content: Content) -> some View {
        content
            .onAppear { BackGesture.asking.append((id, action)) }
            .onDisappear { BackGesture.asking.removeAll { $0.id == id } }
    }
}

/// Un formulario con algo escrito: ni la flecha, ni el gesto de volver, ni deslizar la hoja se lo llevan sin preguntar.
private struct DiscardGuard: ViewModifier {
    let changed: Bool
    let locked: Bool
    @Binding var asking: Bool
    let leave: () -> Void
    @State private var id = UUID()
    @State private var visible = false
    @State private var leaving = false

    func body(content: Content) -> some View {
        content
            .onAppear { visible = true; guardGesture(changed) }
            .onChange(of: changed) { _, now in if visible { guardGesture(now) } }
            .onDisappear { visible = false; guardGesture(false) }
            .interactiveDismissDisabled(changed || locked)
            // Se sale cuando la pregunta ya se ha cerrado: iOS descarta dos cierres a la vez.
            .sheet(isPresented: $asking, onDismiss: { if leaving { leaving = false; leave() } }) {
                ConfirmSheet(title: L("pp_discard_title"), text: L("fl_unsaved_note"), confirm: L("pr_discard")) { leaving = true }
            }
    }

    private func guardGesture(_ on: Bool) {
        BackGesture.asking.removeAll { $0.id == id }
        if on { BackGesture.asking.append((id, { asking = true })) }
    }
}

extension View {
    /// Con `changed`, salir pregunta antes. La flecha de la pantalla pone `asking`; `locked` tampoco deja cerrar la hoja deslizando.
    func confirmsDiscard(_ changed: Bool, asking: Binding<Bool>, locked: Bool = false, leave: @escaping () -> Void) -> some View {
        modifier(DiscardGuard(changed: changed, locked: locked, asking: asking, leave: leave))
    }

    /// Página entera que sube desde abajo y se quita deslizando hacia abajo, como las del sistema. Va dentro de un `.sheet`.
    func risen() -> some View {
        presentationDetents([.large]).presentationDragIndicator(.visible).presentationCornerRadius(24).presentationBackground(Cumbre.bg)
    }

    /// El gesto de volver hace esto en vez de cerrar la pantalla: lo mismo que su flecha (preguntar, dar un paso atrás…).
    func onBackGesture(_ action: @escaping () -> Void) -> some View { modifier(AsksBeforeLeaving(action: action)) }
}
