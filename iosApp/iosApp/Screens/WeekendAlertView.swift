import SwiftUI
import Shared

/// Avisos del tiempo. Qué se puede elegir y qué falta para guardar vive en `WeekendAlertRules` (shared).
@MainActor
final class WeekendAlertViewModel: ObservableObject {
    @Published private(set) var loading = true
    /// Sin saber lo que hay guardado no se enseña nada: guardar encima lo borraría.
    @Published private(set) var error: String?
    @Published private(set) var alert: WeekendAlert?
    /// nil = este servidor todavía no tiene estos avisos: no se ofrecen.
    @Published private(set) var schools: SchoolAlerts?
    @Published private(set) var names: [String: String] = [:]
    @Published private(set) var saving = false
    @Published private(set) var saved = false
    @Published var failure: String?
    private var savedAlert: WeekendAlert?
    private var savedSchools: SchoolAlerts?
    var changed: Bool { savedAlert != nil && !saved && (alert != savedAlert || schools != savedSchools) }
    private let c = AppDependencies.shared.container

    func load() async {
        loading = true
        error = nil
        do {
            alert = try await c.getWeekendAlert.invoke()
            savedAlert = alert
            savedSchools = (try? await c.getSchoolAlerts.invoke()) ?? nil
            schools = savedSchools
            loading = false
        } catch {
            self.error = ErrorPresenter.friendly(error)
            loading = false
            return
        }
        // Los nombres son un adorno: sin ellos las escuelas elegidas siguen elegidas.
        var catalog = (try? await c.cachedSchools?.load()) ?? []
        if catalog.isEmpty { catalog = (try? await c.getSchools.invoke(region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil)) ?? [] }
        names = Dictionary(catalog.map { ($0.id, $0.name) }, uniquingKeysWith: { a, _ in a })
    }

    func edit(_ change: (WeekendAlert) -> WeekendAlert) { alert = alert.map(change) }
    func editSchools(dry: Bool? = nil, wind: Bool? = nil) { schools = schools.map { SchoolAlerts(dry: dry ?? $0.dry, wind: wind ?? $0.wind) } }

    func add(_ s: School) {
        names[s.id] = s.name
        edit { WeekendAlertRules.shared.add(alert: $0, id: s.id) }
    }

    func save() async {
        guard let alert, !saving else { return }
        switch WeekendAlertRules.shared.missing(alert: alert) {
        case .school: failure = L("weekend_alert_screen_v4_elige_al_menos_una_escuela"); return
        case .day: failure = L("weekend_alert_screen_v4_elige_al_menos_un_dia"); return
        default: break
        }
        saving = true
        failure = nil
        defer { saving = false }
        let here = WeekendAlertRules.shared.isNearby(alert: alert) ? (try? await c.locationProvider?.current()) ?? nil : nil
        guard let ready = WeekendAlertRules.shared.toSend(alert: alert, lat: here.map { KotlinDouble(double: $0.lat) }, lon: here.map { KotlinDouble(double: $0.lon) }) else {
            failure = L("weekend_alert_screen_v4_no_pudimos_obtener_tu_ubicacion")
            return
        }
        do {
            _ = try await c.updateWeekendAlert.invoke(alert: ready)
            if let schools, schools != savedSchools { savedSchools = try await c.updateSchoolAlerts.invoke(alerts: schools) }
            saved = true
        } catch { failure = ErrorPresenter.friendly(error) }
    }
}

/// Alerta de tiempo: qué avisos quiero y, al encender cada uno, cómo. Gemela de `WeekendAlertScreen.kt`.
struct WeekendAlertView: View {
    @StateObject private var vm = WeekendAlertViewModel()
    @State private var picking = false
    @State private var asking = false
    @Environment(\.dismiss) private var dismiss
    private let rules = WeekendAlertRules.shared

    var body: some View {
        FullPage(title: L("weekend_alert_screen_v2_alerta_de_tiempo"), onClose: { if vm.changed { asking = true } else { dismiss() } }) { EmptyView() } content: {
            if let a = vm.alert { choices(a) } else { LoadNotice(loading: vm.loading, error: vm.error) { await vm.load() } }
        } footer: {
            if vm.alert != nil { WideButton(L(vm.saving ? "ac_saving" : "ac_save"), enabled: !vm.saving) { Task { await vm.save() } } }
        }
        .toolbar(.hidden, for: .navigationBar)
        .confirmsDiscard(vm.changed, asking: $asking) { dismiss() }
        .task { if vm.alert == nil { await vm.load() } }
        .onChange(of: vm.saved) { _, saved in if saved { dismiss() } }
        .sheet(isPresented: $picking) { SchoolPickerSheet { vm.add($0) } }
        .failureSheet($vm.failure)
    }

