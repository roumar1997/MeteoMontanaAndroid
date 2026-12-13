import SwiftUI
import Shared
import CoreLocation
import MapLibre

// ── ViewModel ──────────────────────────────────────────────────────────────

@MainActor
final class MeetupsViewModel: ObservableObject {
    @Published var meetups: [Meetup] = []
    @Published var loading = false
    @Published var error: String?
    @Published var alertEnabled: Bool = false
    @Published var alertDaysCsv: String?

    // Filters (persisted in UserDefaults)
    @Published var filterRelation: String?    // nil = todas, "following"
    @Published var filterPrivacy: String?     // nil | "FOLLOWERS" | "WOMEN"
    @Published var filterMaxDistanceKm: Double?
    @Published var filterDiscipline: String?  // nil | "BOULDER" | "ROUTE" | "BOTH"
    @Published var filterDays: Set<String> = []
    @Published var filterSchoolId: String?
    @Published var filterSchoolName: String?

    // User location
    @Published var userLat: Double?
    @Published var userLon: Double?

    // Day scores: key = "schoolId_isoDate" -> score
    @Published var dayScores: [String: Int] = [:]

    // Gender (for WOMEN gate)
    @Published var myGender: String?

    private let getMeetups = AppDependencies.shared.container.getMeetups
    private let getMeetupAlert = AppDependencies.shared.container.getMeetupAlert
    private let setMeetupAlert = AppDependencies.shared.container.setMeetupAlert
    private let getRangeScores = AppDependencies.shared.container.getRangeScores
    private let getProfile = AppDependencies.shared.container.getMyProfile

    private static let prefsKey = "meetups_filters"

    init() {
        restoreFilters()
        Task { await load() }
        Task { await loadAlert() }
        Task { await loadLocation() }
        Task { await loadGender() }
    }

    /// Sin red conocida: el fallo de carga es «sin conexión», no un error del servidor.
    var isOffline: Bool { !(AppDependencies.shared.container.networkMonitor?.isOnlineNow() ?? true) }

    func load(relation: String? = nil) async {
        loading = true
        error = nil
        let rel = relation ?? filterRelation
        do {
            if let uc = getMeetups {
                let result = try await uc.execute(
                    schoolId: filterSchoolId,
                    date: nil,
                    relation: rel
                )
                meetups = result
            }
        } catch {
            self.error = error.localizedDescription
        }
        loading = false
    }

    func setFilter(_ relation: String?) {
        filterRelation = relation
        persistFilters()
        Task { await load(relation: relation) }
    }

    func setFilterPrivacy(_ privacy: String?) {
        filterPrivacy = privacy
        persistFilters()
    }

    func setFilterMaxDistance(_ km: Double?) {
        filterMaxDistanceKm = km
        persistFilters()
    }

    func setFilterDiscipline(_ disc: String?) {
        filterDiscipline = disc
        persistFilters()
    }

    func toggleFilterDay(_ day: String) {
        if filterDays.contains(day) { filterDays.remove(day) }
        else { filterDays.insert(day) }
    }

    func clearFilterDays() { filterDays.removeAll() }

    func setFilterSchool(id: String?, name: String?) {
        filterSchoolId = id
        filterSchoolName = name
        persistFilters()
        Task { await load() }
    }

    @Published var alertSchoolId: String?
    @Published var alertSchoolName: String?
    @Published var alertDiscipline: String?
    @Published var alertPrivacy: String?
    @Published var alertMaxDistanceKm: Int32?
    @Published var alertError: String?

    func loadAlert() async {
        do {
            let state = try await getMeetupAlert.execute()
            alertEnabled = state.enabled
            alertDaysCsv = state.daysCsv
            alertSchoolId = state.schoolId
            alertSchoolName = state.schoolName
            alertDiscipline = state.discipline
            alertPrivacy = state.privacy
            alertMaxDistanceKm = state.maxDistanceKm?.int32Value
        } catch {}
    }

