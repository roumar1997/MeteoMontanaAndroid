import CoreLocation
import Shared
import SwiftUI

/// La ficha de una escuela: el mapa siempre detrás y, encima, cabecera, pestañas y la tarjeta de hoy. Guía, tiempo y
/// notas son páginas que lo tapan sin destruirlo. Gemela de `SchoolDetailContent.kt`; las hojas, en `+Sheets`.
struct SchoolDetailView: View {
    let school: School
    @StateObject var vm = SchoolDetailViewModel()
    @StateObject var data = SchoolMapViewModel()
    @StateObject var map = SchoolMapState()
    @StateObject var placing = SchoolPlacing()
    @StateObject var presence: PlacePresenceModel
    @StateObject var guide = SchoolBlocksExplorerModel()
    @StateObject var restrictions = SchoolRestrictionsModel()
    @StateObject var finder = SchoolPhotoFinder()
    @StateObject var approaches = ApproachesLoader()
    @StateObject var sectorHours = SectorHoursModel()
    @StateObject var moving = ProposalSending()
    /// La piedra nueva: sus fotos, su sitio y lo que se está rellenando.
    @StateObject var stone: StoneProposal
    @StateObject private var ascents = AscentFlow()
    @StateObject private var compass = HeadingProvider()

    @State var tab: SchoolTab = .map
    /// Páginas ya abiertas: siguen vivas para conservar por dónde se iba leyendo.
    @State private var visited: Set<SchoolTab> = []
    @State var sheet: SchoolSheet?
    @State var stage: TodayStage = .hours
    @State private var windOn = true
    @State var user: CLLocationCoordinate2D?
    /// Llave de su seguimiento de la posición.
    @State private var locationKey: UUID?
    /// Lo que trae el enlace, hasta que lleguen las piedras.
    @State private var pendingVia: String?
    @State var showsChat = false
    @State var chatWith: PersonTarget?
    @State var following: Approach?
    /// Lo que se viene a proponer, hasta que se pueda abrir.
    @State private var pendingStart: SchoolStart?
    @StateObject var shooter = StoneShooter()
    /// Por qué no vale la última foto elegida.
    @State var photoProblem: String?
    /// Se acaba de enviar lo editado: el aviso sale sobre la ficha de la piedra. `true` = se queda en el móvil hasta que haya cobertura.
    @State var editSent: Bool?
    @State var showsProposals = false
    /// Lo que estaba abierto al ir a cambiar el sitio, y el sitio que tenía.
    @State var changingPlace: (sheet: SchoolSheet, from: CLLocationCoordinate2D)?
    @State var placeName = ""
    @State var placeNotes = ""
    @State private var topHeight: CGFloat = 0
    @State private var cardHeight: CGFloat = 0
    /// Si el mapa no llega a pintarse (sin red), no se deja el velo puesto.
    @State private var waitedForMap = false
    @Environment(\.dismiss) private var dismiss
    @Environment(\.tabBarInset) private var tabBar

    init(school: School, openVia: String? = nil, start: SchoolStart? = nil) {
        self.school = school
        _pendingStart = State(initialValue: start)
        _stone = StateObject(wrappedValue: StoneProposal(schoolId: school.id, schoolName: school.name))
        _pendingVia = State(initialValue: openVia)
        _presence = StateObject(wrappedValue: PlacePresenceModel(place: PresencePlaceSchool(id: school.id), name: school.name))
    }

    /// Los grados que hay en la escuela, de fácil a difícil.
    private var grades: [String] {
        let present = Set(StoneFilter.companion.gradeCounts(blocks: data.blocks, discipline: nil).keys)
        return StoneFilter.companion.gradeRows(present: present).flatMap { $0 }.filter { present.contains($0) }
    }

    var shown: [Block] { data.shown(guide.stoneFilter) }

