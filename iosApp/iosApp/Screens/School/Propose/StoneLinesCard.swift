import Shared
import SwiftUI

/// Las líneas de la foto elegida. Solo una abierta a la vez: con todas desplegadas, llegar a la quinta es un viaje.
struct StoneLinesCard: View {
    @ObservedObject var editor: StoneEditor
    @State private var deleting: BoulderBlockForm?

    var body: some View {
        let lines = editor.faces[editor.face].blocks
        PageCard(L(editor.faces.count > 1 ? "pr_lines_of_photo" : "pr_lines")) {
            if editor.isWall, lines.count > 1 { SheetNote(L(editor.descending ? "pr_numbered_rtl" : "pr_numbered_ltr")) }
            ForEach(Array(lines.enumerated()), id: \.element.id) { i, line in
                if line.id == editor.openLine {
                    StoneLineForm(number: editor.number(i), line: binding(line), onClose: { editor.openLine = nil },
                                  // Una línea que ya está publicada tiene detrás el diario de la gente: borrarla se confirma.
                                  onDelete: { if line.isBlank { editor.delete(line) } else { deleting = line } },
                                  onUp: i > 0 ? { move(i, -1) } : nil, onDown: i < lines.count - 1 ? { move(i, 1) } : nil)
                } else {
                    StoneLineSummary(number: editor.number(i), line: line, hasPhoto: editor.faces[editor.face].hasPhoto) { editor.openLine = line.id }
                    if i < lines.count - 1, lines[i + 1].id != editor.openLine { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                }
            }
            WideButton(L("pr_add_line"), look: .soft, icon: "plus") { editor.addLine() }
        }
        .sheet(item: $deleting) { line in
            ConfirmSheet(title: L("pr_delete_line"), text: L(line.existingLineId != nil ? "pr_delete_existing_note" : "pr_delete_new_note"),
                         confirm: L("pr_delete_line")) { editor.delete(line) }
        }
    }

    private func move(_ i: Int, _ step: Int) { editor.faces[editor.face].blocks.swapAt(i, i + step) }

    /// Por su id y no por su posición: al borrar o mover, un campo aún enfocado escribiría en otra línea.
    private func binding(_ line: BoulderBlockForm) -> Binding<BoulderBlockForm> {
        Binding(get: { editor.faces.lazy.flatMap(\.blocks).first { $0.id == line.id } ?? line }, set: { new in
            for f in editor.faces.indices { if let i = editor.faces[f].blocks.firstIndex(where: { $0.id == line.id }) { editor.faces[f].blocks[i] = new } }
        })
    }
}

/// Línea plegada: número, nombre, salida, si está dibujada y su grado. Tocarla la abre.
struct StoneLineSummary: View {
    let number: Int
    let line: BoulderBlockForm
    let hasPhoto: Bool
    let onOpen: () -> Void

    var body: some View {
        let drawn = line.line.count >= 2
        let facts = [line.variant.trimmingCharacters(in: .whitespaces), startTypeLabel(line.startType) ?? "", hasPhoto ? L(drawn ? "pr_drawn" : "pr_not_drawn") : ""]
            .filter { !$0.isEmpty }
        let name = line.name.trimmingCharacters(in: .whitespaces)
        Button(action: onOpen) {
            HStack(spacing: 10) {
                LineNumber(number: number, grade: line.grade)
                VStack(alignment: .leading, spacing: 2) {
                    Text(name.isEmpty ? L("fl_unnamed") : name).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    if !facts.isEmpty { Text(facts.joined(separator: " · ")).font(.system(size: 12.5)).foregroundStyle(drawn ? Cumbre.ok : Cumbre.ink2) }
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if let grade = line.grade { GradePill(grade: grade) }
                Image(systemName: "chevron.down").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2)
            }
            .frame(minHeight: 50).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityHint(L("pr_edit_line"))
    }
}

/// Línea abierta: todos sus datos.
struct StoneLineForm: View {
    let number: Int
    @Binding var line: BoulderBlockForm
    let onClose: () -> Void
    /// nil = no se puede borrar.
    let onDelete: (() -> Void)?
    var onUp: (() -> Void)?
    var onDown: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 0) {
                LineNumber(number: number, grade: line.grade)
                Text(L(line.existingLineId == nil ? "pr_line_new" : "pr_line_existing")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                    .padding(.leading, 10).frame(maxWidth: .infinity, alignment: .leading)
                if let onUp { icon("chevron.up", "pr_move_up", action: onUp) }
                if let onDown { icon("chevron.down", "pr_move_down", action: onDown) }
                if let onDelete { icon("trash", "pr_delete_line", tint: Cumbre.bad, action: onDelete) }
            }
            SheetField(L("pr_line_name"), text: $line.name)
            FieldLabel(L("pr_grade"))
            GradePicker(selected: $line.grade)
            FieldLabel(L("pr_start"))
            FlowLayoutView(spacing: 6) {
                ForEach(START_TYPES, id: \.self) { code in
                    ChoicePill(startTypeLabel(code) ?? code, line.startType == code) { line.startType = line.startType == code ? nil : code }
                }
            }
            FieldLabel(L("pr_variant"))
            SheetField(L("pr_variant_hint"), text: Binding(get: { line.variant }, set: { line.variant = String($0.prefix(60)) }))
            FieldLabel(L("pr_description"))
            SheetField(L("pr_description_hint"), text: $line.descriptionText, maxLines: 5)
            WideButton(L("pr_line_ready"), look: .soft, action: onClose).padding(.top, 6)
        }
        .padding(10).background(Cumbre.bg, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private func icon(_ name: String, _ key: String, tint: Color = Cumbre.ink2, action: @escaping () -> Void) -> some View {
        FloatingHeaderIcon(icon: name, label: L(key), tint: tint, action: action).frame(width: 44)
    }
}

/// Todos los grados a la vista, con el color de su dificultad. Tocando dos queda «7A/7A+».
struct GradePicker: View {
    @Binding var selected: String?

    var body: some View {
        FlowLayoutView(spacing: 5) {
            ForEach(BOULDER_GRADES, id: \.self) { g in
                let on = GradeRangeUI.contains(selected, g)
                let easy = GradeColor.style(g).dark
                let color = GradeColor.chip(g)
                let shape = RoundedRectangle(cornerRadius: 9, style: .continuous)
                Button { selected = GradeRangeUI.toggle(selected, g) } label: {
                    Text(g.uppercased()).font(.system(size: 14, weight: .medium)).foregroundStyle(on ? (easy ? .black : .white) : Cumbre.ink)
                        .padding(.horizontal, 6).frame(minWidth: 42, minHeight: 36).background(color.opacity(on ? 1 : 0.16), in: shape)
                        .overlay(shape.strokeBorder(on ? Cumbre.ink : easy ? Cumbre.rule : color.opacity(0.55), lineWidth: on ? 2 : 1)).contentShape(shape)
                }
                .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
            }
        }
    }
}
