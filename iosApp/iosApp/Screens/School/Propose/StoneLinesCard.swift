import Shared
import SwiftUI

/// Las líneas de la foto elegida: tocar una abre sus datos.
struct StoneLinesCard: View {
    @ObservedObject var editor: StoneEditor

    var body: some View {
        let lines = editor.faces[editor.face].blocks
        PageCard(L(editor.faces.count > 1 ? "pr_lines_of_photo" : "pr_lines")) {
            if editor.isWall, lines.count > 1 { SheetNote(L(editor.descending ? "pr_numbered_rtl" : "pr_numbered_ltr")) }
            ForEach(Array(lines.enumerated()), id: \.element.id) { i, line in
                StoneLineSummary(number: editor.number(i), line: line, hasPhoto: editor.faces[editor.face].hasPhoto,
                                 change: editor.block == nil ? nil : lineChange(editor.before(line), line)) { editor.openLine = line.id }
                if i < lines.count - 1 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
            }
            WideButton(L("pr_add_line"), look: .soft, icon: "plus") { editor.addLine() }
        }
    }
}

/// Qué ha cambiado en una línea de una piedra ya publicada: nueva, o cómo se llamaba y qué grado tenía. nil = igual.
func lineChange(_ before: BoulderBlockForm?, _ now: BoulderBlockForm) -> String? {
    guard let before else { return now.isBlank ? nil : L("pr_line_new") }
    func clean(_ s: String) -> String { s.trimmingCharacters(in: .whitespaces) }
    var old: [String] = []
    if clean(before.name) != clean(now.name) { old.append(clean(before.name).isEmpty ? "—" : clean(before.name)) }
    if before.grade != now.grade { old.append(before.grade?.uppercased() ?? "—") }
    return old.isEmpty ? nil : L("pr_before", old.joined(separator: " · "))
}

/// Los datos de una línea, en su hoja. Vale igual desde el repaso que dibujando.
struct StoneLineSheet: View {
    @ObservedObject var editor: StoneEditor
    let id: UUID
    /// Pedir que se confirme borrarla.
    let onDelete: (BoulderBlockForm) -> Void

    var body: some View {
        let face = editor.faces[editor.face]
        if let i = face.blocks.firstIndex(where: { $0.id == id }) {
            let line = face.blocks[i]
            FloatingSheet(title: L("pr_line_n", editor.number(i))) {
                StoneLineForm(line: binding(line),
                              // Una línea que ya está publicada tiene detrás el diario de la gente: borrarla se confirma.
                              onDelete: { if line.isBlank { editor.delete(line) } else { editor.openLine = nil; onDelete(line) } },
                              onUp: i > 0 ? { move(i, -1) } : nil, onDown: i < face.blocks.count - 1 ? { move(i, 1) } : nil)
            } footer: {
                let undrawn = face.blocks.filter { $0.line.count < 2 }
                WeightedRow(spacing: 8) {
                    // Se meten los datos de todas y se dibujan al final.
                    WideButton(L("pr_another_line"), look: .soft, icon: "plus", enabled: !line.isBlank) { editor.addLine() }.rowWeight(1)
                    if face.hasPhoto, line.line.count < 2 {
                        WideButton(undrawn.count > 1 ? L("pr_draw_all", undrawn.count) : L("pr_draw_it"), icon: "pencil") { editor.draw(undrawn.first?.id) }.rowWeight(1.2)
                    } else { WideButton(L("pr_line_ready")) { editor.closeLine() }.rowWeight(1.2) }
                }
            }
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
    var change: String?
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
                    if let change { Text(change).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra) }
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if let grade = line.grade { GradePill(grade: grade) }
                Image(systemName: "chevron.right").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2)
            }
            .frame(minHeight: 50).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityHint(L("pr_edit_line"))
    }
}

/// Los datos de una línea: lo que hace falta delante y lo demás, plegado.
struct StoneLineForm: View {
    @Binding var line: BoulderBlockForm
    /// nil = no se puede borrar.
    let onDelete: (() -> Void)?
    var onUp: (() -> Void)?
    var onDown: (() -> Void)?
    @State private var more: Bool

    init(line: Binding<BoulderBlockForm>, onDelete: (() -> Void)?, onUp: (() -> Void)? = nil, onDown: (() -> Void)? = nil) {
        _line = line
        self.onDelete = onDelete
        self.onUp = onUp
        self.onDown = onDown
        _more = State(initialValue: !line.wrappedValue.variant.isEmpty || !line.wrappedValue.descriptionText.isEmpty)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            FieldLabel(L("pr_grade"))
            GradePicker(selected: $line.grade)
            FieldLabel(L("pr_start"))
            FlowLayoutView(spacing: 6) {
                ForEach(START_TYPES, id: \.self) { code in
                    ChoicePill(startTypeLabel(code) ?? code, line.startType == code) { line.startType = line.startType == code ? nil : code }
                }
            }
            FieldLabel(L("pr_name_optional"))
            SheetField(L("pr_line_name"), text: $line.name)
            if more {
                FieldLabel(L("pr_variant"))
                SheetField(L("pr_variant_hint"), text: Binding(get: { line.variant }, set: { line.variant = String($0.prefix(60)) }))
                FieldLabel(L("pr_description"))
                SheetField(L("pr_description_hint"), text: $line.descriptionText, maxLines: 5)
            } else { WideButton(L("pr_more_data"), look: .soft, icon: "plus") { more = true }.padding(.top, 6) }
            HStack(spacing: 0) {
                Spacer(minLength: 0)
                if let onUp { icon("chevron.up", "pr_move_up", action: onUp) }
                if let onDown { icon("chevron.down", "pr_move_down", action: onDown) }
                if let onDelete { icon("trash", "pr_delete_line", tint: Cumbre.bad, action: onDelete) }
            }
        }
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