    @ViewBuilder private func choices(_ a: WeekendAlert) -> some View {
        let optimal = a.optimalEnabled?.boolValue == true
        PageNote(L("ac_alerts_note"))
        PageCard {
            SwitchRow(L("ac_weekend"), L("ac_weekend_note"), a.enabled) { on in vm.edit { $0.with(enabled: on) } }
            if a.enabled { weekend(a) }
        }
        PageCard {
            SwitchRow(L("ac_today"), L("ac_today_note"), optimal) { on in vm.edit { $0.with(optimalEnabled: on) } }
            if optimal {
                FieldLabel(L("ac_threshold"))
                options(rules.THRESHOLDS.map { $0.intValue }, a.optimalThreshold?.intValue ?? Int(rules.DEFAULT_THRESHOLD), { "\($0)" }) { t in vm.edit { $0.with(optimalThreshold: t) } }
            }
        }
        if let s = vm.schools {
            PageCard {
                SwitchRow(L("ac_dry"), L("ac_dry_note"), s.dry) { vm.editSchools(dry: $0) }
                RowRule()
                SwitchRow(L("ac_wind"), L("ac_wind_note"), s.wind) { vm.editSchools(wind: $0) }
            }
        }
    }

    /// Qué días comparo, cuándo me avisan y entre qué escuelas.
    @ViewBuilder private func weekend(_ a: WeekendAlert) -> some View {
        let nearby = rules.isNearby(alert: a)
        let days = a.alertDays.map { $0.intValue }
        FieldLabel(L("ac_days"))
        week({ days.contains($0) }) { d in vm.edit { rules.toggleDay(alert: $0, day: Int32(d)) } }
        FieldLabel(L("ac_notify_day"))
        week({ $0 == Int(a.notifyDay) }) { d in vm.edit { $0.with(notifyDay: d) } }
        FieldLabel(L("ac_notify_hour"))
        options(rules.hours(alert: a).map { $0.intValue }, Int(a.notifyHour), { "\($0):00" }) { h in vm.edit { $0.with(notifyHour: h) } }
        FieldLabel(L("ac_compare"))
        options([false, true], nearby, { L($0 ? "ac_nearby" : "ac_my_schools") }) { on in vm.edit { rules.setNearby(alert: $0, on: on) } }
        if nearby {
            FieldLabel(L("ac_radius"))
            options(rules.RADII.map { $0.intValue }, a.radiusKm?.intValue ?? Int(rules.DEFAULT_RADIUS), { "\($0) km" }) { km in vm.edit { $0.with(radiusKm: km) } }
            SheetNote(L("weekend_alert_screen_v2_compararemos_las_3_mejores_escuelas"))
        } else {
            FieldLabel(L("ac_schools_max", Int(rules.MAX_SCHOOLS)))
            FlowLayoutView(spacing: 6) {
                ForEach(a.schoolIds, id: \.self) { id in
                    FloatingPill(vm.names[id] ?? id, active: true, trailing: "xmark") { vm.edit { rules.remove(alert: $0, id: id) } }
                }
                if a.schoolIds.count < Int(rules.MAX_SCHOOLS) { FloatingPill(L("ac_add_school"), leading: "plus") { picking = true } }
            }
        }
    }

    /// La semana entera en una fila, de lunes (1) a domingo (7).
    private func week(_ selected: @escaping (Int) -> Bool, _ onDay: @escaping (Int) -> Void) -> some View {
        let names = CalendarLabels.weekdaysShortSunFirst()
        return HStack(spacing: 5) {
            ForEach(1...7, id: \.self) { d in
                let name = names[d % 7]
                ChoicePill(dayLetter(d), selected(d), wide: true) { onDay(d) }.accessibilityLabel(name)
            }
        }
    }

    /// La misma inicial que en el resto de la app (en español, X para el miércoles).
    private func dayLetter(_ day: Int) -> String { DayLetters.shared.of(iso: "2024-01-0\(day)", lang: LanguageManager.shared.effectiveCode) }

    private func options<T: Hashable>(_ all: [T], _ selected: T, _ label: @escaping (T) -> String, _ onSelect: @escaping (T) -> Void) -> some View {
        FlowLayoutView(spacing: 6) { ForEach(all, id: \.self) { o in ChoicePill(label(o), o == selected) { onSelect(o) } } }
    }
}

private extension WeekendAlert {
    func with(enabled: Bool? = nil, notifyDay: Int? = nil, notifyHour: Int? = nil, radiusKm: Int? = nil, optimalEnabled: Bool? = nil, optimalThreshold: Int? = nil) -> WeekendAlert {
        WeekendAlert(enabled: enabled ?? self.enabled, notifyDay: notifyDay.map { Int32($0) } ?? self.notifyDay, notifyHour: notifyHour.map { Int32($0) } ?? self.notifyHour,
                     schoolIds: schoolIds, mode: mode, radiusKm: radiusKm.map { KotlinInt(int: Int32($0)) } ?? self.radiusKm, lat: lat, lon: lon, alertDays: alertDays,
                     optimalEnabled: optimalEnabled.map { KotlinBoolean(bool: $0) } ?? self.optimalEnabled,
                     optimalThreshold: optimalThreshold.map { KotlinInt(int: Int32($0)) } ?? self.optimalThreshold)
    }
}
