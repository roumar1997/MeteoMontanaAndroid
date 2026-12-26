import Shared
import SwiftUI

/// De qué quedadas se quiere un aviso. En lo que es nil (y sin días), «cualquiera».
struct MeetupAlertForm: Equatable {
    var enabled = false
    var days: Set<String> = []
    var discipline: String?
    var privacy: String?
    var schoolId: String?
    var schoolName: String?
    var maxDistanceKm: Int?
}

@MainActor
final class MeetupAlertViewModel: ObservableObject {
    @Published private(set) var loading = true
    /// Sin saber lo que hay guardado no se enseña nada: guardar encima lo borraría.
    @Published private(set) var error: String?
    @Published var form: MeetupAlertForm?
    /// Todos los días elegidos han pasado ya: así como está, el aviso no puede saltar.
    @Published private(set) var daysExpired = false
    @Published private(set) var isWoman = false
    @Published private(set) var saving = false
    @Published private(set) var saved = false
    @Published private(set) var failure: String?
    private var stored: MeetupAlertState?
    private var savedForm: MeetupAlertForm?
    /// Apagados y sin encender, lo demás no cuenta.
    var changed: Bool { savedForm.map { !saved && form != $0 && (form?.enabled == true || $0.enabled) } ?? false }
    private let container = AppDependencies.shared.container

    func load() async {
        loading = true
        error = nil
        do {
            let a = try await container.getMeetupAlert.execute()
            stored = a
            let chosen = (a.daysCsv ?? "").split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
            let today = MeetupDays.iso(Date())
            let ahead = Set(chosen.filter { $0 >= today })
            daysExpired = !chosen.isEmpty && ahead.isEmpty
            form = MeetupAlertForm(enabled: a.enabled, days: ahead, discipline: a.discipline, privacy: a.privacy, schoolId: a.schoolId,
                                   schoolName: a.schoolName, maxDistanceKm: a.maxDistanceKm.map { $0.intValue })
            savedForm = form
        } catch { self.error = ErrorPresenter.friendly(error, fallback: L("meetups_screen_v2_no_se_pudo_cargar")) }
        loading = false
        if let p = try? await container.getMyProfile.invoke() { isWoman = p.gender == "WOMAN" }
    }

    /// Apagarlos se guarda en el momento; encenderlos, con «Guardar», después de elegir.
    func setEnabled(_ on: Bool) {
        form?.enabled = on
        guard !on, stored?.enabled == true else { return }
        store(closing: false) { [container] in
            try await container.setMeetupAlert.execute(enabled: false, daysCsv: nil, schoolId: nil, discipline: nil, privacy: nil, maxDistanceKm: nil, userLat: nil, userLon: nil)
        }
    }

    func save() {
        guard let f = form else { return }
        store(closing: true) { [container, stored] in
            var here: (lat: KotlinDouble, lon: KotlinDouble)?
            if f.maxDistanceKm != nil {
                // Se mide desde donde estoy; sin GPS vale el último sitio guardado. Sin ninguno, el servidor avisaría de todas.
                if let now = try? await container.locationProvider?.current() {
                    here = (KotlinDouble(double: now.lat), KotlinDouble(double: now.lon))
                } else if let lat = stored?.userLat, let lon = stored?.userLon {
                    here = (lat, lon)
                } else { throw NoLocation() }
            }
            return try await container.setMeetupAlert.execute(
                enabled: f.enabled, daysCsv: f.days.isEmpty ? nil : f.days.sorted().joined(separator: ","), schoolId: f.schoolId, discipline: f.discipline,
                privacy: f.privacy, maxDistanceKm: f.maxDistanceKm.map { KotlinInt(int: Int32($0)) }, userLat: here?.lat, userLon: here?.lon)
        }
    }

    private struct NoLocation: Error {}

    private func store(closing: Bool, _ send: @escaping () async throws -> MeetupAlertState) {
        guard !saving else { return }
        saving = true
        failure = nil
        Task {
            do {
                stored = try await send()
                savedForm = form
                saved = closing
            } catch {
                if error is NoLocation { failure = L("meetup_alert_no_location") }
                else if error.localizedDescription.contains("GENDER_REQUIRED") { failure = L("meetups_view_model_v4_para_filtrar_por_no_mixto") }
                else { failure = ErrorPresenter.friendly(error, fallback: L("pr_send_error")) }
                // El interruptor vuelve a decir la verdad; lo elegido no se pierde.
                if !closing { form?.enabled = stored?.enabled == true }
            }
            saving = false
        }
    }
}

