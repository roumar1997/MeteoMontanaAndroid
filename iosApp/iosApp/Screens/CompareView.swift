import Shared
import SwiftUI

/// Compara dos o tres escuelas elegidas en la lista. Gemelo de `CompareViewModel.kt`; las cuentas son las de `SchoolComparison`.
@MainActor
final class CompareViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var schools: [ComparedSchool] = []
    /// Escuelas cuya previsión no se ha podido traer: las demás se comparan igual.
    @Published private(set) var missing = 0
    /// Por qué, si no ha llegado ninguna.
    @Published private(set) var error: String?
    private let c = AppDependencies.shared.container

    func load(_ picked: [School]) async {
        loading = schools.isEmpty
        error = nil
        let here = AppDependencies.shared.locationBridge.hasPermission() ? await OneShotPosition.current() : nil
        var found: [ComparedSchool] = []
        var problem: Error?
        for s in picked {
            do {
                let f = try await c.getForecast.invoke(schoolId: s.id)
                let km = here.map { KotlinDouble(double: Geo.shared.haversineKm(lat1: $0.latitude, lon1: $0.longitude, lat2: f.lat, lon2: f.lon)) }
                found.append(SchoolComparison.shared.of(forecast: f, rockType: s.rockType, distanceKm: km))
            } catch { problem = error }
        }
        schools = found
        missing = picked.count - found.count
        if found.isEmpty, let problem { error = ErrorPresenter.friendly(problem, fallback: L("error_unknown")) }
        loading = false
    }
}

/// Dos o tres escuelas lado a lado: cuál está mejor hoy y en qué gana cada una. Gemela de `CompareScreen.kt`.
struct CompareView: View {
    let schools: [School]
    @StateObject private var vm = CompareViewModel()
    @Environment(\.dismiss) private var dismiss
    @State private var opened: String?

    var body: some View {
        NavigationStack {
            FullPage(L("compare_title"), onClose: { dismiss() }) {
                if vm.schools.isEmpty { LoadNotice(loading: vm.loading, error: vm.error) { await vm.load(schools) } } else {
                    if vm.missing > 0 {
                        PageCard {
                            SheetNote(LP("cmp_missing", vm.missing))
                            WideButton(L("common_retry"), look: .soft) { Task { await vm.load(schools) } }
                        }
                    }
                    if vm.schools.count > 1, let best = SchoolComparison.shared.winner(schools: vm.schools) { winner(best) }
                    PageCard { table }
                }
            }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(item: $opened) { id in if let s = schools.first(where: { $0.id == id }) { SchoolDetailView(school: s) } }
        }
        .task { await vm.load(schools) }
    }

    private func winner(_ best: ComparedSchool) -> some View {
        MenuCard {
            Button { opened = best.id } label: {
                HStack(spacing: 12) {
                    ScoreRing(score: Int(best.score), wet: !best.dryRock)
                    TwoLines(best.name, L("cmp_best_today"))
                    MenuChevron()
                }
                .padding(.vertical, 10).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }

    /// Cada dato con su nombre encima y un valor por escuela: así cabe con tres escuelas, pantalla estrecha y letra grande.
    private var table: some View {
        VStack(spacing: 0) {
            HStack(alignment: .top, spacing: 8) {
                ForEach(vm.schools, id: \.id) { s in
                    Button { opened = s.id } label: {
                        VStack(spacing: 6) {
                            ScoreRing(score: Int(s.score), wet: !s.dryRock, size: 48)
                            Text(s.name).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.center).lineLimit(3)
                        }
                        .padding(.vertical, 4).frame(maxWidth: .infinity).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            ForEach(CompareMetric.all(vm.schools)) { m in
                RowRule()
                VStack(spacing: 3) {
                    Text(m.label).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                    HStack(spacing: 8) {
                        ForEach(Array(m.values.enumerated()), id: \.offset) { i, value in
                            let best = m.best.contains(i)
                            Text(value).font(.system(size: 15, weight: best ? .bold : .medium)).foregroundStyle(best ? Cumbre.terra : Cumbre.ink)
                                .multilineTextAlignment(.center).frame(maxWidth: .infinity)
                        }
                    }
                }
                .padding(.vertical, 8)
            }
        }
    }
}

private struct CompareMetric: Identifiable {
    let id: String
    let values: [String]
    var best: Set<Int> = []
    var label: String { L(id) }

    static func all(_ s: [ComparedSchool]) -> [CompareMetric] {
        let none = "—"
        let dry = Set(s.indices.filter { s[$0].dryRock })
        return [
            CompareMetric(id: "compare_rock", values: s.map { L($0.dryRock ? "cmp_dry" : "cmp_wet") }, best: dry.count == s.count ? [] : dry),
            CompareMetric(id: "cmp_rock_type", values: s.map { $0.rockType.map { rockLabel($0) } ?? none }),
            CompareMetric(id: "compare_distance", values: s.map { c in c.distanceKm.map { "\(Int($0.doubleValue.rounded())) km" } ?? none }, best: lowest(s.map { $0.distanceKm?.doubleValue })),
            CompareMetric(id: "cmp_temperature", values: s.map { "\($0.temperature)°" }),
            CompareMetric(id: "compare_wind", values: s.map { "\($0.wind) km/h" }, best: lowest(s.map { Double($0.wind) })),
            CompareMetric(id: "compare_humidity", values: s.map { "\($0.humidity) %" }, best: lowest(s.map { Double($0.humidity) })),
            CompareMetric(id: "cmp_rain", values: s.map { "\($0.rainChance) %" }, best: lowest(s.map { Double($0.rainChance) })),
            CompareMetric(id: "cmp_window", values: s.map { c in
                guard let from = c.windowStart, let to = c.windowEnd else { return none }
                return "\(from.intValue)–\(to.intValue) h"
            }),
            CompareMetric(id: "compare_best_day", values: s.map { $0.bestDay.map(bestDay) ?? none })
        ]
    }

    private static func lowest(_ values: [Double?]) -> Set<Int> {
        let known: [Any] = values.map { v -> Any in v.map { KotlinDouble(double: $0) } ?? NSNull() }
        return Set(SchoolComparison.shared.lowest(values: known).map(\.intValue))
    }

    /// «sáb · 92»; hoy y mañana, por su nombre.
    private static func bestDay(_ day: BestDay) -> String {
        let name = day.daysFromToday == 0 ? L("cmp_today") : day.daysFromToday == 1 ? L("cmp_tomorrow") : IsoDay.date(day.date).map { d in
            CalendarLabels.weekdaysShortSunFirst()[Calendar.current.component(.weekday, from: d) - 1]
        } ?? day.date
        return "\(name) · \(day.score)"
    }
}
