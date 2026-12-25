import Shared
import SwiftUI
import UIKit

/// Lo que la guía pide a la escuela.
struct GuideActions {
    /// Línea (si se sabe) y piedra.
    let onOpen: (String?, String) -> Void
    let onShowOnMap: (String) -> Void
    let onDirections: (String) -> Void
    let onGrade: () -> Void
    let onTick: (LineSearchHit) -> Void
    let onProject: (LineSearchHit) -> Void
}

/// ✓ relleno = hecha · ◐ = proyecto · hueco = sin hacer. Tocar la apunta o, si ya está hecha, pregunta qué hacer con ella.
/// Mantener pulsado = marcarla o quitarla como proyecto.
struct TickButton: View {
    let hit: LineSearchHit
    @ObservedObject var model: SchoolBlocksExplorerModel
    let actions: GuideActions

    var body: some View {
        let id = hit.lineId ?? ""
        let done = model.doneIds.contains(id)
        let project = !done && model.projectIds.contains(id)
        ZStack {
            Circle().fill(done ? Cumbre.ok : .clear)
            Circle().strokeBorder(done ? Cumbre.ok : project ? Cumbre.warn : Cumbre.rule, lineWidth: 1.5)
            if project {
                Circle().strokeBorder(Cumbre.warn, lineWidth: 1.5)
                    .background(alignment: .leading) { Rectangle().fill(Cumbre.warn).frame(width: 7) }
                    .clipShape(Circle()).frame(width: 14, height: 14)
            } else {
                Image(systemName: "checkmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(done ? .white : Cumbre.ink2)
            }
        }
        .frame(width: 36, height: 36).contentShape(Circle())
        .onTapGesture { actions.onTick(hit) }
        .onLongPressGesture {
            guard !done else { return }
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            actions.onProject(hit)
        }
        .accessibilityElement().accessibilityAddTraits(.isButton)
        .accessibilityLabel(L(done ? "sguide_done" : project ? "sguide_project" : "sguide_mark_done"))
    }
}
