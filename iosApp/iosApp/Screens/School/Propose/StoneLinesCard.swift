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
                                 change: editor.block == nil ? nil : lineChange(editor.before(line), line), onOpen: { editor.show(line.id) })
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

/// Una línea en una fila: número, nombre, salida, si está dibujada y su grado. Tocarla la abre; en la lista que se despliega,
/// `expanded` dice si lo está, `onDelete` la borra desde aquí y con `name` el nombre se escribe en su sitio al desplegarla.
struct StoneLineSummary: View {
    let number: Int
    let line: BoulderBlockForm
    let hasPhoto: Bool
    var change: String?
    var expanded: Bool?
    var onDelete: (() -> Void)?
    var name: Binding<String>?
    let onOpen: () -> Void
    @FocusState private var naming: Bool

    var body: some View {
        HStack(spacing: 0) {
            HStack(spacing: 10) {
                LineNumber(number: number, grade: line.grade)
                VStack(alignment: .leading, spacing: 2) {
                    title
                    facts
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if let grade = line.grade { GradePill(grade: grade) }
                if onDelete == nil { arrow }
            }
            .frame(minHeight: 50).contentShape(Rectangle())
            // Escribiendo el nombre, tocar la fila la plegaría a mitad: se pliega con la flecha.
            .gesture(TapGesture().onEnded { onOpen() }, including: writing ? .subviews : .all)
            .accessibilityElement(children: writing ? .contain : .combine).accessibilityAddTraits(writing ? [] : .isButton)
            .accessibilityHint(L("pr_edit_line")).accessibilityAction { onOpen() }
            if let onDelete {
                FloatingHeaderIcon(icon: "trash", label: L("pr_delete_line"), tint: Cumbre.bad, action: onDelete).frame(width: 44)
                Button(action: onOpen) { arrow.frame(minWidth: 20, minHeight: 50).contentShape(Rectangle()) }.buttonStyle(.plain).accessibilityHidden(true)
            }
        }
    }

    private var writing: Bool { expanded == true && name != nil }

    /// El nombre se escribe donde se lee; la raya dice que se puede tocar. Tocarlo plegado es querer escribirlo.
    @ViewBuilder private var title: some View {
        let shown = line.name.trimmingCharacters(in: .whitespaces)
        if writing, let name {
            TextField("", text: name.limited { ProposalTextLimits.shared.name(text: $0) }, prompt: Text(L("pp_line_name")).foregroundStyle(Cumbre.ink3))
                .font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).textInputAutocapitalization(.sentences).autocorrectionDisabled().submitLabel(.done)
                .focused($naming).padding(.top, 8).padding(.bottom, 5).padding(.trailing, 4)
                .overlay(alignment: .bottom) { Rectangle().fill(Cumbre.terra).frame(height: 1) }
        } else {
            let text = Text(shown.isEmpty ? L("fl_unnamed") : shown).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
            if name == nil { text } else {
                text.contentShape(Rectangle()).onTapGesture {
                    onOpen()
                    // Un instante: el campo todavía no está puesto.
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { naming = true }
                }
            }
        }
    }

    @ViewBuilder private var facts: some View {
        let drawn = line.line.count >= 2
        let known = [line.variant.trimmingCharacters(in: .whitespaces), startTypeLabel(line.startType) ?? "", hasPhoto ? L(drawn ? "pr_drawn" : "pr_not_drawn") : ""]
            .filter { !$0.isEmpty }
        if !known.isEmpty { Text(known.joined(separator: " · ")).font(.system(size: 12.5)).foregroundStyle(drawn ? Cumbre.ok : Cumbre.ink2) }
        if let change { Text(change).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra) }
    }

    private var arrow: some View {
        Image(systemName: expanded.map { $0 ? "chevron.up" : "chevron.down" } ?? "chevron.right").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2)
    }
}

/// Los datos de una línea: lo que hace falta delante y lo demás, plegado. El nombre se escribe arriba, en la propia fila, salvo que
/// no la haya (`withName`, en el panel de administración).
struct StoneLineForm: View {
    @Binding var line: BoulderBlockForm
    /// nil = no se puede borrar.
    let onDelete: (() -> Void)?
    var withName = false
    var onUp: (() -> Void)?
    var onDown: (() -> Void)?
    @State private var more: Bool

    init(line: Binding<BoulderBlockForm>, onDelete: (() -> Void)?, withName: Bool = false, onUp: (() -> Void)? = nil, onDown: (() -> Void)? = nil) {
        _line = line
        self.withName = withName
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
            if withName {
                FieldLabel(L("pr_name_optional"))
                SheetField(L("pp_line_name"), text: $line.name.limited { ProposalTextLimits.shared.name(text: $0) }).autocorrectionDisabled()
            }
            if more {
                FieldLabel(L("pr_variant"))
                SheetField(L("pr_variant_hint"), text: Binding(get: { line.variant }, set: { line.variant = String($0.prefix(60)) }))
                FieldLabel(L("pr_description"))
                SheetField(L("pr_description_hint"), text: $line.descriptionText.limited { ProposalTextLimits.shared.lineDescription(text: $0) }, maxLines: 5)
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
