import CoreLocation
import Shared
import SwiftUI

/// Lo que se abre encima de la lista.
enum MeetupSheet: Identifiable, Hashable {
    case create, alert, filters, help
    case detail(String)
    var id: String {
        switch self {
        case .create: return "create"
        case .alert: return "alert"
        case .filters: return "filters"
        case .help: return "help"
        case .detail(let id): return "detail_\(id)"
        }
    }
    /// La ficha y los avisos se apilan, con la barra de pestañas a la vista; crear, los filtros y la ayuda suben desde abajo.
    var isPage: Bool { switch self { case .detail, .alert: return true; default: return false } }
}

/// Quedadas: el mapa detrás y las tarjetas encima. Gemela de `MeetupsScreen.kt`.
struct MeetupsView: View {
    @StateObject private var vm = MeetupsViewModel()
    @StateObject private var tray = MapTrayState()
    @StateObject private var map = PinMapState()
    @State private var selected: String?
    @State private var sheet: MeetupSheet?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        NavigationStack {
            screen.toolbar(.hidden, for: .navigationBar)
                .navigationDestination(item: only(pages: true), destination: sheetView)
        }
        .onTabReselect(.meetups) { if sheet?.isPage == true { sheet = nil } else { tray.scrollToTop(); map.home() } }
        .sheet(item: only(pages: false), content: sheetView)
        // Los avisos, crear y la ficha cambian lo que se ve aquí: al volver, la campana y la lista tienen que decir la verdad.
        .onChange(of: sheet) { _, s in if s == nil { Task { await vm.comeBack() } } }
        .onChange(of: scenePhase) { _, phase in if phase == .active { Task { await vm.comeBack() } } }
    }

    private var screen: some View {
        let shown = vm.shown
        let listing = vm.listing
        let places = listing.places(meetups: shown)
        let count = trayCount(loading: vm.loading && vm.meetups.isEmpty, failed: vm.failed && vm.meetups.isEmpty) {
            shown.isEmpty ? L("fl_meetups_none") : LP("fl_meetups", shown.count)
        }
        let me = vm.me.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
        return MapTrayScaffold(state: tray, onRefresh: { await Task { await vm.load() }.value }, card: pinCard(places)) { insets in
            PinMap(pins: places.map(pin), paint: PinImages.paint, state: map, user: me,
                   frame: tray.measured ? trayFrame(places.map { GeoSpot(lat: $0.spot.lat, lon: $0.spot.lon) }, lat: vm.me?.lat, lon: vm.me?.lon) : nil,
                   frameKey: "\(vm.me != nil)|\(places.map(\.id).sorted())", padding: PinMapPadding(top: insets.top, bottom: insets.bottom, sides: PinMapPadding.besideButtons), onSelect: { id in
                selected = id
                if let p = places.first(where: { $0.id == id }) { map.visit(lat: p.spot.lat, lon: p.spot.lon) }
            }, onTapEmpty: { selected = nil; map.leave() })
        } mapControls: { collapsed in
            TrayMapControls(tray: tray, map: map, lat: vm.me?.lat, lon: vm.me?.lon, collapsed: collapsed) { Task { await vm.refreshLocation() } }
        } header: {
            header(shown.count)
        } controls: {
            HStack(spacing: 6) {
                FloatingSegmented(segments: [
                    FloatingSegment(MeetupPlaceKind.all, L("meetups_place_all")), FloatingSegment(MeetupPlaceKind.rock, L("meetups_place_rock")),
                    FloatingSegment(MeetupPlaceKind.gym, L("meetups_place_gym"))
                ], selected: vm.kind) { vm.kind = $0; selected = nil }
                FloatingRoundButton(icon: "slider.horizontal.3", label: L("fl_filters"), count: vm.activeFilters) { sheet = .filters }.guideTarget("meetups.filters")
            }
        } miniBar: {
            FloatingMiniBar(title: count, subtitle: next(shown)) { tray.mapOnly = false }
        } rows: {
            TrayCountPill(text: count, tray: tray, map: map)
            if shown.isEmpty { placeholder } else {
                ForEach(shown.prefix(tray.visibleRows), id: \.id) { m in
                    MeetupCard(meetup: vm.withMyGear(m), distanceKm: listing.distanceKm(m: m, from: vm.me)?.doubleValue,
                               highlighted: listing.placeId(m: m) == selected, score: { vm.score(m, $0) }) { sheet = .detail(m.id) }
                        .trayAnchor(m.id).trayCard()
                }
            }
        }
        .guideHost("meetups")
        .onChange(of: "\(vm.kind)|\(vm.activeFilters)|\(vm.schoolId ?? "")") { _, _ in tray.resetRows() }
        .onAppear { Task { await vm.comeBack() } }
        .task(id: shown.map(\.id)) { await vm.loadScores(shown) }
    }

    private func only(pages: Bool) -> Binding<MeetupSheet?> {
        Binding(get: { sheet.flatMap { $0.isPage == pages ? $0 : nil } }, set: { next in if next != nil || sheet?.isPage == pages { sheet = next } })
    }

    /// El sitio tocado en el mapa: cuántas quedadas hay y la próxima. Con una se abre; con varias se va a la primera de la lista.
    private func pinCard(_ places: [MeetupPlace]) -> AnyView? {
        guard let p = places.first(where: { $0.id == selected }), let first = p.meetups.min(by: { firstDay($0) < firstDay($1) }) else { return nil }
        let only = p.meetups.count == 1 ? first : nil
        let open = only.map { m in PinCardAction(label: L("tc_open_meetup")) { sheet = .detail(m.id) } }
            ?? PinCardAction(label: L("tc_in_list")) { showInList(p) }
        return AnyView(PinCard(title: first.placeName ?? first.schoolName ?? first.name,
                               detail: "\(LP("fl_meetups", p.meetups.count)) · \(MeetupDays.label(firstDay(first)))",
                               lat: p.spot.lat, lon: p.spot.lon, open: open, onClose: { selected = nil; map.leave() }) {
            PinCardIcon(image: p.isGym ? Image("gym_ic_gym") : Image(systemName: "person.3.fill"), tint: p.isGym ? rainBlue : Cumbre.terra)
        })
    }

    private func showInList(_ p: MeetupPlace) {
        let shown = vm.shown, listing = vm.listing
        guard let i = shown.firstIndex(where: { listing.placeId(m: $0) == p.id }) else { return }
        tray.ensureRow(i)
        tray.reveal(shown[i].id)
    }

    private func firstDay(_ m: Meetup) -> String { m.days.min() ?? m.lastDay }

    private func pin(_ p: MeetupPlace) -> MapPin {
        let on = p.id == selected
        return MapPin(id: p.id, lat: p.spot.lat, lon: p.spot.lon, image: PinKey.meetups(p.meetups.count, gym: p.isGym, selected: on), order: on ? 1 : 0)
    }

    /// «La próxima: Zarzalejo, Jue 24».
    private func next(_ shown: [Meetup]) -> String {
        guard let m = shown.min(by: { firstDay($0) < firstDay($1) }) else { return L("meetups_screen_v2_crea_una_para_quedar_a") }
        return L("fl_meetups_next", m.placeName ?? m.schoolName ?? m.name, MeetupDays.label(firstDay(m)))
    }

    private func header(_ count: Int) -> some View {
        FloatingHeader {
            HStack(spacing: 6) {
                Text(L("meetups_title")).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                    .accessibilityAddTraits(.isHeader)
                if count > 0 { MutedText("\(count)") }
            }
            .padding(.leading, 13).frame(maxWidth: .infinity, alignment: .leading)
            FloatingHeaderIcon(icon: "arrow.clockwise", label: L("meetups_screen_v2_recargar")) { Task { await vm.load() } }.frame(width: 40)
            FloatingHeaderIcon(icon: vm.alertOn ? "bell" : "bell.slash", label: L("meetups_screen_v2_configurar_alertas"), tint: vm.alertOn ? Cumbre.terra : Cumbre.ink2) {
                sheet = .alert
            }
            .frame(width: 40).guideTarget("meetups.alert")
            FloatingHeaderIcon(icon: "questionmark.circle", label: L("Ayuda")) { if !GuideStore.shared.start("meetups") { sheet = .help } }
                .frame(width: 40).guidePulse("meetups")
            FloatingAction(label: L("fl_meetups_create"), icon: "plus") { sheet = .create }.guideTarget("meetups.create")
        }
    }

    /// Sin nada que enseñar: cargando, sin red, sin quedadas o ninguna con esos filtros.
    @ViewBuilder private var placeholder: some View {
        if vm.loading {
            ForEach(0..<3, id: \.self) { _ in SkeletonCard().shimmer().floatingCard().trayCard() }
        } else if vm.failed {
            MessageCard(title: L(vm.offline ? "meetups_offline" : "meetups_screen_v2_no_se_pudo_cargar"), action: L("common_retry")) { Task { await vm.load() } }.trayCard()
        } else if vm.activeFilters > 0 || vm.kind != .all {
            MessageCard(title: L("meetups_empty_filters"), action: L("fl_filters_clear")) { vm.kind = .all; vm.clearFilters() }.trayCard()
        } else {
            MessageCard(title: L("meetups_empty"), text: L("meetups_screen_v2_crea_una_para_quedar_a"), action: L("meetups_create")) { sheet = .create }.trayCard()
        }
    }

    @ViewBuilder private func sheetView(_ s: MeetupSheet) -> some View {
        switch s {
        case .create:
            NavigationStack {
                CreateMeetupView { id in
                    // Recién creada, se enseña: ahí está el botón de invitar.
                    sheet = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { sheet = .detail(id) }
                }
            }
            .risen()
        case .detail(let id): MeetupDetailView(meetupId: id)
        case .alert: MeetupAlertPage().toolbar(.hidden, for: .navigationBar)
        case .filters: MeetupsFilterSheet(vm: vm)
        case .help: HelpSheet(topicKey: "meetups")
        }
    }
}
