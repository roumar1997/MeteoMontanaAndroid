import Shared
import SwiftUI

/// Baja hasta lo que se acaba de añadir a una lista que ya se veía: lo recién escrito se ve aunque la lista sea larga o esté
/// el teclado. Las filas llevan `.id` con el mismo texto que `ids`. Gemelo de `RevealNew.kt`.
private struct RevealNew: ViewModifier {
    let ids: [String]

    func body(content: Content) -> some View {
        ScrollViewReader { proxy in
            content.onChange(of: ids) { before, now in
                guard let id = JustAdded.shared.of(before: before, now: now) else { return }
                Task {
                    // La fila tiene que estar colocada para poder bajar hasta ella.
                    try? await Task.sleep(for: .milliseconds(60))
                    withAnimation { proxy.scrollTo(id, anchor: .center) }
                }
            }
        }
    }
}

extension View {
    func revealsNew(_ ids: [String]) -> some View { modifier(RevealNew(ids: ids)) }
}
