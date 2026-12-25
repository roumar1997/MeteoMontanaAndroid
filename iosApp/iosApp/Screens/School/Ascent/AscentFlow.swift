import Shared
import SwiftUI
import UIKit

/// La línea que se está apuntando o corrigiendo.
struct PendingAscent: Identifiable {
    let ref: JournalLineRef
    let lineName: String?
    let stoneName: String
    let photo: String?
    let linePath: String?
    let wasProject: Bool
    /// Lo que ya hay en el diario, si se está corrigiendo.
    let entry: JournalSession?
    var id: String { ref.lineId }

    /// La misma línea, para apuntarla otra vez.
    var again: PendingAscent {
        PendingAscent(ref: ref, lineName: lineName, stoneName: stoneName, photo: photo, linePath: linePath, wasProject: false, entry: nil)
    }
}

/// Lo elegido en la página «Hecho».
struct AscentChoice {
    /// aaaa-mm-dd.
    let day: String
    let style: StyleAttempts
    /// nil = sin voto.
    let vote: String?
    let previousVote: String?
    let publish: Bool
    let caption: String?
    let photo: UIImage?
}

/// Apuntar, corregir y quitar ascensos desde la guía y desde la ficha de la piedra. Primero el diario (el servidor solo
/// acepta el voto de grado de quien ya la tiene en él) y luego el feed y el voto.
@MainActor
final class AscentFlow: ObservableObject {
    @Published var pending: PendingAscent?
    /// Una ya hecha: primero se pregunta qué hacer con ella.
    @Published var asking: PendingAscent?
    @Published private(set) var journal: [JournalSession] = []
    /// El diario del móvil ha cambiado.
    var onChanged: () -> Void = {}

    private var container: IosDependencyContainer { AppDependencies.shared.container }

    /// true si ha llegado el diario del servidor.
    @discardableResult
    func loadJournal() async -> Bool {
        guard let fresh = try? await container.getMyJournal.invoke() else { return false }
        journal = fresh
        return true
    }

    /// El último ascenso apuntado de esa línea.
    func entry(_ lineId: String, in stone: Block?) -> JournalSession? {
        if let stone { return StoneDiary.shared.lastAscents(block: stone, journal: journal)[lineId] }
        return journal.filter { $0.status != "PROJECT" && $0.lineId == lineId }.max { $0.date < $1.date }
    }

    /// Tocar el ✓: si ya está hecha, se corrige, se repite o se quita; si no, se apunta.
    func tap(_ ascent: PendingAscent, done: Bool) {
        if done { asking = ascent } else { pending = ascent }
    }

    /// Cuántas veces está apuntada.
    func times(_ ref: JournalLineRef) -> Int {
        JournalEntries.shared.ofLine(journal: journal, schoolId: ref.schoolId, lineId: ref.lineId, viaName: ref.viaName, project: false).count
    }

    func toggleProject(_ ref: JournalLineRef, isProject: Bool) {
        Task {
            if isProject { await JournalTicker.removeProject(ref) } else { await JournalTicker.markProject(ref) }
            onChanged()
        }
    }

    func unmark(_ ref: JournalLineRef) {
        Task {
            await JournalTicker.unmarkDone(ref)
            journal.removeAll { $0.lineId == ref.lineId && $0.status != "PROJECT" }
            onChanged()
            await loadJournal()
            // Sin conexión se queda, y se puede borrar desde el feed.
            _ = try? await container.removeAscentPosts.invoke(lineId: ref.lineId)
        }
    }

    /// true si el diario lo ha guardado (o lo ha dejado en cola sin conexión).
    func save(_ a: PendingAscent, _ c: AscentChoice) async -> Bool {
        let r = a.ref
        if let entry = a.entry {
            do { try await container.editAscent.invoke(entry: entry, date: c.day, style: c.style) } catch { return false }
        } else {
            await JournalTicker.markDone(r, wasProject: a.wasProject, sessionDate: c.day == IsoDay.text(Date()) ? nil : c.day,
                                         aVista: c.style.onsight, alFlash: c.style.flash && !c.style.onsight, attempts: c.style.attempts?.intValue)
        }
        onChanged()
        if c.publish { JournalTicker.publish(r, wasProject: a.wasProject, caption: c.caption, photo: c.photo) }
        await vote(r, c)
        let said = c.publish ? "fl_ascent_saved_feed" : a.entry != nil ? "fl_ascent_changed" : "fl_ascent_saved"
        ErrorPresenter.shared.show(L(said), error: false)
        Task { await loadJournal() }
        return true
    }

