import SwiftUI
import Shared
import CoreLocation

/// Hojas que se abren encima de Escuelas: como mucho una.
enum SchoolsSheet: Identifiable, Hashable {
    case filters(FilterFocus?), contribute, newWall, fixGym(Int64), submitSchool, people, chats, notifications, help, compare
    var id: String { "\(self)" }
    /// Páginas con su lista: se apilan, con la barra de pestañas a la vista. Lo demás sube desde abajo.
    var isPage: Bool { self == .people || self == .chats || self == .notifications }
}

/// Pestaña Escuelas: el mapa detrás y, flotando encima, «Escuelas», «Vías y bloques» y «Rocódromos». Esta vista solo une
/// las piezas de `Schools/`: qué pestaña hay puesta, qué hoja está abierta y a dónde se va. Gemelo de `SchoolListScreen.kt`.
struct SchoolListView: View {
    @StateObject private var vm = SchoolListViewModel()
    @StateObject private var explore = ExploreLinesViewModel()
    @StateObject private var gyms = GymsViewModel()
    @StateObject private var tray = MapTrayState()
    @StateObject private var map = PinMapState()
    @ObservedObject private var featureFlags = FeatureFlagsModel.shared
    /// Escuela pedida desde el asistente: se abre aquí dentro, con la barra de pestañas visible.
    @ObservedObject private var router = ShareLinkRouter.shared
    @EnvironmentObject private var assistant: AssistantViewModel
    @Environment(\.scenePhase) private var scenePhase
    @State private var selected: String?
    @State private var linesOpen = LinesOpen()
    @State private var sheet: SchoolsSheet?
    @State private var navTarget: SchoolNavTarget?
    @State private var gymTarget: GymNavTarget?
    /// «Una piedra, desde una foto»: el selector de fotos está abierto.
    @State private var stonePhoto = false
    @State private var showsProposals = false
    /// «Comparar favoritas» se queda como lo dejes.
    @AppStorage("favoritesCompare") private var favoritesOpen = false
    @FocusState private var searching: Bool

    private static let madrid = CLLocationCoordinate2D(latitude: 40.4168, longitude: -3.7038)

    private var gymsOn: Bool { featureFlags.flags.isGymsEnabled }
    private var tab: SchoolsTab {
        if gymsOn && gyms.layer != .rock { return .gyms }
        return explore.tab == .blocks ? .lines : .schools
    }

    /// Escuela y vía EN EL MISMO valor: con dos `@State` sueltos, el primer toque abría la escuela sin la vía.
    /// Hashable a mano por `id`: la síntesis no es fiable con `School` (clase de Kotlin).
    struct SchoolNavTarget: Identifiable, Hashable {
        let school: School
        let via: String?
        /// La foto de «Aportar», para ponerse con ella nada más llegar.
        var start: SchoolStart?
        var id: String { school.id + "|" + (via ?? "") }
        static func == (a: SchoolNavTarget, b: SchoolNavTarget) -> Bool { a.id == b.id }
        func hash(into hasher: inout Hasher) { hasher.combine(id) }
    }
    /// Int64 no es Identifiable para `navigationDestination(item:)`.
    struct GymNavTarget: Identifiable, Hashable { let id: Int64 }