/// Avisos de quedadas nuevas. Se cierra cuando el servidor los ha guardado, no antes. Gemela de `MeetupAlertScreen.kt`.
struct MeetupAlertPage: View {
    @StateObject private var vm = MeetupAlertViewModel()
    @State private var picking = false
    @State private var asking = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FullPage(title: L("meetup_alert_title"), onClose: { if vm.changed { asking = true } else { dismiss() } }) { EmptyView() } content: {
            if vm.form == nil {
                if vm.loading { SkeletonCard().shimmer().floatingCard() }
                else if let error = vm.error { MessageCard(title: error, action: L("common_retry")) { Task { await vm.load() } } }
            } else {
                PageCard {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("meetup_alert_screen_v2_activar_alertas")).font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            SheetNote(L("meetup_alert_screen_recibe_una_notificacion_cuando"))
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        CumbreSwitch(on: Binding(get: { form.enabled }, set: vm.setEnabled)).disabled(vm.saving)
                    }
                }
                if form.enabled { choices }
                if let failure = vm.failure {
                    Text(failure).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true).padding(.horizontal, 4)
                }
            }
        } footer: {
            if form.enabled { WideButton(L(vm.saving ? "ac_saving" : "fl_save"), enabled: !vm.saving, action: vm.save) }
        }
        .confirmsDiscard(vm.changed, asking: $asking) { dismiss() }
        .task { await vm.load() }
        .onChange(of: vm.saved) { _, saved in if saved { dismiss() } }
        .sheet(isPresented: $picking) { SchoolPickerSheet { vm.form?.schoolId = $0.id; vm.form?.schoolName = $0.name } }
    }

    private var form: MeetupAlertForm { vm.form ?? MeetupAlertForm() }

    @ViewBuilder private var choices: some View {
        PageCard(L("fl_meetups_days")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("fl_meetups_any_day"), form.days.isEmpty) { vm.form?.days = [] }
                ForEach(MeetupDays.next(), id: \.self) { d in ChoicePill(MeetupDays.label(d), form.days.contains(d)) { vm.form?.days.formSymmetricDifference([d]) } }
            }
            if vm.daysExpired && form.days.isEmpty { SheetNote(L("meetup_alert_days_expired")) }
        }
        PageCard(L("fl_meetups_kind")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("fl_meetups_any"), form.discipline == nil) { vm.form?.discipline = nil }
                ForEach(["BOULDER", "ROUTE"], id: \.self) { d in ChoicePill(disciplineLabel(d), form.discipline == d) { vm.form?.discipline = d } }
            }
        }
        PageCard(L("fl_distance")) {
            FlowLayoutView(spacing: 6) {
                ForEach([nil, 50, 100, 200] as [Int?], id: \.self) { km in
                    ChoicePill(km.map { "\($0) km" } ?? L("meetup_alert_screen_v3_sin_limite"), form.maxDistanceKm == km) { vm.form?.maxDistanceKm = km }
                }
            }
        }
        PageCard(L("fl_meetups_who")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("fl_all_f"), form.privacy == nil) { vm.form?.privacy = nil }
                ForEach(["OPEN", "FOLLOWERS", "WOMEN"].filter { $0 != "WOMEN" || vm.isWoman || form.privacy == $0 }, id: \.self) { p in
                    ChoicePill(privacyLabel(p), form.privacy == p) { vm.form?.privacy = p }
                }
            }
            if form.privacy == "WOMEN" && !vm.isWoman { SheetNote(L("meetup_alert_screen_necesitas_indicar_tu_genero")) }
        }
        PageCard(L("meetups_filter_school")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("fl_all_f"), form.schoolId == nil) { vm.form?.schoolId = nil; vm.form?.schoolName = nil }
                ChoicePill(form.schoolName ?? L("create_meetup_school_search"), form.schoolId != nil) { picking = true }
            }
        }
    }
}