    var body: some View {
        GeometryReader { outer in
            let safeTop = outer.safeAreaInsets.top
            let full = outer.size.height + safeTop + outer.safeAreaInsets.bottom
            let bottom = max(tabBar, outer.safeAreaInsets.bottom)
            let card = placing.onMap ? 0 : cardHeight
            let noRoom = full - topHeight - card - bottom < 72
            ZStack(alignment: .top) {
                mapLayer.ignoresSafeArea()
                StatusBarShade(height: safeTop).ignoresSafeArea(edges: .top)
                if tab == .map, !placing.onMap { mapControls.padding(.top, topHeight + 8).ignoresSafeArea(edges: .top) }
                pages(top: topHeight + 4, bottom: bottom + Floating.bubbleRoom)
                if !placing.onMap { top(safeTop).ignoresSafeArea(edges: .top) }
                sectorPage(safeTop: safeTop, bottom: bottom + Floating.bubbleRoom)
                if tab == .map { foot(screen: full).padding(.bottom, bottom + Floating.gap).ignoresSafeArea(edges: .bottom) }
            }
            .assistantRoom(lift: tab == .map ? card : 0, hidden: tab == .map && (noRoom || stage == .full || placing.onMap))
            .onChange(of: MapInsets(top: topHeight, bottom: bottom + card), initial: true) { _, insets in
                map.cover(insets, blocks: shown, user: user, school: school.coordinate)
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .environment(\.schoolRestrictions, restrictions.ui)
        .guideHost("detail")
        .navigationBarHidden(true)
        .modifier(SchoolDetailSheets(screen: self))
        .modifier(SchoolDetailLoading(screen: self))
        .modifier(AscentHost(flow: ascents))
        .task { await ascents.loadJournal() }
        .onChange(of: linesLoaded, initial: true) { _, _ in openPending(); startProposing() }
        .onChange(of: stage) { _, _ in map.handled = true }
        .onChange(of: moving.busy) { _, busy in placing.busy = busy }
        .onChange(of: moving.error) { _, error in placing.error = error }
        .onAppear {
            map.onOpen = { open($0) }
            placing.onPick = { b in sheet = b.map { .fix($0) } ?? .fixSchool }
            ascents.onChanged = { guide.refreshJournal(schoolId: school.id) }
            compass.start()
            followUser()
        }
        .onDisappear {
            compass.stop()
            AppDependencies.shared.locationBridge.stopStream(locationKey)
            locationKey = nil
        }
    }

    // MARK: - Mapa

    private var mapLayer: some View {
        ZStack {
            SchoolMapCanvas(school: school, blocks: shown, state: map, placing: placing, user: user, heading: compass.heading, allBlocks: data.blocks)
            if windOn, tab == .map, !placing.onMap, let now = vm.forecast?.current, let from = now.windDirection?.intValue {
                WindStreaks(fromDegrees: from, speedKmh: now.windSpeed, map: { [weak map] in map?.map }, paused: sheet != nil).allowsHitTesting(false)
            }
            if !map.painted, !waitedForMap {
                Rectangle().fill(Cumbre.paper).shimmer().allowsHitTesting(false).transition(.opacity)
                    .task { try? await Task.sleep(nanoseconds: 4_000_000_000); waitedForMap = true }
            }
        }
        .accessibilityHidden(tab != .map)
    }

    private var mapControls: some View {
        SchoolMapControls(state: map, school: school, blocks: shown, user: user) { sheet = .layers }
            .padding(.trailing, 10).frame(maxWidth: .infinity, alignment: .trailing)
    }

    // MARK: - Arriba

    private func top(_ safeTop: CGFloat) -> some View {
        VStack(spacing: Floating.gap) {
            VStack(spacing: Floating.gap) {
                SchoolDetailHeader(school: school, vm: vm, finder: finder, presence: presence, onBack: { dismiss() }, onSheet: { sheet = $0 })
                FloatingSegmented(segments: SchoolTab.allCases.map { FloatingSegment($0, $0.label) }, selected: tab, onSelect: select)
                    .guideTarget("detail.tabs")
                SchoolStaleBanner(vm: vm) { Task { await vm.load(school: school) } }
            }
            .padding(.horizontal, Floating.side)
            if tab == .map {
                VStack(spacing: 2) {
                    SchoolMapChips(filter: guide.stoneFilter, withBeta: guide.withBeta, grades: grades,
                                   people: presence.people.count, wind: vm.forecast?.current, windOn: $windOn,
                                   aspects: !data.orientations.isEmpty, aspect: data.aspect, onSheet: { sheet = $0 })
                    SchoolPlacesRows(blocks: data.blocks, user: user, lit: map.litPlace) { place in
                        if map.letGo(place, blocks: shown, school: school.coordinate) { return }
                        // La tarjeta abierta del todo taparía el sitio al que se va.
                        if stage == .full { stage = .hours }
                        map.goTo(place, blocks: data.blocks)
                    }
                }
            }
        }
        .padding(.top, safeTop + 6)
        .readHeight { topHeight = $0 }
    }

    /// La primera vez cuenta la pantalla y sigue con la pestaña; luego, solo la pestaña.
    func help() {
        if !GuideStore.shared.startScreenAndTab(screen: "detail", tab: tab.guideKey) { sheet = .help }
    }

    private func select(_ next: SchoolTab) {
        hideKeyboard()
        if next != .map { visited.insert(next) }
        tab = next
        // Puede haberlas nuevas desde que se abrió la escuela.
        if next == .notes { Task { await vm.loadNotes(schoolId: school.id) } }
    }

    // MARK: - Abajo

    @ViewBuilder private func foot(screen: CGFloat) -> some View {
        VStack(spacing: Floating.gap) {
            Spacer(minLength: 0)
            if placing.onMap {
                PlacingBar(placing: placing, school: school, user: user, onCancel: cancelPlacing, onNext: placingNext)
            } else {
                VStack(spacing: Floating.gap) {
                    if let stone = map.pointed {
                        PointedStoneCard(stone: stone, onOpen: { map.pointed = nil; open(stone) }, onClose: { map.pointed = nil })
                    }
                    if let f = vm.forecast {
                        SchoolTodayCard(forecast: f, sectors: sectorHours.sectors ?? [], stage: $stage, screen: screen).guideTarget("detail.hoy")
                    } else {
                        WeatherPending(error: vm.loading ? nil : vm.errorText ?? L("error_unknown")) { Task { await vm.load(school: school) } }
                    }
                }
                .readHeight { cardHeight = $0 + Floating.gap }
            }
        }
        .padding(.horizontal, Floating.side)
    }

    // MARK: - Páginas

    private func pages(top: CGFloat, bottom: CGFloat) -> some View {
        ForEach([SchoolTab.blocks, .weather, .notes].filter { visited.contains($0) }, id: \.self) { t in
            ScrollView {
                page(t).padding(.top, top).padding(.bottom, bottom)
            }
            .refreshable { await Task { await refresh() }.value }
            .scrollDismissesKeyboard(.interactively)
            .background(Cumbre.bg)
            .ignoresSafeArea(edges: .vertical)
            .opacity(tab == t ? 1 : 0).allowsHitTesting(tab == t).accessibilityHidden(tab != t)
        }
    }

    // MARK: - Guía

    @ViewBuilder private func sectorPage(safeTop: CGFloat, bottom: CGFloat) -> some View {
        if tab == .blocks, let key = guide.openSector, let sector = guide.guideView?.sectors.first(where: { $0.key == key }) {
            GuideSectorPage(sector: sector, schoolId: school.id, hours: hours(sector), model: guide, safeTop: safeTop, bottom: bottom, actions: guideActions)
                .transition(.move(edge: .trailing))
        }
    }

    /// La mejor hora de ese sector: el servidor la da por la marca del sector en el mapa.
    private func hours(_ s: GuideSector) -> SectorHours? {
        guard let name = s.sector, let zone = guide.overviewBlocks.first(where: { $0.type.uppercased() == "ZONE" && $0.name == name }) else { return nil }
        return sectorHours.sectors?.first { $0.sectorId == zone.id }
    }

    private var guideActions: GuideActions {
        GuideActions(
            onOpen: { lineId, blockId in
                if let lineId, let found = data.resolve(lineId) { sheet = .stone(found.stone, line: found.line) }
                else if let b = data.blocks.first(where: { $0.id == blockId }) { sheet = .stone(b, line: nil) }
            },
            onShowOnMap: showOnMap,
            onDirections: { id in if let b = data.blocks.first(where: { $0.id == id }) { openDirections(lat: b.lat, lon: b.lon) } },
            onGrade: { sheet = .grade },
            onTick: tick,
            onProject: { h in ascents.toggleProject(lineRef(h), isProject: guide.projectIds.contains(h.lineId ?? "")) }
        )
    }

    private func tick(_ h: LineSearchHit) {
        guard let id = h.lineId else { return }
        let done = guide.doneIds.contains(id)
        let stone = data.blocks.first { $0.id == h.blockId }
        ascents.tap(PendingAscent(ref: lineRef(h), lineName: h.lineName, stoneName: stoneName(h.blockName), photo: h.photoPath, linePath: h.linePath,
                                  wasProject: guide.projectIds.contains(id), entry: done ? ascents.entry(id, in: stone) : nil), done: done)
    }

    /// La línea tal como la necesita el diario.
    private func lineRef(_ h: LineSearchHit) -> JournalLineRef {
        // Sin nombre, «Vía N»: la misma con la que sale en su ficha y en el diario.
        let stone = data.blocks.first { $0.id == h.blockId }
        let title = stone?.lines.first { $0.id == h.lineId }.flatMap { stone?.lineTitle($0) }
        return JournalLineRef(schoolId: h.schoolId, schoolName: h.schoolName, sectorName: h.sectorName, discipline: h.discipline ?? "BOULDER",
                       blockId: h.blockId, lineId: h.lineId ?? "", viaName: title ?? h.lineName ?? h.blockName, grade: h.grade)
    }

    @ViewBuilder private func page(_ t: SchoolTab) -> some View {
        switch t {
        case .map: EmptyView()
        case .blocks:
            GuidePage(school: school, model: guide, hours: hours, actions: guideActions)
        case .weather:
            if let f = vm.forecast {
                SchoolWeatherTab(school: school, forecast: f) { sheet = .day($0) }
            } else {
                WeatherPending(error: vm.loading ? nil : vm.errorText ?? L("error_unknown")) { Task { await vm.load(school: school) } }
                    .padding(.horizontal, Floating.side)
            }
        case .notes:
            VStack(spacing: 10) {
                NotesSectionView(notes: vm.notes, publishing: vm.publishing,
                                 onPublish: { text, image in await vm.publishNote(schoolId: school.id, text: text, image: image) },
                                 onVote: { note, v in Task { await vm.voteNote(note, value: v) } },
                                 schoolName: school.name, failed: vm.notesFailed) { Task { await vm.loadNotes(schoolId: school.id) } }
                if !vm.monthlyScores.isEmpty {
                    MonthlyStatsSection(scores: vm.monthlyScores, bestRange: vm.monthlyBestRange).padding(.horizontal, Floating.side)
                }
            }
        }
    }

    // MARK: - Qué pasa al tocar

    /// Piedra → su ficha; sector o parking → la corta.
    func open(_ b: Block, line: String? = nil) {
        // La tarjeta abierta del todo taparía el sitio al que se acaba de ir.
        if stage == .full { stage = .hours }
        sheet = b.isStone ? .stone(b, line: line) : .place(b)
    }

    /// «Ver en el mapa» desde la guía: la señala sin abrirla.
    func showOnMap(_ blockId: String) {
        guard let b = data.blocks.first(where: { $0.id == blockId }) else { return }
        select(.map)
        if stage == .full { stage = .hours }
        map.point(at: b, blocks: data.blocks)
    }

    /// La copia guardada puede traer las piedras sin sus líneas: se vuelve a intentar cuando cambia cualquiera de las dos.
    private var linesLoaded: Int { data.blocks.reduce(0) { $0 + 1 + $1.lines.count } }

    private func openPending() {
        guard let via = pendingVia, let found = data.resolve(via) else { return }
        pendingVia = nil
        map.goTo(found.stone, blocks: data.blocks)
        // La escuela puede estar entrando todavía: apilar dos cosas a la vez pierde la segunda.
        after { open(found.stone, line: found.line) }
    }

    /// Han llegado las piedras y la que se buscaba no está: se dice, en vez de dejar esperando a quien venía a verla.
    func giveUpPending() {
        openPending()
        startProposing(waiting: false)
        guard pendingVia != nil else { return }
        pendingVia = nil
        ErrorPresenter.shared.show(L("esc_stone_gone"))
    }

    func refresh() async {
        async let detail: Void = vm.load(school: school)
        async let people: Void = presence.load(quiet: true)
        await reloadStones()
        await guide.loadIfNeeded(schoolId: school.id, schoolName: school.name, force: true)
        await guide.loadOverview(schoolId: school.id)
        _ = await (detail, people)
    }

    func reloadStones() async { _ = await data.reloadBlocks(school: school, selectedId: nil) }

    private func followUser() {
        let bridge = AppDependencies.shared.locationBridge
        guard locationKey == nil, bridge.hasPermission() else { return }
        locationKey = bridge.startStream { at in
            DispatchQueue.main.async { user = CLLocationCoordinate2D(latitude: at.lat, longitude: at.lon) }
        }
    }

    // MARK: - Proponer

    /// Llega con la foto de «Aportar» o a seguir con algo a medias: se empieza solo. Los cambios de una piedra esperan a que lleguen
    /// ella y sus líneas; `waiting` false = ya no van a llegar más.
    private func startProposing(waiting: Bool = true) {
        guard let start = pendingStart else { return }
        switch start {
        case .photo(let shot):
            pendingStart = nil
            whenArrived { select(.map); go(stone.start(with: shot.seen(from: school))) }
        case .draft(let key) where key.isEdit:
            guard let block = data.blocks.first(where: { $0.id == key.id }), !waiting || !block.lines.isEmpty else {
                if !waiting { pendingStart = nil; ErrorPresenter.shared.show(L("esc_stone_gone")) }
                return
            }
            pendingStart = nil
            map.goTo(block, blocks: data.blocks)
            whenArrived { sheet = .editLines(block, line: nil, resuming: true) }
        case .draft(let key):
            pendingStart = nil
            guard let draft = StoneDraftStore.load(key) else { return }
            whenArrived { select(.map); go(stone.resume(draft, id: key.id)) }
        }
    }

    /// La escuela puede estar entrando todavía: apilar dos cosas a la vez pierde la segunda.
    private func whenArrived(_ what: @escaping () -> Void) {
        after { Presenting.whenFree(show: { _ in what() }, giveUp: what) }
    }
}

/// Lo que se pide al entrar, una vez. Con `.task` se cancelaría al abrir una piedra, que se apila encima, y se repetiría al volver.
private struct SchoolDetailLoading: ViewModifier {
    let screen: SchoolDetailView
    @State private var started = false
    func body(content: Content) -> some View {
        content.onAppear {
            guard !started else { return }
            started = true
            let s = screen, id = screen.school.id
            Task { await s.vm.load(school: s.school) }
            Task { await s.reloadStones(); s.giveUpPending() }
            Task { await s.data.loadAdminFlag() }
            Task { await s.data.loadOrientations(schoolId: id) }
            Task { await s.presence.load(quiet: true) }
            Task { await s.restrictions.load(schoolId: id) }
            Task { await s.sectorHours.load(schoolId: id) }
            s.approaches.load(schoolId: id)
        }
    }
}

extension View {
    /// Avisa de lo que ocupa cuando cambia más de un punto.
    func readHeight(_ onChange: @escaping (CGFloat) -> Void) -> some View {
        onGeometryChange(for: CGFloat.self, of: { $0.size.height.rounded() }, action: onChange)
    }
}

/// Abre una escuela de la que solo se sabe el id (enlaces, avisos).
struct SchoolDetailLoaderView: View {
    let schoolId: String
    /// La línea (id o nombre) que se abre al llegar.
    var openVia: String?
    /// Lo que se viene a proponer.
    var start: SchoolStart?
    @State private var school: School?
    @State private var error: String?
    @State private var attempt = 0
    @Environment(\.dismiss) private var dismiss
    /// Lo que se espera al servidor antes de tirar de lo guardado o decir que no llega.
    private static let limit: UInt64 = 12_000_000_000

    var body: some View {
        if let school {
            SchoolDetailView(school: school, openVia: openVia, start: start)
        } else {
            VStack(spacing: Floating.gap) {
                FloatingHeader {
                    FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back")) { dismiss() }.frame(width: 40)
                    Spacer(minLength: 0)
                }
                if let error {
                    MessageCard(title: error, action: L("common_retry")) { load() }
                    Spacer(minLength: 0)
                } else {
                    SkeletonSchoolDetail()
                }
            }
            .padding(.horizontal, Floating.side)
            .background(Cumbre.bg.ignoresSafeArea())
            .navigationBarHidden(true)
            // Una sola vez y sin atarla a la vista: con `.task`, apilar otra pantalla encima la cortaba a medias.
            .onAppear { if attempt == 0 { load() } }
        }
    }

    private func load() {
        attempt += 1
        let mine = attempt
        error = nil
        Task {
            do {
                let found = try await AppDependencies.shared.container.getSchoolById.invoke(id: schoolId)
                arrive(found)
            } catch {
                await fallBack(mine, ErrorPresenter.friendly(error, fallback: L("error_unknown")))
            }
        }
        Task {
            try? await Task.sleep(nanoseconds: Self.limit)
            await fallBack(mine, L("error_slow"))
        }
    }

    private func arrive(_ found: School) { if school == nil { school = found } }

    /// El servidor falla o no contesta: la escuela tal como está en el móvil y, si no está, el aviso con su «Reintentar».
    private func fallBack(_ mine: Int, _ message: String) async {
        guard mine == attempt, school == nil, error == nil else { return }
        let known = (try? await AppDependencies.shared.container.cachedSchools?.load()) ?? []
        if let found = known.first(where: { $0.id == schoolId }) { arrive(found) }
        else if mine == attempt, school == nil { error = message }
    }
}
