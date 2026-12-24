import SwiftUI
import Shared

// Las hojas de filtros de las tres pestañas de Escuelas. Gemelo de `SchoolsFilterSheets.kt`.

/// Escala de grados de los filtros: la de proponer, sin «PROY» (proyecto, sin grado).
let EXPLORE_GRADE_LADDER: [String] = BOULDER_GRADES.filter { $0 != "PROY" }

/// Secciones de la hoja: cada chip de la lista abre la suya.
enum FilterFocus: String { case grade, what, rock, height, distance, orientation, show, sort }

private let distances: [Double?] = [25, 50, 100, 150, 200, 300, 400, 500, nil]
private let orientations = ["N", "NE", "E", "SE", "S", "SO", "O", "NO"]
private let rockTypes = ["Granito", "Caliza", "Arenisca", "Basalto", "Conglomerado", "Pizarra"]
/// Con altura elegida, de dónde sale: vídeo o encadenes, solo vídeo o solo encadenes.
let betaSources = [("", "filter_beta_any"), ("_VIDEO", "filter_beta_video"), ("_SENDS", "filter_beta_sends")]

struct SchoolsFilterSheet: View {
    @ObservedObject var vm: SchoolListViewModel

    var body: some View {
        FloatingFilterSheet(resultLabel: L("fl_see", LP("fl_schools", vm.filtered.count)), canClear: vm.activeFilterCount > 0, onClear: vm.clearFilters) {
            WhatSection(style: $vm.style)
            RockSection(vm: vm)
            DistanceSection(km: $vm.maxDistanceKm)
            FilterSection(FilterFocus.show.rawValue, L("fl_which_schools")) {
                ChoicePill(L("fl_all_f"), vm.showMode == .all) { vm.showMode = .all }
                ChoicePill(L("schools_which_favs"), vm.showMode == .favorites) { vm.showMode = .favorites }
                ChoicePill(L("fl_saved_offline"), vm.showMode == .saved) { vm.showMode = .saved }
            }
            FilterSection(FilterFocus.sort.rawValue, L("fl_sort")) {
                ForEach(SchoolListViewModel.SortMode.allCases, id: \.self) { s in ChoicePill(s.label, vm.sortBy == s) { vm.sortBy = s } }
            }
        }
    }
}

struct LinesFilterSheet: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    var focus: FilterFocus?

    var body: some View {
        FloatingFilterSheet(
            resultLabel: explore.loading ? L("fl_searching") : L("fl_see", LP("fl_lines", explore.hits.count)),
            canClear: vm.commonFilterCount + explore.activeFilterCount > 0,
            onClear: { vm.clearFilters(); explore.clearAll() }, focus: focus?.rawValue
        ) {
            GradeSection(min: explore.gradeMin, max: explore.gradeMax, onChange: explore.setGradeRange)
            WhatSection(style: $vm.style)
            RockSection(vm: vm)
            FilterSection(FilterFocus.height.rawValue, L("fl_height")) {
                ChoicePill(L("fl_height_any"), explore.height == nil) { explore.height = nil }
                ChoicePill(L("fl_height_tall"), explore.height == "TALL") { explore.height = "TALL" }
                ChoicePill(L("fl_height_short_people"), explore.height == "SHORT") { explore.height = "SHORT" }
            }
            if explore.height != nil {
                FilterSection("source", L("fl_beta_source")) {
                    ForEach(betaSources, id: \.0) { key, label in ChoicePill(L(label), explore.heightSource == key) { explore.heightSource = key } }
                }
            }
            DistanceSection(km: $vm.maxDistanceKm)
            FilterSection(FilterFocus.orientation.rawValue, L("fl_orientation")) {
                ChoicePill(L("fl_all_f"), explore.orientations.isEmpty) { explore.orientations = [] }
                ForEach(orientations, id: \.self) { o in ChoicePill(aspectLabel(o), explore.orientations.contains(o)) { explore.toggleOrientation(o) } }
            }
            FilterSection(FilterFocus.sort.rawValue, L("fl_sort")) {
                ForEach(ExploreLinesViewModel.Sort.allCases, id: \.self) { s in ChoicePill(s.label, explore.sortBy == s) { explore.sortBy = s } }
            }
        }
    }
}

