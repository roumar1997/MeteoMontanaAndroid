import Shared
import SwiftUI

/// Una piedra nueva o una que se edita: fotos, líneas, sector, forma y orientación. Gemela de `StoneEditorPages.kt`.
struct StoneEditorPage: View {
    @ObservedObject var editor: StoneEditor
    /// Los de la escuela; solo se eligen al crear la piedra.
    var sectors: [Block] = []
    /// Lo que ya hay en el mapa, para orientarse al trazar el muro.
    var context: [CumbreMarker] = []
    /// Volver al mapa a cambiar el sitio, sin perder nada. Solo al crearla.
    var onChangePlace: (() -> Void)?
    /// Volver a la hoja de las fotos a añadir otra, sin perder nada. Solo al crearla.
    var onBackToPhotos: (() -> Void)?
    let onClose: () -> Void
    /// `true` = guardada en el móvil hasta que haya cobertura.
    let onSent: (Bool) -> Void

    @StateObject private var sending = ProposalSending()
    /// Enviada, descartada o ya guardada al salir: lo que quede en la página no se vuelve a guardar.
    @State private var finished = false
    @State private var tracing = false
    @State private var leaving = false
    @State private var typing = false

    var body: some View {
        ZStack {
            if editor.stage == .review { review } else {
                // Cada foto empieza por arriba.
                PhotoLinesPage(editor: editor, title: photoTitle, typing: typing, onKeep: keep, onBack: back).id(editor.face)
            }
            if editor.stage == .draw {
                LinesPage(editor: editor, title: photoTitle).hidesFloatingChrome()
            }
        }
        .onBackGesture { back() }
        .modifier(StoneDraftKeeper(editor: editor, finished: $finished, leaving: $leaving, onBackToPhotos: onBackToPhotos, onClose: onClose))
        // Al pasar de escribir a dibujar (o a otra foto) el teclado se quedaba puesto y la foto salía diminuta.
        .onChange(of: editor.stage) { _, _ in hideKeyboard() }
        .onChange(of: editor.face) { _, _ in hideKeyboard() }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in typing = true }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in typing = false }
    }

    private var photoTitle: String {
        editor.faces.count > 1 ? L("pr_photo_of", editor.face + 1, editor.faces.count) : editor.block.map { stoneName($0.name) } ?? L("pr_the_lines")
    }

    /// La flecha y el gesto: de dibujar a las líneas, de ellas a la foto de antes o al repaso y, sin nada detrás, fuera.
    private func back() { if !editor.back() { leave() } }

    /// «Guardar»: se queda a medias en «Mis propuestas» y se sale. nil = no hay nada que guardar.
    private var keep: (() -> Void)? {
        guard !sending.busy, editor.unsent == nil, editor.block == nil || editor.changed else { return nil }
        return { if editor.keepAndTell() { finished = true; onClose() } }
    }

    private var title: String {
        guard let block = editor.block else { return L("pr_review_new") }
        return editor.changed ? L("pr_review_edit") : L("pr_edit_stone", stoneName(block.name))
    }

    private var review: some View {
        FullPage(title: title, onClose: leave) {
            if let keep { KeepButton(action: keep) }
        } content: {
            // Lo primero: debajo de las fotos y las líneas no se veía y se olvidaba.
            MoreCard(title: L(editor.block == nil ? "pp_more" : "pp_more_edit"), facts: facts, mustOpen: editor.problem == .wallNotTraced) {
                StoneKindCard(editor: editor, sectors: editor.block == nil ? sectors : [])
                if editor.block == nil { StoneAspectPicker(editor: editor) }
                StoneShapeCard(editor: editor) { tracing = true }
            }
            StoneFacesCard(editor: editor)
            StoneLinesCard(editor: editor)
            if let onChangePlace {
                PageCard { PlaceRow(at: editor.place, onChange: onChangePlace) }
            }
        } footer: {
            // Escribiendo, el teclado deja media pantalla: ahí la guía estorba.
            if !typing { footer }
        }
        .fullScreenCover(isPresented: $tracing) {
            WallTracePage(center: editor.place, context: context.filter { $0.id != editor.block?.id }) { editor.wall = $0 }
        }
    }

    private var facts: [String] {
        let sector = sectors.first { $0.id == editor.sectorId }?.placeName
        var known = [L(editor.discipline == "ROUTE" ? "pr_style_route" : "pr_style_boulder")]
        if editor.block == nil {
            if let sector { known.append(sector) }
            known.append(editor.orientation.map(aspectLabel) ?? L("pp_no_aspect"))
        }
        return known + [L(editor.isWall ? "pr_shape_wall" : "pr_shape_stone")]
    }

    private var footer: some View {
        let problem = editor.problem
        let changed = editor.changed
        return SendFooter(sending: sending, enabled: changed && problem == nil, onSend: send) {
            if !changed { SheetNote(L("pr_no_changes")).frame(maxWidth: .infinity, alignment: .leading) }
            else if let problem { SheetNote(L(problem.key)).frame(maxWidth: .infinity, alignment: .leading) }
            else if editor.faces.count > 1, let undrawn = editor.undrawnNote { SheetNote(undrawn).frame(maxWidth: .infinity, alignment: .leading) }
            // Con todo puesto solo hace falta «Enviar»: la guía se comía media pantalla.
            else if editor.guideStep != .send { StoneGuide(step: editor.guideStep) }
        }
    }

    private func leave() {
        // Sin haber contestado aún qué hacer con lo de otro día, salir no toca nada.
        if editor.unsent != nil { finished = true; return onClose() }
        if editor.worthKeeping { leaving = true } else { onClose() }
    }

    private func send() {
        sending.run({ await StoneSender(editor: editor).send() }) { queued in
            finished = true
            // Aunque ya se haya salido de aquí: lo enviado no puede quedarse también a medias.
            StoneDraftStore.clear(editor.draftKey)
            onSent(queued)
        }
    }
}