    /// Guarda la alerta con todos sus filtros (espejo del backend completo).
    func saveAlert(enabled: Bool, daysCsv: String?, schoolId: String?,
                   discipline: String?, privacy: String?, maxDistanceKm: Int32?) async {
        alertError = nil
        do {
            var lat: Double? = nil
            var lon: Double? = nil
            if maxDistanceKm != nil, let lp = AppDependencies.shared.container.locationProvider {
                let loc = try? await lp.current()
                lat = loc?.lat
                lon = loc?.lon
            }
            let state = try await setMeetupAlert.execute(
                enabled: enabled, daysCsv: daysCsv, schoolId: schoolId,
                discipline: discipline, privacy: privacy,
                maxDistanceKm: maxDistanceKm.map { KotlinInt(int: $0) },
                userLat: lat.map { KotlinDouble(double: $0) },
                userLon: lon.map { KotlinDouble(double: $0) }
            )
            alertEnabled = state.enabled
            alertDaysCsv = state.daysCsv
            alertSchoolId = state.schoolId
            alertSchoolName = state.schoolName
            alertDiscipline = state.discipline
            alertPrivacy = state.privacy
            alertMaxDistanceKm = state.maxDistanceKm?.int32Value
        } catch {
            if error.localizedDescription.contains("GENDER_REQUIRED") {
                alertError = L("Para filtrar por No Mixto necesitas indicar tu género como Mujer en tu perfil.")
            } else {
                alertError = error.localizedDescription
            }
        }
    }

    func loadLocation() async {
        do {
            guard let lp = AppDependencies.shared.container.locationProvider else { return }
            let loc = try await lp.current()
            userLat = loc?.lat
            userLon = loc?.lon
        } catch {}
    }

    func loadGender() async {
        do {
            let p = try await getProfile.invoke()
            myGender = p.gender
        } catch {}
    }

    func loadAllDayScores(schoolIds: [String], days: [String]) {
        guard !schoolIds.isEmpty, !days.isEmpty else { dayScores = [:]; return }
        Task {
            do {
                let results = try await getRangeScores.invoke(ids: schoolIds, dates: days)
                var map: [String: Int] = [:]
                for school in results {
                    for day in school.days {
                        map["\(school.id)_\(day.date)"] = Int(day.score)
                    }
                }
                dayScores = map
            } catch {}
        }
    }

    // ── Persistence ──

    private func persistFilters() {
        var d: [String: Any] = [:]
        if let r = filterRelation { d["relation"] = r }
        if let p = filterPrivacy { d["privacy"] = p }
        if let km = filterMaxDistanceKm { d["maxDistanceKm"] = km }
        if let disc = filterDiscipline { d["discipline"] = disc }
        if let sid = filterSchoolId { d["schoolId"] = sid }
        if let sn = filterSchoolName { d["schoolName"] = sn }
        UserDefaults.standard.set(d, forKey: Self.prefsKey)
    }

    private func restoreFilters() {
        guard let d = UserDefaults.standard.dictionary(forKey: Self.prefsKey) else { return }
        filterRelation = d["relation"] as? String
        filterPrivacy = d["privacy"] as? String
        filterMaxDistanceKm = d["maxDistanceKm"] as? Double
        filterDiscipline = d["discipline"] as? String
        filterSchoolId = d["schoolId"] as? String
        filterSchoolName = d["schoolName"] as? String
    }
}

// ── List view ──────────────────────────────────────────────────────────────

struct MeetupsView: View {
    @StateObject private var vm = MeetupsViewModel()
    @State private var filtersOpen = false
    @State private var showMap = true
    @State private var showWomenGateDialog = false
    @State private var activeSheet: MeetupSheet?
    /// «Todas | Roca | Rocódromo» (0, 1, 2).
    @State private var placeFilter = 0

    // Filters applied locally
    private var displayedMeetups: [Meetup] {
        var list = vm.meetups
        if placeFilter == 1 { list = list.filter { !$0.isGymMeetup } } else if placeFilter == 2 { list = list.filter { $0.isGymMeetup } }
        if let priv = vm.filterPrivacy { list = list.filter { $0.privacy == priv } }
        if let maxKm = vm.filterMaxDistanceKm, let lat = vm.userLat, let lon = vm.userLon {
            list = list.filter { m in
                guard let sLat = m.schoolLat?.doubleValue, let sLon = m.schoolLon?.doubleValue else { return true }
                return Geo.shared.haversineKm(lat1: lat, lon1: lon, lat2: sLat, lon2: sLon) <= maxKm
            }
        }
        if !vm.filterDays.isEmpty {
            list = list.filter { meetup in meetup.days.contains(where: { vm.filterDays.contains($0) }) }
        }
        if let disc = vm.filterDiscipline {
            list = list.filter { $0.discipline == disc || $0.discipline == "BOTH" || $0.discipline == nil }
        }
        return list
    }

