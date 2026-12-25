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
    @State private var deleting: BoulderBlockForm?
    @State private var tracing = false
    @State private var leaving = false
    @State private var unsent: StoneDraftStore.Draft?
    @Environment(\.scenePhase) private var scenePhase
    @State private var resuming = false
    @State private var typing = false

    var body: some View {
        ZStack {
            review
            if editor.drawing {
                LinesPage(editor: editor, title: editor.block.map { stoneName($0.name) } ?? L("pr_the_lines")).environment(\.colorScheme, .dark)
            }
        }
        // Sobre negro, la hora del móvil no se leería en modo claro.
        .statusBarHidden(editor.drawing)
        // Una sola hoja aunque cambie la línea: al añadir otra se queda abierta, ya con la nueva.
        .sheet(isPresented: Binding(get: { editor.openLine != nil }, set: { if !$0 { editor.closeLine() } })) {
            if let id = editor.openLine {
                StoneLineSheet(editor: editor, id: id) { gone in
                    // La hoja de la línea tiene que cerrarse antes de preguntar.
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { deleting = gone }
                }
                .id(id)
            }
        }
        .sheet(item: $deleting) { line in
            ConfirmSheet(title: L("pr_delete_line"), text: L(line.existingLineId != nil ? "pr_delete_existing_note" : "pr_delete_new_note"),
                         confirm: L("pr_delete_line")) { editor.delete(line) }
        }
    }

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
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in typing = true }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in typing = false }
        .fullScreenCover(isPresented: $tracing) {
            WallTracePage(center: editor.place, context: context.filter { $0.id != editor.block?.id }) { editor.wall = $0 }
        }
        .sheet(isPresented: $leaving) {
            TwoWaySheet(title: L("pr_keep_title"), note: L("pr_keep_note"), yes: L("pr_keep"), onNo: { StoneDraftStore.clear(editor.draftKey); onClose() }) {
                StoneDraftStore.save(editor.draft, editor.draftKey)
                onClose()
            }
        }
        .sheet(isPresented: $resuming) {
            TwoWaySheet(title: L("pr_unsent_title"), note: L("pr_unsent_note"), yes: L("pr_unsent_continue"), onNo: { StoneDraftStore.clear(editor.draftKey) }) {
                if let unsent { editor.resume(unsent) }
            }
        }
        // Si el móvil cierra la app en segundo plano (una llamada, la cámara), lo hecho sigue ahí.
        .onChange(of: scenePhase) { _, phase in if phase == .background, editor.worthKeeping { StoneDraftStore.save(editor.draft, editor.draftKey) } }
        .task {
            // Al crear se elige en «Proponer» si se sigue con ella; al editar se pregunta aquí.
            guard editor.block != nil, unsent == nil, let kept = StoneDraftStore.load(editor.draftKey) else { return }
            unsent = kept
            try? await Task.sleep(nanoseconds: 400_000_000)
            resuming = true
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
            StoneDraftStore.clear(editor.draftKey)
            onSent(queued)
        }
    }
}

/// Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. `line` = por cuál se abre.
struct EditStonePage: View {
    @StateObject private var editor: StoneEditor
    let context: [CumbreMarker]
    let onClose: () -> Void
    let onSent: (Bool) -> Void

    init(block: Block, line: String?, photo: StoneShot? = nil, context: [CumbreMarker] = [], onClose: @escaping () -> Void, onSent: @escaping (Bool) -> Void) {
        _editor = StateObject(wrappedValue: StoneEditor(editing: block, line: line, photo: photo?.image, aspect: photo?.aspect))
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
