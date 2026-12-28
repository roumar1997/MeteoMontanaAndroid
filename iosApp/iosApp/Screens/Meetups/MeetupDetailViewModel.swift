import Foundation
import Shared

/// Una quedada por dentro. Lo que falla se dice en `failure` y lo que se veía se queda como estaba.
@MainActor
final class MeetupDetailViewModel: ObservableObject {
    @Published private(set) var meetup: Meetup?
    @Published private(set) var loading = true
    @Published private(set) var busy = false
    @Published var failure: String?
    @Published var notice: String?
    @Published var womenOnly = false
    /// Ya no hay nada que ver: se ha borrado, o se ha salido de una que no se puede volver a abrir.
    @Published private(set) var gone = false
    @Published private(set) var scores: [String: Int] = [:]
    @Published private(set) var isWoman = false
    @Published private(set) var distanceKm: Double?
    @Published private(set) var spot: MeetupSpot?
    /// Solo lo tienen los que ya están dentro.
    private(set) var inviteLink: String?
    private var myGear: String?
    private let container = AppDependencies.shared.container
    let myUid = AppDependencies.shared.authBridge.currentUid()

    var mine: Bool { meetup?.creatorUid == myUid }
    var inside: Bool { mine || meetup?.joined == true }

    /// Con mi mochila ya contada en el material del grupo.
    var shown: Meetup? {
        guard let meetup, let myUid, let myGear else { return meetup }
        return MeetupGearStatus.shared.withMochilas(meetup: meetup, mochilas: [myUid: myGear])
    }

    func load(id: String) async {
        loading = true
        failure = nil
        // Lo guardado, mientras llega lo de ahora.
        if meetup == nil { meetup = (try? await container.getMeetup?.saved(id: id)) ?? nil }
        do {
            meetup = try await container.getMeetup?.execute(id: id)
        } catch { meetup = nil; failure = ErrorPresenter.friendly(error, fallback: L("meetup_detail_screen_v2_no_se_pudo_cargar_la")) }
        loading = false
        guard let m = meetup else { return }
        await extras(m)
    }

    /// Mi género y mi mochila: se vuelven a leer al volver de Editar perfil.
    func refreshMe() async {
        guard let p = try? await container.getMyProfile.invoke() else { return }
        isWoman = p.gender == "WOMAN"
        myGear = p.gearJson
    }

    /// Al volver a la ficha: quién va puede haber cambiado. Sin avisar si falla.
    func refresh() async {
        await refreshMe()
        guard let id = meetup?.id, !busy, let fresh = try? await container.getMeetup?.execute(id: id), !busy else { return }
        meetup = fresh
    }

    /// Lo que acompaña a la ficha: si algo de esto falla, simplemente no sale.
    private func extras(_ m: Meetup) async {
        let gyms = Dictionary(container.gyms.getCachedGyms.invoke().map { (KotlinLong(longLong: $0.id), MeetupSpot(lat: $0.lat, lon: $0.lon)) }, uniquingKeysWith: { a, _ in a })
        let listing = MeetupListing(gyms: gyms)
        spot = listing.spotOf(m: m)
        await refreshMe()
        if m.joined || m.creatorUid == myUid { inviteLink = try? await container.meetupApi.getInviteLink(id: m.id) }
        if !m.schoolId.isEmpty, !m.days.isEmpty, let found = try? await container.getRangeScores.invoke(ids: [m.schoolId], dates: m.days) {
            scores = Dictionary((found.first?.days ?? []).map { ($0.date, Int($0.score)) }, uniquingKeysWith: { a, _ in a })
        }
        if let here = try? await container.locationProvider?.current() {
            distanceKm = listing.distanceKm(m: m, from: MeetupSpot(lat: here.lat, lon: here.lon))?.doubleValue
        }
    }

    func join() {
        run { [container] id in
            guard let joined = try await container.joinMeetup?.execute(id: id) else { return }
            self.meetup = joined
            if let withGear = await MeetupGearCopy.copyMyBackpack(meetupId: id) { self.meetup = withGear }
            self.inviteLink = try? await container.meetupApi.getInviteLink(id: id)
        }
    }

    func leave() {
        run { [container] id in
            try await container.leaveMeetup?.execute(id: id)
            self.inviteLink = nil
            // Si al salir ya no se puede ver, se vuelve a la lista en vez de enseñar una ficha que miente.
            if let fresh = try? await container.getMeetup?.execute(id: id) { self.meetup = fresh } else { self.gone = true }
        }
    }

    func kick(_ uid: String) {
        run { [container] id in
            try await container.kickMeetupMember.execute(meetupId: id, targetUid: uid)
            if let fresh = try? await container.getMeetup?.execute(id: id) { self.meetup = fresh }
        }
    }

    func delete() {
        run { [container] id in
            try await container.meetupApi.deleteMeetup(id: id)
            self.gone = true
        }
    }

    func saveGear(_ json: String) { run { [container] id in self.meetup = try await container.updateMyGear.execute(meetupId: id, gearJson: json) } }

    /// `done` solo si se ha guardado: si no, lo escrito sigue en la hoja.
    func saveDescription(_ text: String, done: @escaping () -> Void) {
        run { [container] id in
            guard let fresh = try await container.updateMeetup?.execute(meetupId: id, description: text.isEmpty ? nil : text) else { return }
            self.meetup = fresh
            done()
        }
    }

    func report(_ reason: String) {
        let who = meetup?.creatorUid
        run { [container] id in
            try await container.reportMeetup.execute(meetupId: id, reportedUid: who, reason: reason, context: nil)
            self.notice = L("meetup_detail_report_done")
        }
    }

    private func run(_ action: @escaping (String) async throws -> Void) {
        guard let id = meetup?.id, !busy else { return }
        busy = true
        failure = nil
        notice = nil
        Task {
            do { try await action(id) } catch {
                let raw = error.localizedDescription
                if raw.contains("GENDER_REQUIRED") { womenOnly = true }
                else if raw.contains("FOLLOW_REQUIRED") { failure = L("meetups_view_model_v4_solo_puedes_unirte_si_sigues") }
                else if raw.contains("MEETUP_FULL") { failure = L("meetups_view_model_v4_la_quedada_esta_completa") }
                else { failure = ErrorPresenter.friendly(error, fallback: L("pr_send_error")) }
            }
            busy = false
        }
    }
}