    private func distanceFor(_ meetup: Meetup) -> Double? {
        guard let lat = vm.userLat, let lon = vm.userLon,
              let sLat = meetup.schoolLat?.doubleValue,
              let sLon = meetup.schoolLon?.doubleValue else { return nil }
        return Geo.shared.haversineKm(lat1: lat, lon1: lon, lat2: sLat, lon2: sLon)
    }

    private var activeFilterCount: Int {
        var c = 0
        if vm.filterRelation != nil { c += 1 }
        if vm.filterPrivacy != nil { c += 1 }
        if vm.filterMaxDistanceKm != nil { c += 1 }
        if vm.filterDiscipline != nil { c += 1 }
        if vm.filterSchoolName != nil { c += 1 }
        c += vm.filterDays.count
        return c
    }

    private func clearFilters() {
        vm.setFilter(nil)
        vm.setFilterPrivacy(nil)
        vm.setFilterMaxDistance(nil)
        vm.setFilterDiscipline(nil)
        vm.clearFilterDays()
        vm.setFilterSchool(id: nil, name: nil)
    }

    private var toolbarRow: some View {
        WeightedRow(spacing: 6) {
            Button { withAnimation { showMap.toggle() } } label: {
                toolbarPill(on: showMap) { toolbarText(L("MAPA")) }
            }
            .buttonStyle(.plain)

            toolbarPill(on: filtersOpen || activeFilterCount > 0) {
                toolbarText(activeFilterCount > 0 ? L("FILTROS · %@", activeFilterCount) : L("FILTROS"))
                if activeFilterCount > 0 {
                    Button { clearFilters() } label: {
                        Image(systemName: "xmark").font(.system(size: 10, weight: .bold))
                            .frame(width: 24, height: 24)
                            .background(Color.white.opacity(0.22), in: Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(L("LIMPIAR"))
                }
            }
            .onTapGesture { withAnimation(.easeInOut(duration: 0.2)) { filtersOpen.toggle() } }
            .accessibilityAddTraits(.isButton)
            .guideTarget("meetups.filters")
            .rowWeight(1.6)
        }
        .padding(.horizontal, 12)
    }

    private func toolbarPill<C: View>(on: Bool, @ViewBuilder _ content: () -> C) -> some View {
        HStack(spacing: 3) { content() }
            .foregroundStyle(on ? Color.white : Cumbre.ink2)
            .padding(.horizontal, 6)
            .frame(maxWidth: .infinity, minHeight: 40)
            .background(on ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
            .overlay(Capsule().stroke(on ? Cumbre.terraFill : Cumbre.rule, lineWidth: 1))
            .contentShape(Capsule())
    }

    private func toolbarText(_ t: String) -> some View {
        Text(t).font(Cumbre.mono(11, .bold)).tracking(0.8).lineLimit(1).minimumScaleFactor(0.7)
    }

    private var filterSections: some View {
        VStack(alignment: .leading, spacing: 10) {
                // TIPO DE GRUPO
                FilterGroupLabel(text: L("TIPO DE GRUPO"))
                FlowLayoutView {
                    FilterPill(label: L("Todos"), selected: vm.filterRelation == nil && vm.filterPrivacy == nil) {
                        vm.setFilter(nil); vm.setFilterPrivacy(nil)
                    }
                    FilterPill(label: L("Seguidos"), selected: vm.filterRelation == "following") {
                        vm.setFilter(vm.filterRelation == "following" ? nil : "following")
                    }
                    FilterPill(label: L("Seguidos/Seguidores"), selected: vm.filterPrivacy == "FOLLOWERS") {
                        vm.setFilterPrivacy(vm.filterPrivacy == "FOLLOWERS" ? nil : "FOLLOWERS")
                    }
                    FilterPill(label: L("No mixto"), selected: vm.filterPrivacy == "WOMEN") {
                        if vm.filterPrivacy == "WOMEN" {
                            vm.setFilterPrivacy(nil)
                        } else if vm.myGender == "WOMAN" {
                            vm.setFilterPrivacy("WOMEN")
                        } else {
                            showWomenGateDialog = true
                        }
                    }
                }

                // DISTANCIA
                FilterGroupLabel(text: L("DISTANCIA"))
                FlowLayoutView {
                    FilterPill(label: L("Cualquiera"), selected: vm.filterMaxDistanceKm == nil) { vm.setFilterMaxDistance(nil) }
                    FilterPill(label: L("< 25 km"), selected: vm.filterMaxDistanceKm == 25) { vm.setFilterMaxDistance(25) }
                    FilterPill(label: L("< 50 km"), selected: vm.filterMaxDistanceKm == 50) { vm.setFilterMaxDistance(50) }
                    FilterPill(label: L("< 100 km"), selected: vm.filterMaxDistanceKm == 100) { vm.setFilterMaxDistance(100) }
                    FilterPill(label: L("< 200 km"), selected: vm.filterMaxDistanceKm == 200) { vm.setFilterMaxDistance(200) }
                    FilterPill(label: L("< 500 km"), selected: vm.filterMaxDistanceKm == 500) { vm.setFilterMaxDistance(500) }
                }

                // DISCIPLINA
                FilterGroupLabel(text: L("DISCIPLINA"))
                FlowLayoutView {
                    FilterPill(label: L("Cualquiera"), selected: vm.filterDiscipline == nil) { vm.setFilterDiscipline(nil) }
                    FilterPill(label: L("Bloque"), selected: vm.filterDiscipline == "BOULDER") { vm.setFilterDiscipline("BOULDER") }
                    FilterPill(label: L("Vía"), selected: vm.filterDiscipline == "ROUTE") { vm.setFilterDiscipline("ROUTE") }
                    FilterPill(label: L("Ambas"), selected: vm.filterDiscipline == "BOTH") { vm.setFilterDiscipline("BOTH") }
                }

                // DIAS
                FilterGroupLabel(text: L("DÍAS"))
                let nextDays = generateNextDays(14)
                FlowLayoutView {
                    FilterPill(label: L("Cualquier día"), selected: vm.filterDays.isEmpty) {
                        vm.clearFilterDays()
                    }
                    ForEach(nextDays, id: \.iso) { d in
                        FilterPill(label: d.label, selected: vm.filterDays.contains(d.iso)) {
                            vm.toggleFilterDay(d.iso)
                        }
                    }
                }

                // ESCUELA
                FilterGroupLabel(text: L("ESCUELA"))
                HStack(spacing: 8) {
                    Text(vm.filterSchoolName ?? L("Buscar escuela..."))
                        .font(.system(size: 13))
                        .foregroundColor(vm.filterSchoolName != nil ? Cumbre.ink : Cumbre.ink.opacity(0.5))
                        .onTapGesture { activeSheet = .schoolFilter }
                    if vm.filterSchoolName != nil {
                        Button {
                            vm.setFilterSchool(id: nil, name: nil)
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.caption).foregroundColor(Cumbre.ink.opacity(0.4))
                        }
                    }
                }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // ── Header ──
                HStack(spacing: 8) {
                    // Solo "QUEDADAS" (y cuántas hay si hay): sin el "Quedar a escalar" de relleno cuando está vacío,
                    // que repetía lo que ya dice el título (Álvaro, 2026-10-14).
                    VStack(alignment: .leading, spacing: 2) {
                        Text("QUEDADAS")
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .tracking(1.8)
                            .foregroundColor(Cumbre.ink.opacity(0.6))
                        if !displayedMeetups.isEmpty {
                            Text(L("%@ activas", displayedMeetups.count))
                                .font(.headline)
                        }
                    }
                    Spacer()
                    GuideHelpButton(topicKey: "meetups")
                    // Agrupados en una píldora, como el resto de cabeceras de
                    // esta sesión — se quedaron sueltos aquí, era el único
                    // sitio que aún se veía "antiguo" (Rodrigo, con captura,
                    // 2026-08-21).
                    HStack(spacing: 0) {
                        Button { Task { await vm.load() } } label: {
                            Image(systemName: "arrow.clockwise").font(.system(size: 20)).foregroundColor(Cumbre.ink)
                                .frame(width: 42, height: 42)
                        }
                        Button { activeSheet = .alert } label: {
                            Image(systemName: vm.alertEnabled ? "bell.fill" : "bell")
                                .font(.system(size: 20))
                                .foregroundColor(vm.alertEnabled ? Cumbre.terra : Cumbre.ink.opacity(0.5))
                                .frame(width: 42, height: 42)
                        }
                        .guideTarget("meetups.alert")
                        Button { activeSheet = .create } label: {
                            Image(systemName: "plus").font(.system(size: 22, weight: .semibold)).foregroundColor(Cumbre.terra)
                                .frame(width: 42, height: 42)
                        }
                        .guideTarget("meetups.create")
                    }
                    .padding(.horizontal, 2)
                    .background(Cumbre.paper, in: Capsule())
                    .overlay(Capsule().stroke(Cumbre.rule, lineWidth: 1))
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Cumbre.bg)
                .overlay(Divider(), alignment: .bottom)

                PlaceSegmented(options: [L("meetups_place_all"), L("meetups_place_rock"), L("meetups_place_gym")], selected: placeFilter) {
                    placeFilter = $0
                }
                .padding(.top, 6)

                // Una fila como en Escuelas: MAPA (sí o no) y FILTROS (n) con su ✕.
                toolbarRow
                    .padding(.vertical, 6)
                Divider()

                // ── TODO en un ScrollView: coach marks + mapa + filtros + lista
                // (asi el mapa scrollea con el resto, como en la pantalla de escuelas).
                ScrollView {
                    LazyVStack(spacing: 0, pinnedViews: []) {

                // ── Coach marks ──

                // ── Mapa desplegable (dentro del scroll) ──
                MeetupsMapPanel(
                    meetups: displayedMeetups,
                    userLat: vm.userLat,
                    userLon: vm.userLon,
                    maxDistanceKm: vm.filterMaxDistanceKm,
                    onSchoolSelected: { schoolId in
                        let name = displayedMeetups.first(where: { $0.schoolId == schoolId })?.schoolName
                        vm.setFilterSchool(id: schoolId, name: name)
                        showMap = false
                    },
                    onRadiusChange: { vm.filterMaxDistanceKm = $0 },
                    show: showMap,
                    inlineHeight: filtersOpen ? max(130, UIScreen.main.bounds.height * 0.2) : 240
                )

                // ── Content ──
                if vm.loading && vm.meetups.isEmpty {
                    SkeletonList(count: 3, dividers: false) { SkeletonCard() }.padding(.vertical, 6)
                } else if vm.error != nil && vm.meetups.isEmpty {
                    VStack(spacing: 12) {
                        Text(vm.isOffline ? NSLocalizedString("meetups_offline", comment: "") : NSLocalizedString("No se pudo cargar", comment: ""))
                            .multilineTextAlignment(.center).padding(.horizontal, 24)
                            .foregroundColor(Cumbre.ink.opacity(0.6))
                        Button(NSLocalizedString("common_retry", comment: "")) { Task { await vm.load() } }
                            .foregroundColor(Cumbre.terra)
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 60)
                } else if displayedMeetups.isEmpty {
                    VStack(spacing: 12) {
                        Image(systemName: "person.3").font(.system(size: 40))
                            .foregroundColor(Cumbre.ink.opacity(0.4))
                        Text(NSLocalizedString("meetups_empty", comment: "")).foregroundColor(Cumbre.ink.opacity(0.6))
                        Text("Crea una para quedar a escalar")
                            .font(.footnote).foregroundColor(Cumbre.ink.opacity(0.5))
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 60)
                } else {
                    ForEach(displayedMeetups, id: \.id) { meetup in
                        Button {
                            if meetup.joined {
                                activeSheet = .chat(meetup.conversationId, meetup.name)
                            } else {
                                activeSheet = .detail(meetup.id)
                            }
                        } label: {
                            MeetupRowView(meetup: meetup, dayScoresMap: vm.dayScores, distanceKm: distanceFor(meetup))
                        }
                        .buttonStyle(.plain)
                    }
                }

                    if filtersOpen { Color.clear.frame(height: UIScreen.main.bounds.height * 0.5) }
                    } // LazyVStack
                } // ScrollView
            }
            .overlay(alignment: .bottom) {
                if filtersOpen {
                    FiltersPanel(resultLabel: L("VER %@ QUEDADAS", displayedMeetups.count),
                                 onClear: { clearFilters() },
                                 onDismiss: { withAnimation(.easeInOut(duration: 0.2)) { filtersOpen = false } }) {
                        filterSections
                    }
                    .transition(.move(edge: .bottom))
                }
            }
            .toolbar(filtersOpen ? .hidden : .visible, for: .tabBar)
            .onChange(of: filtersOpen) { open in AppChrome.shared.hideAssistant = open }
            .guideHost("meetups")
            .navigationBarHidden(true)
            .sheet(item: $activeSheet) { sheet in
                switch sheet {
                case .create:
                    NavigationStack {
                        CreateMeetupView { _ in
                            activeSheet = nil
                            Task { await vm.load() }
                        }
                    }
                case .detail(let id):
                    NavigationStack { MeetupDetailView(meetupId: id) }
                case .chat(let convId, let name):
                    NavigationStack { GroupChatView(convId: convId, groupName: name) }
                case .alert:
                    NavigationStack { MeetupAlertView(vm: vm) }
                case .schoolFilter:
                    MeetupSchoolFilterSheet { school in
                        vm.setFilterSchool(id: school.id, name: school.name)
                        activeSheet = nil
                    }
                }
            }
            .onChange(of: activeSheet) { s in
                if s == nil { Task { await vm.load() } }
            }
            .alert("Quedadas No Mixto", isPresented: $showWomenGateDialog) {
                Button("ENTENDIDO", role: .cancel) {}
            } message: {
                Text("Para ver y participar en quedadas No Mixto necesitas indicar tu genero como Mujer en tu perfil.\n\nVe a Perfil -> Editar perfil -> Genero.")
            }
            .onChange(of: displayedMeetups.map { $0.id }.joined()) { _ in
                let schoolIds = displayedMeetups.map { $0.schoolId }.filter { !$0.isEmpty }
                let allDays = displayedMeetups.flatMap { $0.days }
                if !schoolIds.isEmpty, !allDays.isEmpty {
                    vm.loadAllDayScores(schoolIds: Array(Set(schoolIds)), days: Array(Set(allDays)))
                }
            }
            .task {
                // Load scores on first display
                let schoolIds = displayedMeetups.map { $0.schoolId }.filter { !$0.isEmpty }
                let allDays = displayedMeetups.flatMap { $0.days }
                if !schoolIds.isEmpty, !allDays.isEmpty {
                    vm.loadAllDayScores(schoolIds: Array(Set(schoolIds)), days: Array(Set(allDays)))
                }
            }
        }
    }
}

/// Selector de tres con el mismo aspecto que el de «Escuelas | Vías/Bloques» (espejo de PlaceFilterBar de Android).
private struct PlaceSegmented: View {
    let options: [String]
    let selected: Int
    let onSelect: (Int) -> Void

    var body: some View {
        HStack(spacing: 2) {
            ForEach(Array(options.enumerated()), id: \.offset) { i, text in
                Button { onSelect(i) } label: {
                    Text(text.uppercased()).font(Cumbre.mono(12, .bold)).lineLimit(1).minimumScaleFactor(0.7)
                        .foregroundStyle(i == selected ? .white : Cumbre.ink2)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(i == selected ? Cumbre.terra : Color.clear, in: RoundedRectangle(cornerRadius: Cumbre.pillRadius - 2))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(3)
        .background(Cumbre.rule.opacity(0.18), in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
        .padding(.horizontal, 12)
    }
}
