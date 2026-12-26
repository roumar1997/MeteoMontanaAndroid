import CoreLocation
import Shared
import SwiftUI

/// Proponer una escuela que falta. Solo son obligatorios el nombre y el sitio; lo demás ayuda a revisarla antes.
/// Gemela de `SubmitSchoolScreen.kt`.
@MainActor
final class SubmitSchoolViewModel: ObservableObject {
    @Published var name = ""
    @Published var at: CLLocationCoordinate2D?
    /// ISO de dos letras.
    @Published var country = "ES"
    @Published var region = ""
    @Published var town = ""
    @Published var styles: Set<String> = []
    @Published var rock = ""
    @Published var notes = ""
    @Published private(set) var sending = false
    @Published private(set) var error: String?
    @Published var sent = false
    @Published private(set) var done = false
    /// Del servidor y no de las escuelas que hay: el primer país que se abre no tendría ninguna.
    @Published private(set) var countries: [Country] = []
    @Published private var schools: [School] = []
    private let container = AppDependencies.shared.container

    func load() async {
        // Si falla la red se reintenta: los desplegables se quedarían vacíos sin decir por qué.
        for n in 0..<3 where schools.isEmpty {
            if n > 0 { try? await Task.sleep(nanoseconds: 2_000_000_000) }
            schools = (try? await container.getSchools.invoke(region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil)) ?? []
        }
        countries = (try? await container.getCountries.invoke()) ?? []
    }

    var rocks: [String] { unique(schools.map(\.rockType)) }

    var regions: [String] {
        let known = countries.first { $0.code == country }?.regions ?? []
        return known.isEmpty ? unique(schools.map(\.region)) : known
    }

    var towns: [String] {
        let here = region.isEmpty ? schools : schools.filter { $0.region?.caseInsensitiveCompare(region) == .orderedSame }
        return unique(here.map(\.location))
    }

    private func unique(_ raw: [String?]) -> [String] { Array(Set(raw.compactMap { $0?.nilIfBlank })).sorted() }

    /// Hay algo escrito sin enviar.
    var changed: Bool { !done && (at != nil || !styles.isEmpty || [name, region, town, rock, notes].contains { $0.nilIfBlank != nil }) }

    var canSend: Bool { name.nilIfBlank != nil && at != nil && !sending }

    func send() {
        guard canSend, let at else { return }
        sending = true
        error = nil
        let request = SubmitSchoolRequest(
            name: name.trimmingCharacters(in: .whitespacesAndNewlines), region: region.nilIfBlank, style: styles.isEmpty ? nil : styles.sorted().joined(separator: ","),
            rockType: rock.nilIfBlank, lat: at.latitude, lon: at.longitude, location: town.nilIfBlank, source: nil, notes: notes.nilIfBlank, country: country)
        Task {
            do { _ = try await container.submitSchool.invoke(req: request); done = true; sent = true } catch { self.error = ErrorPresenter.friendly(error, fallback: L("pr_send_error")) }
            sending = false
        }
    }
}

struct SubmitSchoolView: View {
    let onMyProposals: () -> Void
    @StateObject private var vm = SubmitSchoolViewModel()
    @State private var asking = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FullPage(title: L("submit_school_title"), onClose: { if vm.changed { asking = true } else { dismiss() } }) {
            EmptyView()
        } content: {
            PageCard(L("submit_school_name")) { SheetField(L("submit_school_screen_v2_ej_la_pedriza"), text: $vm.name).autocorrectionDisabled() }
            SchoolPlaceCard(at: $vm.at)
            PageCard(L("pr_fix_style")) {
                FlowLayoutView(spacing: 6) {
                    // Se manda el valor del catálogo, no el texto en el idioma del móvil.
                    ForEach(["Bloque", "Vía"], id: \.self) { s in ChoicePill(styleLabel(s), vm.styles.contains(s)) { vm.styles.formSymmetricDifference([s]) } }
                }
            }
            PageCard(L("submit_school_rock_type")) { CatalogField(value: $vm.rock, options: vm.rocks, hint: L("submit_school_rock_type")) }
            PageCard(L("sb_area")) {
                // Las regiones salen del país, y las localidades de la región: al cambiar uno, lo de dentro ya no vale.
                if vm.countries.count > 1 {
                    CatalogField(value: Binding(get: { vm.countries.first { $0.code == vm.country }?.name ?? "" }, set: { picked in
                        vm.country = vm.countries.first { $0.name == picked }?.code ?? vm.country
                        vm.region = ""
                        vm.town = ""
                    }), options: vm.countries.map(\.name), hint: L("sb_country"), free: false)
                }
                CatalogField(value: Binding(get: { vm.region }, set: { vm.region = $0; vm.town = "" }), options: vm.regions, hint: L("submit_school_region"))
                CatalogField(value: $vm.town, options: vm.towns, hint: L("sb_town"))
            }
            PageCard(L("pr_notes")) { SheetField(L("sb_notes_example"), text: $vm.notes, maxLines: 6) }
        } footer: {
            VStack(spacing: 8) {
                if let error = vm.error { ProblemText(error) }
                WideButton(L(vm.sending ? "pr_sending" : "pr_send"), enabled: vm.canSend) { vm.send() }
            }
        }
        .confirmsDiscard(vm.changed, asking: $asking) { dismiss() }
        .task { await vm.load() }
        .sheet(isPresented: $vm.sent, onDismiss: { dismiss() }) {
            ProposalSentSheet(queued: false, direct: false, onMyProposals: { vm.sent = false; onMyProposals() }) { vm.sent = false }
        }
    }
}

