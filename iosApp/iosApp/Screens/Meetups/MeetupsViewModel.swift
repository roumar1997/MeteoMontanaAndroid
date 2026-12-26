import Foundation
import Shared

/// La lista de quedadas y sus filtros. Escuela y «seguidos» los filtra el servidor; lo demás, `MeetupListing` de shared.
@MainActor
final class MeetupsViewModel: ObservableObject {
    @Published private(set) var meetups: [Meetup] = []
    @Published private(set) var loading = false
    @Published private(set) var failed = false
    @Published private(set) var alertOn = false
    @Published var kind = MeetupPlaceKind.all
    @Published private(set) var relation: String?
    @Published var privacy: String? { didSet { store() } }
    @Published var maxDistanceKm: Int? { didSet { store() } }
    @Published var discipline: String? { didSet { store() } }
    /// Los días no se guardan: mañana ya serían otros.
    @Published var days: Set<String> = []
    @Published private(set) var schoolId: String?
    @Published private(set) var schoolName: String?
    @Published private(set) var me: MeetupSpot?
    /// Nota por «escuela_día».
    @Published private(set) var dayScores: [String: Int] = [:]
    @Published private(set) var isWoman = false
    @Published private var myGear: String?
    private var gyms: [KotlinLong: MeetupSpot] = [:]
    private var scoresKey = ""
    private var restoring = true
    /// Con qué filtro del servidor se pidió lo que se ve.
    private var shownFor: [String?] = []

    static let following = "following"
    private static let prefsKey = "meetups_filters"
    private let container = AppDependencies.shared.container

    init() {
        let d = UserDefaults.standard.dictionary(forKey: Self.prefsKey) ?? [:]
        relation = d["relation"] as? String
        privacy = d["privacy"] as? String
        maxDistanceKm = (d["maxDistanceKm"] as? Double).map { Int($0) }
        discipline = d["discipline"] as? String
        restoring = false
        Task { await load() }
        Task { await refreshLocation() }
        Task { await refreshMe() }
    }

    /// Mi género y mi mochila: se vuelven a leer al volver, que se cambian en Editar perfil.
    func refreshMe() async {
        guard let p = try? await container.getMyProfile.invoke() else { return }
        isWoman = p.gender == "WOMAN"
        myGear = p.gearJson
    }

    /// Al volver a la lista o a la app: los días elegidos que ya han pasado no tienen pastilla con la que quitarlos.
    func comeBack() async {
        let ahead = MeetupFilterDays.shared.upcoming(days: days, today: MeetupDays.iso(Date()))
        if ahead != days { days = ahead }
        await load(quiet: true)
        await refreshAlert()
        await refreshMe()
    }

    var offline: Bool { !(container.networkMonitor?.isOnlineNow() ?? true) }
    var listing: MeetupListing { MeetupListing(gyms: gyms) }

    var shown: [Meetup] {
        let filter = MeetupListFilter(kind: kind, privacy: privacy, maxDistanceKm: maxDistanceKm.map { KotlinInt(int: Int32($0)) }, days: days, discipline: discipline)
        return listing.visible(all: meetups, filter: filter, from: me)
    }

    var activeFilters: Int {
        [relation, privacy, discipline, schoolId].compactMap { $0 }.count + (maxDistanceKm == nil ? 0 : 1) + days.count
    }

    /// `quiet` = al volver a la lista: se pone al día sin vaciarla ni avisar si falla.
    func load(quiet: Bool = false) async {
        guard let getMeetups = container.getMeetups, !(quiet && loading) else { return }
        gyms = Dictionary(container.gyms.getCachedGyms.invoke().map { (KotlinLong(longLong: $0.id), MeetupSpot(lat: $0.lat, lon: $0.lon)) }, uniquingKeysWith: { a, _ in a })
        let (school, who) = (schoolId, relation)
        if !quiet { loading = true; failed = false }
        do {
            let fresh = try await getMeetups.execute(schoolId: school, date: nil, relation: who)
            // Si entretanto se ha cambiado un filtro, esta respuesta ya no vale.
            guard school == schoolId, who == relation else { return }
            meetups = fresh
            shownFor = [school, who]
            failed = false
        } catch {
            guard school == schoolId, who == relation else { return }
            // Con un filtro nuevo, lo que se veía no lo cumple: no se puede quedar en pantalla.
            if shownFor != [school, who] { meetups = [] }
            if !quiet { failed = true }
        }
        if !quiet { loading = false }
    }

    func refreshAlert() async { if let a = try? await container.getMeetupAlert.execute() { alertOn = a.enabled } }

    func refreshLocation() async {
        if let here = try? await container.locationProvider?.current() { me = MeetupSpot(lat: here.lat, lon: here.lon) }
    }

    func setRelation(_ new: String?) {
        guard new != relation else { return }
        relation = new
        store()
        Task { await load() }
    }

    func setSchool(id: String?, name: String?) {
        guard id != schoolId else { return }
        schoolId = id
        schoolName = name
        Task { await load() }
    }

    func clearFilters() {
        privacy = nil; maxDistanceKm = nil; discipline = nil; days = []
        let reload = relation != nil || schoolId != nil
        relation = nil; schoolId = nil; schoolName = nil
        store()
        if reload { Task { await load() } }
    }

    /// La nota de cada día de las quedadas a la vista.
    func loadScores(_ list: [Meetup]) async {
        let schools = Set(list.map(\.schoolId).filter { !$0.isEmpty }).sorted(), dates = Set(list.flatMap(\.days)).sorted()
        let key = (schools + dates).joined(separator: "|")
        guard !schools.isEmpty, !dates.isEmpty, key != scoresKey else { return }
        guard let results = try? await container.getRangeScores.invoke(ids: schools, dates: dates) else { return }
        scoresKey = key
        dayScores = Dictionary(results.flatMap { s in s.days.map { ("\(s.id)_\($0.date)", Int($0.score)) } }, uniquingKeysWith: { a, _ in a })
    }

    func score(_ m: Meetup, _ day: String) -> Int? { dayScores["\(m.schoolId)_\(day)"] }

    /// Con mi mochila ya contada en el material del grupo.
    func withMyGear(_ m: Meetup) -> Meetup {
        guard let myGear, let uid = AppDependencies.shared.authBridge.currentUid() else { return m }
        return MeetupGearStatus.shared.withMochilas(meetup: m, mochilas: [uid: myGear])
    }

    private func store() {
        guard !restoring else { return }
        var d: [String: Any] = [:]
        d["relation"] = relation
        d["privacy"] = privacy
        d["maxDistanceKm"] = maxDistanceKm.map(Double.init)
        d["discipline"] = discipline
        UserDefaults.standard.set(d, forKey: Self.prefsKey)
    }
}