/// Suave, para no confundirlo con «Enviar».
struct KeepButton: View {
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(L("pr_keep")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
                .padding(.horizontal, 16).padding(.vertical, 9).frame(minHeight: 38).background(Cumbre.softTerra, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// Lo que no son fotos ni líneas, recogido en una fila que dice cómo está. Se abre sola si ahí falta algo para poder enviar.
private struct MoreCard<Content: View>: View {
    let title: String
    let facts: [String]
    let mustOpen: Bool
    @ViewBuilder let content: () -> Content
    @State private var open = false

    var body: some View {
        let shown = open || mustOpen
        VStack(spacing: 8) {
            Button { open.toggle() } label: {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(title).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        Text(facts.joined(separator: " · ")).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                    }
                    .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: shown ? "chevron.up" : "chevron.down").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2)
                }
                .padding(14).floatingCard().contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if shown { content() }
        }
    }
}

/// Lo que se está haciendo no se pierde: se pregunta al salir, se guarda si se va de otra manera (otra pestaña, una llamada) y, al
/// volver a editar una piedra, se ofrece seguir.
private struct StoneDraftKeeper: ViewModifier {
    @ObservedObject var editor: StoneEditor
    @Binding var finished: Bool
    @Binding var leaving: Bool
    let onBackToPhotos: (() -> Void)?
    let onClose: () -> Void
    @State private var asking = false
    /// Lo contestado en la hoja: se hace cuando ya se ha ido, que la página de debajo no puede cerrarse a la vez.
    @State private var answer: Bool?
    @State private var goingBack = false
    @Environment(\.scenePhase) private var scenePhase