    private func vote(_ r: JournalLineRef, _ c: AscentChoice) async {
        guard !r.lineId.isEmpty, c.vote != c.previousVote else { return }
        let votes = CommunityVoteStore()
        if let g = c.vote { _ = await votes.voteGrade(lineId: r.lineId, grade: g) } else { await votes.removeGrade(lineId: r.lineId) }
    }
}

/// Días como los guarda el diario.
enum IsoDay {
    private static func formatter(_ format: String) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = format
        return f
    }
    static func text(_ d: Date) -> String { formatter("yyyy-MM-dd").string(from: d) }
    static func date(_ iso: String) -> Date? { formatter("yyyy-MM-dd").date(from: String(iso.prefix(10))) }
    /// «24/12», con el año si no es este.
    static func short(_ d: Date) -> String {
        let sameYear = Calendar.current.isDate(d, equalTo: Date(), toGranularity: .year)
        return formatter(sameYear ? "d/M" : "d/M/yy").string(from: d)
    }
}

/// «Hecho ayer · al flash».
func ascentSummary(_ entry: JournalSession?) -> String {
    guard let entry, let day = IsoDay.date(entry.date) else { return L("fl_done") }
    let when = Calendar.current.isDateInToday(day) ? L("fl_done_today")
        : Calendar.current.isDateInYesterday(day) ? L("fl_done_yesterday") : L("fl_done_on", IsoDay.short(day))
    let style = entry.styleAttempts()
    let how: String?
    if style.onsight { how = L("fl_done_onsight") } else if style.flash { how = L("fl_done_flash") } else { how = style.attempts.map { LP("fl_attempts", $0.intValue) } }
    return [when, how].compactMap { $0 }.joined(separator: " · ")
}

/// Abre la página «Hecho» y la hoja de una que ya lo está.
struct AscentHost: ViewModifier {
    @ObservedObject var flow: AscentFlow
    func body(content: Content) -> some View {
        content
            .sheet(item: $flow.pending) { a in AscentPage(ascent: a, flow: flow).risen() }
            .background {
                Color.clear.sheet(item: $flow.asking) { a in DoneSheet(ascent: a, flow: flow) }
            }
    }
}

/// Tocar el ✓ de una hecha: corregirla, apuntar que se ha repetido o quitarla.
struct DoneSheet: View {
    let ascent: PendingAscent
    let flow: AscentFlow
    @State private var removing = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let times = flow.times(ascent.ref)
        if removing {
            UnmarkSheet(times: times) { flow.unmark(ascent.ref) }
        } else {
            FloatingSheet(title: ascent.lineName ?? ascent.ref.viaName,
                          subtitle: [ascentSummary(ascent.entry), times > 1 ? L("esc_times", times) : nil].compactMap { $0 }.joined(separator: " · ")) {
                SheetAction(icon: "trash", label: L("fl_ascent_remove"), tint: Cumbre.bad) { removing = true }
                if ascent.entry != nil { SheetAction(icon: "pencil", label: L("esc_done_edit")) { open(ascent) } }
                SheetAction(icon: "plus", label: L("esc_done_again")) { open(ascent.again) }
            }
        }
    }

    /// Una hoja no se abre mientras se cierra la otra.
    private func open(_ next: PendingAscent) {
        dismiss()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { flow.pending = next }
    }
}

/// Quitar borra del diario todas las veces que está apuntada: se pregunta.
struct UnmarkSheet: View {
    let times: Int
    let onConfirm: () -> Void
    var body: some View {
        ConfirmSheet(title: L("sguide_unmark_title"), text: times > 1 ? L("esc_unmark_many", times) : L("esc_unmark_one"), confirm: L("sguide_unmark"), onConfirm: onConfirm)
    }
}