    var body: some View {
        NavigationStack {
            screen
                .guideHost("schools")
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(item: $navTarget) { target in
                    SchoolDetailView(school: target.school, openVia: target.via, start: target.start)
                        // Dentro de una escuela, «¿qué sector tiene más sombra?» ya sabe de cuál hablas.
                        .onAppear { assistant.contextSchoolId = target.school.id }
                }
                .navigationDestination(isPresented: $showsProposals) { MyProposalsView() }
                .navigationDestination(item: only(pages: true), destination: sheetView)
                .navigationDestination(item: $gymTarget) { target in
                    // Al volver de una ficha, el favorito puede haber cambiado allí.
                    GymDetailView(gymId: target.id).onDisappear { Task { await gyms.refreshFavorites() } }
                }
        }
        .sheet(item: only(pages: false), content: sheetView)
        .onChange(of: sheet) { _, now in if now == nil { Task { await vm.refreshUnread() } } }
        .overlay {
            if stonePhoto {
                SubmitBlockPhotoFlow(
                    schools: vm.schools,
                    onOpenSchool: { id, shot in stonePhoto = false; openSchool(id, start: .photo(shot)) },
                    onDismiss: { stonePhoto = false })
            }
        }
        .task { await vm.load() }
        // Lo leído al salir de los avisos llega al servidor después de cerrarlos: entonces baja el número.
        .task { for await _ in AppDependencies.shared.container.inboxActions.changes() { await vm.refreshUnread() } }
        .task(id: vm.schools.isEmpty) { await firstGuide() }
        .onAppear { explore.setContext(exploreContext); consumeAssistantRequest() }
        .onChange(of: exploreContext) { _, c in explore.setContext(c) }
        .onChange(of: router.tabSchoolRequest?.id) { _, _ in consumeAssistantRequest() }
        .onChange(of: [vm.userLat, vm.userLon]) { _, _ in gyms.setOrigin(lat: vm.userLat, lon: vm.userLon) }
        .task(id: scenePhase) {
            // Con la lista abierta, al cambiar de hora cambian las notas.
            while scenePhase == .active, (try? await Task.sleep(for: .milliseconds(NextHour.shared.waitMillis()))) != nil { await vm.refreshStaleScores() }
        }
        .onChange(of: scenePhase) { _, phase in
            // Al volver de aceptar el permiso, la ubicación se pide sin tener que reabrir la app.
            if phase == .active { Task { await vm.refreshLocationIfNeeded(); await vm.refreshStaleScores() } }
        }
        // No al desaparecer: abrir una de sus piedras también la quita de la vista.
        .onChange(of: navTarget) { _, now in
            guard now == nil else { return }
            assistant.contextSchoolId = nil
            Task { await vm.refreshFavorites() }
        }
        .onChange(of: rowsKey) { _, _ in tray.resetRows() }
        .onTabReselect(.schools) {
            if navTarget != nil || gymTarget != nil || showsProposals || sheet?.isPage == true { sheet = nil; navTarget = nil; gymTarget = nil; showsProposals = false } else { tray.scrollToTop(); map.home() }
        }
    }

    private var screen: some View {
        let content = tabContent
        let me = vm.userLat.flatMap { la in vm.userLon.map { CLLocationCoordinate2D(latitude: la, longitude: $0) } }
        return MapTrayScaffold(state: tray, onRefresh: refresh, card: pinCard, folded: typing, typing: keyboard) { insets in
            PinMap(pins: content.pins, paint: PinImages.paint, state: map, user: me, frame: tray.measured ? content.frame : nil, frameKey: content.frameKey,
                   padding: PinMapPadding(top: insets.top, bottom: insets.bottom, sides: PinMapPadding.besideButtons), clustered: tab == .gyms, onSelect: onPin, onTapEmpty: closePin)
        } mapControls: { collapsed in
            TrayMapControls(tray: tray, map: map, lat: vm.userLat, lon: vm.userLon, collapsed: collapsed) { vm.requestLocation() }
                .guideTarget("schools.map")
        } header: {
            SchoolsHeader(vm: vm, tab: tab) { sheet = $0 }
        } controls: {
            FloatingSegmented(segments: segments, selected: tab, onSelect: setTab)
            SchoolsSearchRow(tab: tab, vm: vm, explore: explore, gyms: gyms, focused: $searching, filterCount: filterCount) { open(.filters(nil)) }
        } miniBar: {
            FloatingMiniBar(title: content.count, subtitle: content.summary) { tray.mapOnly = false }
        } rows: {
            if !keyboard { TrayCountPill(text: content.count, tray: tray, map: map, fold: favoritesFold) }
            rows
        }
        .overlay(alignment: .bottom) {
            if tab == .schools && !vm.compareSelection.isEmpty {
                CompareBar(count: vm.compareSelection.count, onClear: vm.clearCompare) { open(.compare) }
            }
        }
        // Al escribir, el mapa se pliega: si no, el teclado tapa lo que se encuentra.
        .onChange(of: typing) { _, on in if on { tray.collapse() } }
        .onChange(of: keyboard) { _, on in
            // Al quitar el teclado vuelve el mapa, plegado: cuando la lista ya se ha colocado.
            if !on && typing { DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) { tray.collapse() } }
        }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    @ViewBuilder private var rows: some View {
        let actions = SchoolsActions(openSchool: { openSchool($0) }, openLine: openLine, openGym: openGym, showGyms: gymsOn ? { setTab(.gyms) } : nil)
        switch tab {
        case .schools: SchoolsRows(vm: vm, tray: tray, actions: actions, comparing: favoritesFold?.open == true)
        case .lines: LinesRows(vm: vm, explore: explore, tray: tray, catalog: catalog, open: $linesOpen, actions: actions) { open(.filters($0)) }
        case .gyms: GymsRows(vm: gyms, tray: tray, needsLocation: vm.needsLocationPermission, onRequestLocation: vm.requestLocation, onOpen: openGym) { open(.newWall) }
        }
    }