    func body(content: Content) -> some View {
        content
            .sheet(isPresented: $leaving, onDismiss: left) {
                TwoWaySheet(title: L(onBackToPhotos == nil ? "pr_keep_title" : "pr_back_title"), note: L(onBackToPhotos == nil ? "pr_keep_note" : "pr_back_note"),
                            yes: L("pr_keep"), onBack: onBackToPhotos == nil ? nil : { goingBack = true }) { answer = $0 }
            }
            .sheet(isPresented: $asking, onDismiss: asked) {
                TwoWaySheet(title: L("pr_unsent_title"), note: L("pr_unsent_note"), yes: L("pr_unsent_continue")) { answer = $0 }
            }
            // Si el móvil cierra la app en segundo plano (una llamada, la cámara), lo hecho sigue ahí.
            .onChange(of: scenePhase) { _, phase in if phase == .background, !finished { editor.autosave() } }
            .onDisappear { if !finished { editor.autosave() } }
            .task {
                guard editor.unsent != nil else { return }
                // La página todavía está entrando.
                await Presenting.free()
                if editor.unsent != nil { asking = true }
            }
    }

    private func left() {
        if goingBack {
            goingBack = false
            onBackToPhotos?()
            return
        }
        guard let keep = answer else { return }
        answer = nil
        if keep { guard editor.keepAndTell() else { return } } else { StoneDraftStore.clear(editor.draftKey) }
        finished = true
        onClose()
    }

    private func asked() {
        // Cerrarla sin contestar es no entrar: lo guardado sigue como estaba.
        guard let keep = answer else { finished = true; return onClose() }
        answer = nil
        editor.answer(keepUnsent: keep)
    }
}

private extension StoneEditor {
    /// Guarda y lo dice. Si no se ha podido, no se sale: lo escrito sigue delante.
    func keepAndTell() -> Bool {
        guard keep() else {
            ErrorPresenter.shared.show(L(hasNewPhotos ? "pp_not_saved_photo" : "pp_not_saved"))
            return false
        }
        ErrorPresenter.shared.show(L("pp_saved"), error: false)
        return true
    }
}

/// Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. `line` = por cuál se abre.
struct EditStonePage: View {
    @StateObject private var editor: StoneEditor
    let context: [CumbreMarker]
    let onClose: () -> Void
    let onSent: (Bool) -> Void

    init(block: Block, schoolName: String? = nil, line: String?, photos: [StoneShot] = [], resuming: Bool = false, context: [CumbreMarker] = [], onClose: @escaping () -> Void, onSent: @escaping (Bool) -> Void) {
        _editor = StateObject(wrappedValue: StoneEditor(editing: block, schoolName: schoolName, line: line, photos: photos, resuming: resuming))
        self.context = context
        self.onClose = onClose
        self.onSent = onSent
    }

    var body: some View { StoneEditorPage(editor: editor, context: context, onClose: onClose, onSent: onSent) }
}

private extension StoneProblem {
    var key: String {
        switch self {
        case .noLines: return "pr_problem_no_lines"
        case .photoWithoutLines: return "pr_problem_photo"
        case .wallNotTraced: return "pr_problem_wall"
        }
    }
}

/// Lo siguiente que falta, en cuatro pasos.
private struct StoneGuide: View {
    let step: StoneGuideStep
    var body: some View {
        let key = ["photo", "data", "draw", "send"][step.rawValue]
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 4) {
                ForEach(StoneGuideStep.allCases, id: \.self) { s in Capsule().fill(s.rawValue <= step.rawValue ? Cumbre.terra : Cumbre.rule).frame(height: 4) }
            }
            Text(L("propose_guide_\(key)_title") + ". " + L("propose_guide_\(key)_body")).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Seguir o descartar; `onBack` = además, volver al paso de antes.
private struct TwoWaySheet: View {
    let title: String
    let note: String
    let yes: String
    var onBack: (() -> Void)?
    let onAnswer: (Bool) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FloatingSheet(title: title) { SheetNote(note) } footer: {
            VStack(spacing: 8) {
                if let onBack { WideButton(L("pr_back_to_photos"), icon: "chevron.left") { onBack(); dismiss() } }
                WeightedRow(spacing: 8) {
                    WideButton(L("pr_discard"), look: .danger) { onAnswer(false); dismiss() }.rowWeight(1)
                    WideButton(yes, look: onBack == nil ? .primary : .soft) { onAnswer(true); dismiss() }.rowWeight(1.4)
                }
            }
        }
    }
}
