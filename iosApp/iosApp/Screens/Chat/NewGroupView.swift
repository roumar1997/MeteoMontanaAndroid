import SwiftUI
import Shared

/// Un grupo nuevo: cómo se llama y quién entra. Gemelo de `NewGroupScreen.kt`.
struct NewGroupView: View {
    let onCreated: (_ id: String, _ name: String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var contacts: [PublicProfile] = []
    @State private var loading = true
    /// No se ha podido traer a la gente.
    @State private var error: String?
    /// No se ha podido crear el grupo: lo escrito y lo elegido siguen ahí.
    @State private var failure: String?
    @State private var creating = false
    @State private var name = ""
    @State private var query = ""
    @State private var chosen = Set<String>()
    @FocusState private var searching: Bool

    var body: some View {
        let shown = contacts.filter { SearchText.shared.matches($0, query) }
        FullPage(title: L("new_group_screen_v2_nuevo_grupo"), onClose: { dismiss() }, actions: { EmptyView() }, content: {
            SheetField(L("new_group_screen_v2_nombre_del_grupo"), text: $name, onCard: true)
            if loading || error != nil { LoadNotice(loading: loading, error: error) { await load() } } else if contacts.isEmpty {
                PageNote(L("new_group_screen_sigue_a_alguien_o"))
            } else {
                FloatingSearchField(text: $query, placeholder: L("new_group_screen_v2_buscar_contacto"), focused: $searching).floatingBar(radius: 20)
                PageNote(shown.isEmpty ? L("new_group_screen_v2_ningun_contacto_coincide_con_1", query) : L("new_group_screen_v2_elige_miembros_1_s", chosen.count))
                LazyVStack(spacing: 0) {
                    ForEach(shown, id: \.uid) { p in
                        let on = chosen.contains(p.uid)
                        Button { chosen.formSymmetricDifference([p.uid]) } label: {
                            ContactRow(person: p) { Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.system(size: 21)).foregroundStyle(on ? Cumbre.terra : Cumbre.ink2) }
                        }
                        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
                    }
                }
                .padding(.horizontal, 4)
            }
        }, footer: {
            VStack(spacing: 8) {
                if let failure { Text(failure).font(.system(size: 14)).foregroundStyle(Cumbre.bad).frame(maxWidth: .infinity, alignment: .leading) }
                WideButton(L("new_group_screen_v2_crear_grupo"), enabled: name.nilIfBlank != nil && !chosen.isEmpty && !creating) { create() }
            }
        })
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task { await load() }
    }

    private func load() async {
        loading = true
        error = nil
        do { contacts = try await ChatPeople.contacts() } catch { self.error = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
        loading = false
    }

    private func create() {
        creating = true
        failure = nil
        let title = name.trimmingCharacters(in: .whitespaces)
        Task {
            do {
                let id = try await AppDependencies.shared.container.chatPushApi.createGroup(name: title, memberUids: Array(chosen))
                onCreated(id, title)
            } catch { failure = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
            creating = false
        }
    }
}