    /// Tus favoritas día a día sin tener que quedarse solo con ellas: se despliega al lado del contador y se queda como lo dejes.
    private var favoritesFold: TrayFold? {
        guard tab == .schools, vm.showMode != .favorites, !vm.favoriteIds.isEmpty, !typing else { return nil }
        return TrayFold(label: L("tc_compare_favs"), icon: "star.fill", open: favoritesOpen) { favoritesOpen.toggle() }
    }

    /// La tarjeta del punto tocado; nil si no hay ninguno o ya no está en la lista.
    private var pinCard: AnyView? {
        guard let selected else { return nil }
        switch tab {
        case .schools: return vm.filtered.first { $0.id == selected }.map { schoolCard($0, lines: nil) }
        case .lines:
            guard let group = explore.groups.first(where: { $0.schoolId == selected }), let school = catalog[selected] else { return nil }
            return schoolCard(school, lines: linesText(group.hits, SchoolKind(style: school.style)))
        case .gyms:
            return gyms.items.first { "\($0.gym.id)" == selected }.map { item in
                AnyView(GymPinCard(item: item, onOpen: openGym, pin: PinActions(close: closePin) { open(.fixGym(item.gym.id)) }))
            }
        }
    }

    private func schoolCard(_ school: School, lines: String?) -> AnyView {
        AnyView(SchoolPinCard(school: school, score: vm.score(school.id), dry: vm.rangeMode ? nil : vm.scores[school.id]?.dryRock,
                              distanceKm: vm.distanceKm(school), lines: lines, onOpen: { openSchool($0) }, pin: PinActions(close: closePin) { open(.contribute) }))
    }

    @ViewBuilder private func sheetView(_ s: SchoolsSheet) -> some View {
        switch s {
        case .filters(let focus):
            switch tab {
            case .schools: SchoolsFilterSheet(vm: vm)
            case .lines: LinesFilterSheet(vm: vm, explore: explore, focus: focus)
            case .gyms: GymsFilterSheet(vm: gyms)
            }
        case .contribute: AportarSheet(onPiedra: { next { stonePhoto = true } }, onEscuela: { next { sheet = .submitSchool } },
                                         onMuro: gymsOn ? { next { sheet = .newWall } } : nil)
        case .newWall:
            let at = map.center ?? vm.userLat.flatMap { la in vm.userLon.map { CLLocationCoordinate2D(latitude: la, longitude: $0) } } ?? Self.madrid
            GymNewSheet(lat: at.latitude, lon: at.longitude)
        case .fixGym(let id): if let gym = gyms.items.first(where: { $0.gym.id == id })?.gym { GymReportSheet(gym: gym) }
        case .submitSchool: SubmitSchoolView { next { showsProposals = true } }
        case .people: SearchUsersView()
        case .chats: ChatListView()
        case .notifications: NotificationsView()
        case .help: HelpSheet(topicKey: "schools")
        case .compare: CompareView(schools: vm.schools.filter { vm.compareSelection.contains($0.id) }).onDisappear { vm.clearCompare() }
        }
    }

