import Shared
import SwiftUI

/// Las escuelas que tengo en el móvil para verlas sin cobertura. Gemelo de `SavedSchoolsViewModel.kt`.
@MainActor
final class SavedSchoolsModel: ObservableObject {
    /// nil = todavía no se ha leído.
    @Published private(set) var schools: [SavedSchool]?
    @Published var failure: String?
    private let repo = AppDependencies.shared.container.savedSchools

    func follow() async {
        guard let repo else { schools = []; return }
        for await list in repo.observeSaved() { schools = list }
    }

    /// Quita la escuela con todo lo que ocupa: sus piedras, sus fotos y su mapa.
    func remove(_ id: String) async {
        guard let repo else { return }
        do {
            let copy = try await repo.loadOffline(id: id)
            let blocks = copy.map { c in c.blocks.map { repo.toBlock(entity: $0, lines: c.lines, faces: c.faces) } } ?? []
            try await repo.remove(id: id)
            OfflineTileManager.removeFor(schoolId: id)
            for url in FotosDeEscuela.shared.urlsParaGuardar(blocks: blocks) { ImageCache.remove(url) }
        } catch { failure = L("ac_remove_saved_failed") }
    }
}

/// Escuelas guardadas: se abren sin cobertura y se quitan cuando ya no hacen falta. Gemela de `SavedSchoolsScreen.kt`.
struct SavedSchoolsView: View {
    @StateObject private var model = SavedSchoolsModel()
    @Environment(\.dismiss) private var dismiss
    @State private var opened: SavedSchool?
    @State private var removing: SavedSchool?

    var body: some View {
        FullPage(L("profile_saved_schools"), onClose: { dismiss() }) {
            if let schools = model.schools {
                if schools.isEmpty { EmptyNotice(icon: "arrow.down.circle", title: L("ac_none_saved"), note: L("ac_none_saved_note")) } else {
                    PageNote(L("ac_saved_note"))
                    ListCard(rows: schools, id: \.id) { row($0) }
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .task { await model.follow() }
        .navigationDestination(isPresented: Binding(get: { opened != nil }, set: { if !$0 { opened = nil } })) {
            if let s = opened { SchoolDetailView(school: SchoolListViewModel.school(from: s)) }
        }
        .sheet(isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } })) {
            if let s = removing {
                ConfirmSheet(title: L("ac_remove_saved_title", s.name), text: L("ac_remove_saved_note"), confirm: L("ac_remove")) { Task { await model.remove(s.id) } }
            }
        }
        .failureSheet($model.failure)
    }

    private func row(_ s: SavedSchool) -> some View {
        HStack(spacing: 12) {
            Button { opened = s } label: {
                HStack(spacing: 12) {
                    Image(systemName: "mountain.2").font(.system(size: 18)).foregroundStyle(Cumbre.ink2).frame(width: 24)
                    TwoLines(s.name, [s.region.map(regionLabel), s.rockType.map(rockLabel)].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · "))
                }
                .frame(minHeight: 58).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            Button { removing = s } label: { Image(systemName: "trash").font(.system(size: 17)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44).contentShape(Rectangle()) }
                .buttonStyle(.plain).accessibilityLabel(L("ac_remove_saved", s.name))
        }
    }
}
