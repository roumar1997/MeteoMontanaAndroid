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
                PhotoLinesPage(editor: editor, title: photoTitle, typing: typing, onBack: back).id(editor.face)
            }
            if editor.stage == .draw {
                LinesPage(editor: editor, title: photoTitle).environment(\.colorScheme, .dark).hidesFloatingChrome()
            }
        }
        // Sobre negro, la hora del móvil no se leería en modo claro.
        .statusBarHidden(editor.stage == .draw)
        .onBackGesture { back() }
        .modifier(StoneDraftKeeper(editor: editor, finished: $finished, leaving: $leaving, onClose: onClose))
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in typing = true }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in typing = false }
    }

    private var photoTitle: String {
        editor.faces.count > 1 ? L("pr_photo_of", editor.face + 1, editor.faces.count) : editor.block.map { stoneName($0.name) } ?? L("pr_the_lines")
    }

    /// La flecha y el gesto: de dibujar a las líneas, de ellas a la foto de antes o al repaso y, sin nada detrás, fuera.
    private func back() { if !editor.back() { leave() } }

    private var title: String {
        guard let block = editor.block else { return L("pr_review_new") }
        return editor.changed ? L("pr_review_edit") : L("pr_edit_stone", stoneName(block.name))
    }

    private var review: some View {
        FullPage(title: title, onClose: leave) {
            EmptyView()
        } content: {
            StoneFacesCard(editor: editor)
            StoneLinesCard(editor: editor)
            if let onChangePlace {
                PageCard { PlaceRow(at: editor.place, onChange: onChangePlace) }
            }
            StoneKindCard(editor: editor, sectors: editor.block == nil ? sectors : [])
            StoneShapeCard(editor: editor) { tracing = true }
            if editor.block == nil { StoneAspectPicker(editor: editor) }
        } footer: {
            // Escribiendo, el teclado deja media pantalla: ahí la guía estorba.
            if !typing { footer }
        }
        .fullScreenCover(isPresented: $tracing) {
            WallTracePage(center: editor.place, context: context.filter { $0.id != editor.block?.id }) { editor.wall = $0 }
        }
    }

    private var footer: some View {
        let problem = editor.problem
        let changed = editor.changed
        return SendFooter(sending: sending, enabled: changed && problem == nil, onSaveOffline: { run { await $0.saveForLater() } },
                          onSend: { run { await $0.send() } }) {
            if !changed { SheetNote(L("pr_no_changes")).frame(maxWidth: .infinity, alignment: .leading) }
            else if let problem, problem == .wallNotTraced || editor.guideStep == .send { SheetNote(L(problem.key)).frame(maxWidth: .infinity, alignment: .leading) }
            else { StoneGuide(step: editor.guideStep) }
        }
    }

    private func leave() { if editor.worthKeeping { leaving = true } else { onClose() } }

    private func run(_ work: @escaping (StoneSender) async -> SendResult) {
        sending.run({ await work(StoneSender(editor: editor)) }) { queued in
            finished = true
            StoneDraftStore.clear(editor.draftKey)
            onSent(queued)
        }
    }
}

/// Lo que se está haciendo no se pierde: se pregunta al salir, se guarda si se va de otra manera (otra pestaña, una llamada) y, al
/// volver a editar una piedra, se ofrece seguir.
private struct StoneDraftKeeper: ViewModifier {
    @ObservedObject var editor: StoneEditor
    @Binding var finished: Bool
    @Binding var leaving: Bool
    let onClose: () -> Void
    @State private var unsent: StoneDraftStore.Draft?
    @State private var resuming = false
    @Environment(\.scenePhase) private var scenePhase

    func body(content: Content) -> some View {
        content
            .sheet(isPresented: $leaving) {
                TwoWaySheet(title: L("pr_keep_title"), note: L("pr_keep_note"), yes: L("pr_keep"), onNo: {
                    finished = true
                    StoneDraftStore.clear(editor.draftKey)
                    onClose()
                }) {
                    keep()
                    finished = true
                    onClose()
                }
            }
            .sheet(isPresented: $resuming) {
                TwoWaySheet(title: L("pr_unsent_title"), note: L("pr_unsent_note"), yes: L("pr_unsent_continue"), onNo: { StoneDraftStore.clear(editor.draftKey) }) {
                    if let unsent { editor.resume(unsent) }
                }
            }
            // Si el móvil cierra la app en segundo plano (una llamada, la cámara), lo hecho sigue ahí.
            .onChange(of: scenePhase) { _, phase in if phase == .background { keep() } }
            .onDisappear { if !finished { keep() } }
            .task {
                // Al crear se elige en «Proponer» si se sigue con ella; al editar se pregunta aquí.
                guard editor.block != nil, unsent == nil, let kept = StoneDraftStore.load(editor.draftKey) else { return }
                unsent = kept
                try? await Task.sleep(nanoseconds: 400_000_000)
                resuming = true
            }
    }

    private func keep() { if editor.worthKeeping { StoneDraftStore.save(editor.draft, editor.draftKey) } }
}

/// Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. `line` = por cuál se abre.
struct EditStonePage: View {
    @StateObject private var editor: StoneEditor
    let context: [CumbreMarker]
    let onClose: () -> Void
    let onSent: (Bool) -> Void

    init(block: Block, line: String?, photos: [StoneShot] = [], context: [CumbreMarker] = [], onClose: @escaping () -> Void, onSent: @escaping (Bool) -> Void) {
        _editor = StateObject(wrappedValue: StoneEditor(editing: block, line: line, photos: photos))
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

/// Seguir o descartar.
private struct TwoWaySheet: View {
    let title: String
    let note: String
    let yes: String
    let onNo: () -> Void
    let onYes: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FloatingSheet(title: title) { SheetNote(note) } footer: {
            WeightedRow(spacing: 8) {
                WideButton(L("pr_discard"), look: .danger) { close(onNo) }.rowWeight(1)
                WideButton(yes) { close(onYes) }.rowWeight(1.4)
            }
        }
    }

    /// La página de debajo no puede cerrarse mientras se cierra esta hoja.
    private func close(_ then: @escaping () -> Void) {
        dismiss()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: then)
    }
}