private struct ProblemText: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).frame(maxWidth: .infinity, alignment: .leading).fixedSize(horizontal: false, vertical: true)
    }
}

/// Dónde está: pegando lo que copia Google Maps, estando allí o señalándolo en el mapa.
private struct SchoolPlaceCard: View {
    @Binding var at: CLLocationCoordinate2D?
    @State private var problem: String?
    @State private var showsMap = false

    var body: some View {
        PageCard(L("sb_where")) {
            if let at {
                HStack(spacing: 12) {
                    MiniSatellite(lat: at.latitude, lon: at.longitude, side: 60)
                    Text(String(format: "%.5f\n%.5f", locale: Locale(identifier: "en_US_POSIX"), at.latitude, at.longitude)).font(Cumbre.mono(12.5)).foregroundStyle(Cumbre.ink2)
                }
            } else { SheetNote(L("sb_where_note")) }
            if let problem { ProblemText(problem) }
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("map_pick_map"), false) { showsMap = true }
                ChoicePill(L("map_pick_here"), false) { Task { set(await OneShotPosition.current(), or: "sb_no_location") } }
                ChoicePill(L("sb_paste"), false) {
                    let p = PastedCoordinates.shared.parse(text: UIPasteboard.general.string ?? "")
                    set(p.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }, or: "submit_school_paste_bad")
                }
            }
        }
        .fullScreenCover(isPresented: $showsMap) { MapPointPicker(start: at) { set($0, or: "sb_no_location") } }
    }

    private func set(_ found: CLLocationCoordinate2D?, or failure: String) {
        if let found { at = found; problem = nil } else { problem = L(failure) }
    }
}

/// Un dato que se elige de los que ya hay en el catálogo, para que no haya tres formas de escribir lo mismo. Si falta, se escribe
/// en el buscador y se usa tal cual (`free`). Gemelo de `CatalogField.kt`.
private struct CatalogField: View {
    @Binding var value: String
    let options: [String]
    let hint: String
    var free = true
    @State private var open = false

    var body: some View {
        Button { open = true } label: {
            HStack(spacing: 8) {
                Text(value.isEmpty ? hint : value).font(.system(size: 15)).foregroundStyle(value.isEmpty ? Cumbre.ink2 : Cumbre.ink)
                    .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "chevron.down").font(.system(size: 13, weight: .medium)).foregroundStyle(Cumbre.ink2)
            }
            .padding(.horizontal, 16).padding(.vertical, 10).frame(minHeight: 46)
            .background(Cumbre.bg, in: RoundedRectangle(cornerRadius: 24, style: .continuous)).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .sheet(isPresented: $open) { CatalogSheet(title: hint, value: value, options: options, free: free) { value = $0; open = false } }
    }
}

private struct CatalogSheet: View {
    let title: String
    let value: String
    let options: [String]
    let free: Bool
    let onPick: (String) -> Void
    @State private var query = ""
    @FocusState private var focused: Bool

    var body: some View {
        let typed = query.trimmingCharacters(in: .whitespaces)
        let wanted = SearchText.shared.normalize(text: typed)
        let shown = wanted.isEmpty ? options : options.filter { SearchText.shared.normalize(text: $0).contains(wanted) }
        FloatingSheet(title: title) {
            if free || options.count > 8 { FloatingSearchField(text: $query, placeholder: L(free ? "sb_search_or_write" : "sb_search"), focused: $focused) }
            VStack(spacing: 0) {
                // Lo escrito a mano va lo primero: con la lista larga quedaría debajo del teclado.
                if free, !typed.isEmpty, !options.contains(where: { $0.caseInsensitiveCompare(typed) == .orderedSame }) { row(L("sb_use_typed", typed), false) { onPick(typed) } }
                ForEach(Array(shown.enumerated()), id: \.element) { i, option in
                    if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                    row(option, option == value) { onPick(option) }
                }
            }
            .padding(.top, 8)
        }
    }

    private func row(_ label: String, _ on: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(label).font(.system(size: 15, weight: .medium)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if on { Image(systemName: "checkmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.terra) }
            }
            .padding(.horizontal, 4).padding(.vertical, 8).frame(minHeight: 48).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
