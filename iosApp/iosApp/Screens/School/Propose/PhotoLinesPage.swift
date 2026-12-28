import Shared
import SwiftUI

/// Las líneas de una foto, antes de dibujarlas: se ven todas en una lista y se despliega la que se quiera rellenar o corregir.
/// Es la misma página al ir foto a foto que al volver a una desde el repaso. Gemela de `PhotoLinesPage.kt`.
struct PhotoLinesPage: View {
    @ObservedObject var editor: StoneEditor
    let title: String
    /// El teclado deja media pantalla: el pie se queda en una fila.
    let typing: Bool
    /// Dejarla a medias; nil = no hay nada que guardar.
    let onKeep: (() -> Void)?
    let onBack: () -> Void
    @State private var deleting: BoulderBlockForm?

    var body: some View {
        ScrollViewReader { proxy in
            FullPage(title: title, onClose: onBack) {
                if let onKeep { KeepButton(action: onKeep) }
            } content: {
                if editor.faces.count > 1 { chooser } else if editor.faces[editor.face].hasPhoto { photo }
                list
            } footer: {
                footer
            }
            // Al desplegar una fila la página se desliza hasta ella: la nueva va la última y quedaría por debajo del borde.
            .onChange(of: editor.openLine) { _, id in
                guard let id, id != editor.faces[editor.face].blocks.first?.id else { return }
                // Un instante: la fila todavía no mide lo que va a medir.
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { withAnimation { proxy.scrollTo(id, anchor: .top) } }
            }
        }
        .sheet(item: $deleting) { line in
            ConfirmSheet(title: L("pr_delete_line"), text: L(line.existingLineId != nil ? "pr_delete_existing_note" : "pr_delete_new_note"),
                         confirm: L("pr_delete_line")) { editor.delete(line) }
        }
    }

    /// Con varias fotos se elige aquí cuál se rellena y se dibuja, sin tener que ir en orden.
    private var chooser: some View {
        PageCard {
            FaceStrip(faces: editor.faces, selected: editor.face, onSelect: { editor.visit(face: $0) }) { EmptyView() }
            SheetNote(editor.undrawnNote ?? L("pr_all_drawn")).frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var photo: some View {
        let face = editor.faces[editor.face]
        return PageCard {
            HStack(spacing: 12) {
                Color.clear.frame(width: 84, height: 84)
                    .overlay {
                        if let taken = face.photo { Image(uiImage: taken).resizable().scaledToFill().allowsHitTesting(false) }
                        else if let path = face.existingPhoto { PhotoFill(path: path, maxPixel: 280) }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous)).accessibilityHidden(true)
                Text(L("pr_photo_lines_note")).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    private var list: some View {
        let face = editor.faces[editor.face]
        return PageCard(L(editor.faces.count > 1 ? "pr_lines_of_photo" : "pr_lines")) {
            ForEach(Array(face.blocks.enumerated()), id: \.element.id) { i, line in
                row(line, i, of: face)
            }
        }
    }

    private func row(_ line: BoulderBlockForm, _ i: Int, of face: BoulderFaceForm) -> some View {
        let open = editor.openLine == line.id
        let last = i == face.blocks.count - 1
        return VStack(alignment: .leading, spacing: 8) {
            StoneLineSummary(number: editor.number(i), line: line, hasPhoto: face.hasPhoto,
                             change: editor.block == nil ? nil : lineChange(editor.before(line), line), expanded: open,
                             // Una línea que ya está publicada tiene detrás el diario de la gente: borrarla se confirma.
                             onDelete: { if line.isBlank { editor.delete(line) } else { deleting = line } },
                             name: binding(line).name) { editor.toggle(line.id) }
            if open {
                StoneLineForm(line: binding(line), onDelete: nil, onUp: i > 0 ? { move(i, -1) } : nil, onDown: last ? nil : { move(i, 1) })
                    .padding(.bottom, 12)
            }
            if !last { Rectangle().fill(Cumbre.rule).frame(height: 1) }
        }
        .id(line.id)
    }

    /// Siempre a la vista: otra línea, dibujar las que falten y seguir. Lo que toca va en terra.
    private var footer: some View {
        let face = editor.faces[editor.face]
        let undrawn = face.hasPhoto ? face.blocks.indices.filter { face.blocks[$0].line.count < 2 } : []
        let onward = L(editor.next.key)
        return VStack(spacing: 8) {
            WeightedRow(spacing: 8) {
                WideButton(L("pr_another_line"), look: .soft, enabled: !face.blocks.contains { $0.id == editor.openLine && $0.isBlank }, icon: "plus") { editor.another() }
                    .rowWeight(1)
                if let first = undrawn.first {
                    WideButton(drawLabel(undrawn, of: face), icon: "pencil") { editor.draw(face.blocks[first].id) }.rowWeight(1.2)
                } else {
                    WideButton(onward) { editor.advance() }.rowWeight(1.2)
                }
            }
            if !undrawn.isEmpty, !typing { WideButton(onward, look: .soft) { editor.advance() } }
        }
    }

    private func drawLabel(_ undrawn: [Int], of face: BoulderFaceForm) -> String {
        if undrawn.count > 1 { return L("pr_draw_all", undrawn.count) }
        return face.blocks.count > 1 ? L("pr_draw_next", editor.number(undrawn[0])) : L("pr_draw_it")
    }

    private func move(_ i: Int, _ step: Int) { editor.faces[editor.face].blocks.swapAt(i, i + step) }

    /// Por su id y no por su posición: al borrar o mover, un campo aún enfocado escribiría en otra línea.
    private func binding(_ line: BoulderBlockForm) -> Binding<BoulderBlockForm> {
        Binding(get: { editor.faces.lazy.flatMap(\.blocks).first { $0.id == line.id } ?? line }, set: { new in
            for f in editor.faces.indices { if let i = editor.faces[f].blocks.firstIndex(where: { $0.id == line.id }) { editor.faces[f].blocks[i] = new } }
        })
    }
}

extension TourNext {
    var key: String {
        switch self {
        case .nextPhoto: return "pr_next_photo"
        case .skipPhoto: return "pr_skip_photo"
        case .review: return "pr_review"
        }
    }
}