struct GymsFilterSheet: View {
    @ObservedObject var vm: GymsViewModel

    var body: some View {
        FloatingFilterSheet(resultLabel: L("fl_see", LP("fl_gyms", vm.items.count)), canClear: vm.filter.activeCount > 0, onClear: vm.clearFilters) {
            FilterSection("climb", L("fl_climb")) {
                pill("gym_filter_boulder", \.boulder)
                pill("gym_filter_rope", \.rope)
            }
            FilterSection(FilterFocus.show.rawValue, L("fl_which_gyms")) {
                pill("gym_filter_free", \.onlyFree)
                pill("gym_filter_street", \.onlyStreet)
                pill("gym_filter_open_now", \.openNow)
                pill("gym_filter_favorites", \.onlyFavorites)
                pill("gym_filter_closed", \.showClosed)
            }
            DistanceSection(km: $vm.filter.maxDistanceKm)
        }
    }

    private func pill(_ key: String, _ path: WritableKeyPath<GymFilterState, Bool>) -> some View {
        ChoicePill(L(key), vm.filter[keyPath: path]) { vm.filter[keyPath: path].toggle() }
    }
}

// MARK: - Secciones comunes

private struct WhatSection: View {
    @Binding var style: String?
    var body: some View {
        FilterSection(FilterFocus.what.rawValue, L("fl_what")) {
            ChoicePill(L("fl_all_m"), style == nil) { style = nil }
            ChoicePill(L("w_boulder"), style == "Bloque") { style = "Bloque" }
            ChoicePill(L("w_route"), style == "Vía") { style = "Vía" }
        }
    }
}

private struct RockSection: View {
    @ObservedObject var vm: SchoolListViewModel
    var body: some View {
        FilterSection(FilterFocus.rock.rawValue, L("fl_rock")) {
            ChoicePill(L("fl_all_f"), vm.rocks.isEmpty) { vm.rocks = [] }
            ForEach(rockTypes, id: \.self) { r in ChoicePill(rockLabel(r), vm.rocks.contains(r)) { vm.toggleRock(r) } }
        }
    }
}

struct DistanceSection: View {
    @Binding var km: Double?
    var body: some View {
        FilterSection(FilterFocus.distance.rawValue, L("fl_distance")) {
            ForEach(distances, id: \.self) { d in ChoicePill(d.map { "\(Int($0)) km" } ?? L("fl_all_f"), km == d) { km = d } }
        }
    }
}

/// Barra de grados. En los topes no se manda límite: así entran también los que no tienen grado.
struct GradeSection: View {
    let min: String?
    let max: String?
    let onChange: (String?, String?) -> Void

    var body: some View {
        let ladder = EXPLORE_GRADE_LADDER
        let from = min.flatMap { ladder.firstIndex(of: $0) } ?? 0
        let to = max.flatMap { ladder.firstIndex(of: $0) } ?? ladder.count - 1
        VStack(alignment: .leading, spacing: 7) {
            Text(L("fl_grade")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            HStack(spacing: 6) {
                Text(L("fl_grade_from")).font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                GradePill(grade: ladder[from], large: true)
                Spacer()
                Text(L("fl_grade_to")).font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                GradePill(grade: ladder[to], large: true)
            }
            GradeRangeBar(colors: ladder.map { GradeColor.style($0).dark ? GradePill.easy : GradeColor.color($0) }, from: from, to: to) { a, b in
                onChange(a > 0 ? ladder[a] : nil, b < ladder.count - 1 ? ladder[b] : nil)
            }
        }
        .padding(.top, 14).id(FilterFocus.grade.rawValue)
    }
}

extension SchoolListViewModel {
    /// Filtros que comparten «Escuelas» y «Vías y bloques».
    var commonFilterCount: Int { [maxDistanceKm != Self.defaultDistanceKm, style != nil, !rocks.isEmpty].filter { $0 }.count }
    var activeFilterCount: Int { commonFilterCount + (showMode == .all ? 0 : 1) }
}

extension ExploreLinesViewModel {
    var activeFilterCount: Int { [gradeMin != nil || gradeMax != nil, !orientations.isEmpty, sortBy != .distance, height != nil].filter { $0 }.count }
}
