import Shared
import SwiftUI

/// Una piedra a medias, nueva o ya publicada, lista para enseñarla.
struct HalfDone: Identifiable {
    let key: StoneDraftStore.Key
    let title: String
    let facts: String
    let photo: RowPhoto?
    let schoolId: String?
    let schoolName: String?
    let savedAt: Date
    /// Con qué se envía; nil en cambios guardados por versiones anteriores.
    let clientKey: String?
    var id: String { (key.isEdit ? "edit:" : "new:") + key.id }
}

/// Lo que está en este móvil sin enviar. No depende del servidor: se ve también sin conexión. Gemelo de `UnsentViewModel.kt`.
@MainActor
final class UnsentModel: ObservableObject {
    @Published private(set) var waiting: [QueuedContribution] = []
    @Published private var saved: [HalfDone] = []
    private let queue = AppDependencies.shared.contributions
    private let places = AppDependencies.shared.container.queues.places

    /// Si la app se cerró justo al enviarla, está en los dos sitios: manda la que ya va de camino.
    var halfDone: [HalfDone] {
        let onTheirWay = Set(waiting.compactMap(\.clientKey))
        return saved.filter { d in d.clientKey.map { !onTheirWay.contains($0) } ?? true }
    }
    var isEmpty: Bool { halfDone.isEmpty && waiting.isEmpty }

    func watch() async {
        for await rows in queue.observe() { waiting = rows.sorted { $0.createdAt > $1.createdAt } }
    }

    func refresh() { Task { await read() } }

    private func read() async {
        var found: [HalfDone] = []
        for d in StoneDraftStore.all() {
            // Los de versiones anteriores no decían de qué escuela eran: lo sabe la copia guardada de sus piedras.
            let place = try? await places.find(schoolId: d.schoolId, blockId: d.key.isEdit ? d.key.id : nil)
            let photos = d.photos > 0 ? LP("pp_photos", d.photos) : nil
            found.append(HalfDone(
                key: d.key, title: d.key.isEdit ? changesIn(d.blockName ?? place?.blockName) : L("my_submissions_screen_v3_piedra_nueva"),
                facts: [d.key.isEdit ? nil : d.firstLine.map { "«\($0)»" }, photos].compactMap { $0 }.joined(separator: " · "),
                photo: d.photoFile.map { RowPhoto.local($0) } ?? place?.photo.map { RowPhoto.server($0) },
                schoolId: d.schoolId ?? place?.schoolId, schoolName: d.schoolName ?? place?.schoolName, savedAt: d.savedAt, clientKey: d.clientKey))
        }
        saved = found
    }

    func discard(_ d: HalfDone) {
        StoneDraftStore.clear(d.key)
        saved.removeAll { $0.id == d.id }
    }

    func retry(_ row: QueuedContribution) { Task { try? await queue.retry(id: row.id) } }
    func delete(_ row: QueuedContribution) { Task { try? await queue.delete(id: row.id) } }
}

/// «A medias» y «Esperando conexión»: lo que está en este móvil y todavía no ha llegado a nadie.
struct UnsentSections: View {
    @ObservedObject var model: UnsentModel
    let onContinue: (ProposalStop) -> Void
    @State private var discarding: HalfDone?
    @State private var deleting: Waiting?
    @State private var lost = false

    /// `QueuedContribution` es de Kotlin: aquí con identidad para la hoja.
    private struct Waiting: Identifiable { let row: QueuedContribution; var id: Int64 { row.id } }

    var body: some View {
        let half = model.halfDone
        VStack(spacing: 8) {
            if !half.isEmpty { FieldLabel(L("pp_half")) }
            ForEach(half) { halfRow($0) }
            if !model.waiting.isEmpty { FieldLabel(L("pp_waiting")) }
            ForEach(model.waiting.map { Waiting(row: $0) }) { w in waitingRow(w) }
        }
        .padding(.bottom, model.isEmpty ? 0 : 8)
        .sheet(item: $discarding) { d in
            ConfirmSheet(title: L("pp_discard_title"), text: L("pp_discard_note"), confirm: L("pr_discard")) { model.discard(d) }
        }
        .sheet(item: $deleting) { w in
            ConfirmSheet(title: L("pp_delete_title"), text: L("pp_delete_note"), confirm: L("pp_delete")) { model.delete(w.row) }
        }
        .sheet(isPresented: $lost) { FloatingSheet(title: L("pp_half")) { SheetNote(L("pp_no_school")) } }
    }