    // MARK: Acciones

    /// Cierra la hoja y hace lo siguiente cuando ya se ha ido: abrir dos cosas a la vez pierde la segunda sin avisar.
    private func next(_ action: @escaping () -> Void) {
        sheet = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35, execute: action)
    }

    private func only(pages: Bool) -> Binding<SchoolsSheet?> {
        Binding(get: { sheet.flatMap { $0.isPage == pages ? $0 : nil } }, set: { next in if next != nil || sheet?.isPage == pages { sheet = next } })
    }

    private func open(_ s: SchoolsSheet) { searching = false; sheet = s }

    private func setTab(_ next: SchoolsTab) {
        guard next != tab else { return }
        searching = false
        selected = nil
        vm.query = ""; explore.query = ""; gyms.filter.query = ""
        gyms.setLayer(next == .gyms ? .rocodromos : .rock)
        explore.tab = next == .lines ? .blocks : .schools
        tray.resetRows()
        tray.scrollToTop(animated: false)
    }

    /// El punto se pone en medio y su tarjeta sale encima del mapa; la lista se queda donde estaba (Álvaro, 2026-12-25).
    private func onPin(_ id: String) {
        searching = false
        selected = id
        if let pin = tabContent.pins.first(where: { $0.id == id }) { map.visit(lat: pin.lat, lon: pin.lon) }
    }

    private func closePin() { selected = nil; map.leave() }

    private func openSchool(_ id: String, start: SchoolStart? = nil) {
        guard let s = vm.schools.first(where: { $0.id == id }) ?? vm.filtered.first(where: { $0.id == id }) else { return }
        searching = false
        navTarget = SchoolNavTarget(school: s, via: nil, start: start)
    }

    private func openLine(_ h: LineSearchHit) {
        guard let s = vm.schools.first(where: { $0.id == h.schoolId }) else { return }
        searching = false
        navTarget = SchoolNavTarget(school: s, via: h.lineId ?? h.lineName ?? h.blockName)
    }

    private func openGym(_ id: Int64) { searching = false; gymTarget = GymNavTarget(id: id) }

    /// Se llama al llegar la petición y al aparecer la pestaña (por si aún no se había creado).
    private func consumeAssistantRequest() {
        guard let request = router.tabSchoolRequest, let school = request.school else { return }
        router.tabSchoolRequest = nil
        navTarget = SchoolNavTarget(school: school, via: request.viaId)
    }

    /// En su propia tarea: si la vista se rehace a mitad, la recarga no se cancela.
    private func refresh() async {
        if tab == .gyms { await Task { await gyms.refresh() }.value } else { await Task { await vm.refresh() }.value }
        if tab == .lines { explore.retry() }
    }

    /// Primera vez tras crear la cuenta: la guía de Escuelas sale sola, una vez.
    private func firstGuide() async {
        guard !vm.schools.isEmpty, UserDefaults.standard.bool(forKey: "guide_pending_schools") else { return }
        UserDefaults.standard.set(false, forKey: "guide_pending_schools")
        guard GuideStore.enabled else { return }
        try? await Task.sleep(nanoseconds: 1_200_000_000)
        GuideStore.shared.start("schools")
    }

    // MARK: Lo que se enseña

    private var segments: [FloatingSegment<SchoolsTab>] {
        var out = [FloatingSegment(SchoolsTab.schools, L("explore_tab_schools")), FloatingSegment(SchoolsTab.lines, L("fl_tab_lines"))]
        if gymsOn { out.append(FloatingSegment(SchoolsTab.gyms, L("fl_tab_gyms"))) }
        return out
    }

    private var filterCount: Int {
        switch tab {
        case .schools: return vm.activeFilterCount
        case .lines: return vm.commonFilterCount + explore.activeFilterCount
        case .gyms: return gyms.filter.activeCount
        }
    }

    private var typing: Bool {
        let text = tab == .schools ? vm.query : (tab == .lines ? explore.query : gyms.filter.query)
        return !text.trimmingCharacters(in: .whitespaces).isEmpty
    }

    /// Escribiendo: el teclado tapa media pantalla.
    private var keyboard: Bool { searching && typing }

    private var catalog: [String: School] { Dictionary(vm.schools.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a }) }

    /// Al cambiar lo que hay en la lista se vuelve a la primera tanda.
    private var rowsKey: String { "\(tab)|\(vm.pageKey)|\(explore.sortBy)|\(gyms.filter)" }

    /// Lo que «Vías y bloques» toma de la lista: filtros comunes, ubicación y la nota de cada escuela.
    private var exploreContext: ExploreContext {
        let lat = vm.userLat ?? Self.madrid.latitude, lon = vm.userLon ?? Self.madrid.longitude
        return ExploreContext(
            style: vm.style, rocks: vm.rocks, maxDistanceKm: vm.reachKm(lat: lat, lon: lon), lat: lat, lon: lon,
            scoreBySchool: vm.rangeMode ? vm.rangeScores.mapValues { Int($0.combinedScore) } : vm.scores.mapValues { Int($0.todayScore) })
    }

    /// Puntos, encuadre y contador de la pestaña puesta.
    private struct TabContent {
        let pins: [MapPin]
        let frame: GeoFrame?
        let frameKey: String
        let count: String
        let summary: String
    }

    private var tabContent: TabContent {
        let me = (vm.userLat, vm.userLon)
        switch tab {
        case .schools:
            let list = vm.filtered
            let best = list.compactMap { s in vm.score(s.id).map { (s.name, $0) } }.max { $0.1 < $1.1 }
            return TabContent(
                pins: SchoolsPins.schools(list, score: vm.score, isWet: { !vm.rangeMode && vm.scores[$0]?.dryRock == false }, selected: selected),
                frame: trayFrame(list.map { GeoSpot(lat: $0.lat, lon: $0.lon) }, lat: me.0, lon: me.1),
                frameKey: key("schools", vm.maxDistanceKm, list.map(\.id)),
                count: trayCount(loading: vm.loading && vm.schools.isEmpty, failed: vm.errorText != nil) { LP("fl_schools", list.count) },
                summary: best.map { L("fl_mini_best", $0.0, $0.1) } ?? L("fl_mini_tap"))
        case .lines:
            let groups = explore.groups, all = catalog, n = explore.hits.count
            return TabContent(
                pins: SchoolsPins.lines(groups, catalog: all, score: vm.score, selected: selected),
                frame: trayFrame(groups.compactMap { g in all[g.schoolId].map { GeoSpot(lat: $0.lat, lon: $0.lon) } }, lat: me.0, lon: me.1),
                frameKey: key("lines", vm.maxDistanceKm, groups.map(\.schoolId)),
                count: n > 0 ? LP("fl_lines_pill", n) : (explore.loading ? L("fl_searching") : (explore.failed ? "–" : LP("fl_lines", 0))),
                summary: L("fl_mini_tap"))
        case .gyms:
            let items = gyms.items, empty = gyms.all.isEmpty
            return TabContent(
                pins: SchoolsPins.gyms(items, selected: selected),
                frame: trayFrame(items.map { GeoSpot(lat: $0.gym.lat, lon: $0.gym.lon) }, lat: me.0, lon: me.1),
                frameKey: key("gyms", gyms.filter.maxDistanceKm, items.map { "\($0.gym.id)" }),
                count: trayCount(loading: gyms.loading && empty, failed: gyms.loadFailed && empty) { LP("fl_gyms", items.count) },
                summary: items.first?.gym.name ?? L("fl_mini_tap"))
        }
    }

    /// Solo se vuelve a encuadrar si cambia lo que hay, no su orden.
    private func key(_ tab: String, _ radius: Double?, _ ids: [String]) -> String {
        "\(tab)|\(radius ?? -1)|\(vm.userLat != nil)|\(ids.sorted().hashValue)"
    }
}