    private func halfRow(_ d: HalfDone) -> some View {
        ProposalCardRow(photo: d.photo, icon: "pencil", onOpen: {
            if let school = d.schoolId { onContinue(ProposalStop(schoolId: school, draft: d.key)) } else { lost = true }
        }) {
            RowTitle(d.title)
            if !d.facts.isEmpty { RowNote(d.facts) }
            if let school = d.schoolName { RowNote(school) }
            RowNote(L("pp_saved_at", feedRelativeTime(d.savedAt)))
        } trailing: {
            Button { discarding = d } label: {
                Image(systemName: "xmark").font(.system(size: 14, weight: .medium)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L("pr_discard"))
        }
    }

    private func waitingRow(_ w: Waiting) -> some View {
        let q = w.row
        let isLines = q.type == .lines
        let facts = [isLines ? nil : q.name.map { stoneName($0) }, q.schoolName].compactMap { $0 }.joined(separator: " · ")
        return ProposalCardRow(photo: q.photo.map { OutboxPhotos.isLocal($0) ? RowPhoto.local(OutboxPhotos.url($0)) : RowPhoto.server($0) }, icon: q.type.icon, onOpen: nil) {
            RowTitle(isLines ? changesIn(q.name) : q.type.label)
            if !facts.isEmpty { RowNote(facts) }
            if let failure = q.failure { RowNote(why(failure), color: Cumbre.bad) } else { RowNote(L("pp_waiting_note")) }
            HStack(spacing: 8) {
                if q.failure != nil { ChoicePill(L("sb_retry"), false) { model.retry(q) } }
                ChoicePill(L("pp_delete"), false) { deleting = w }
            }
            .padding(.top, 4)
        } trailing: { EmptyView() }
    }

    private func why(_ failure: QueueFailure) -> String {
        switch failure {
        case .photoLost: return L("pp_failed_photo")
        case .unreadable: return L("pp_failed_unreadable")
        default: return L("pp_failed_rejected")
        }
    }
}

/// La miniatura de una fila: un fichero de este móvil o una foto ya subida.
enum RowPhoto: Hashable { case local(URL), server(String) }

/// Una fila de «Mis propuestas»: la foto o, si no tiene, qué es.
struct ProposalCardRow<Content: View, Trailing: View>: View {
    let photo: RowPhoto?
    let icon: String
    let onOpen: (() -> Void)?
    @ViewBuilder let content: () -> Content
    @ViewBuilder let trailing: () -> Trailing

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            if let onOpen {
                Button(action: onOpen) { main.contentShape(Rectangle()) }.buttonStyle(.plain)
            } else { main }
            trailing()
        }
        .fixedSize(horizontal: false, vertical: true).padding(12).floatingCard()
    }

    private var main: some View {
        HStack(alignment: .top, spacing: 12) {
            RowThumb(photo: photo, icon: icon)
            VStack(alignment: .leading, spacing: 3, content: content)
                .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private struct RowThumb: View {
    let photo: RowPhoto?
    let icon: String
    @State private var local: UIImage?

    var body: some View {
        ZStack {
            Cumbre.softTerra
            Image(systemName: icon).font(.system(size: 20)).foregroundStyle(Cumbre.onSoftTerra)
            if case .server(let path) = photo { PhotoFill(path: path, maxPixel: 240) }
            if let local { Image(uiImage: local).resizable().scaledToFill().allowsHitTesting(false) }
        }
        .frame(width: 56, height: 56).clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous)).accessibilityHidden(true)
        .task(id: photo) {
            guard case .local(let file) = photo else { local = nil; return }
            local = await Task.detached { (try? Data(contentsOf: file)).flatMap { ImageCache.decode($0, maxPixel: 240) } }.value
        }
    }
}

struct RowTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(text).font(.system(size: 15.5, weight: .semibold)).foregroundStyle(Cumbre.ink) }
}

struct RowNote: View {
    let text: String
    let color: Color
    init(_ text: String, color: Color = Cumbre.ink2) { self.text = text; self.color = color }
    var body: some View { Text(text).font(.system(size: 13)).foregroundStyle(color) }
}
