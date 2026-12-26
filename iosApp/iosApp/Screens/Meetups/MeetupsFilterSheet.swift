import Shared
import SwiftUI

private let distances: [Int?] = [25, 50, 100, 200, 500, nil]

struct MeetupsFilterSheet: View {
    @ObservedObject var vm: MeetupsViewModel
    @State private var picking = false
    @State private var womenOnly = false

    var body: some View {
        FloatingFilterSheet(resultLabel: L("fl_see", LP("fl_meetups", vm.shown.count)), canClear: vm.activeFilters > 0, onClear: vm.clearFilters) {
            FilterSection("days", L("fl_meetups_days")) {
                ChoicePill(L("fl_meetups_any_day"), vm.days.isEmpty) { vm.days = [] }
                ForEach(MeetupDays.next(), id: \.self) { d in ChoicePill(MeetupDays.label(d), vm.days.contains(d)) { vm.days.formSymmetricDifference([d]) } }
            }
            FilterSection("kind", L("fl_meetups_kind")) {
                ChoicePill(L("fl_meetups_any"), vm.discipline == nil) { vm.discipline = nil }
                ForEach(["BOULDER", "ROUTE", "BOTH"], id: \.self) { d in ChoicePill(disciplineLabel(d), vm.discipline == d) { vm.discipline = d } }
            }
            FilterSection("distance", L("fl_distance")) {
                ForEach(distances, id: \.self) { km in ChoicePill(km.map { "\($0) km" } ?? L("fl_all_f"), vm.maxDistanceKm == km) { vm.maxDistanceKm = km } }
            }
            FilterSection("who", L("fl_meetups_who")) {
                ChoicePill(L("fl_all_f"), vm.relation == nil && vm.privacy == nil) { vm.setRelation(nil); vm.privacy = nil }
                let following = vm.relation == MeetupsViewModel.following
                ChoicePill(L("meetups_filter_following"), following) { vm.setRelation(following ? nil : MeetupsViewModel.following) }
                ForEach(["FOLLOWERS", "WOMEN"], id: \.self) { p in
                    ChoicePill(privacyLabel(p), vm.privacy == p) {
                        if p == "WOMEN" && !vm.isWoman { womenOnly = true } else { vm.privacy = vm.privacy == p ? nil : p }
                    }
                }
            }
            FilterSection("school", L("meetups_filter_school")) {
                ChoicePill(L("fl_all_f"), vm.schoolId == nil) { vm.setSchool(id: nil, name: nil) }
                ChoicePill(vm.schoolName ?? L("create_meetup_school_search"), vm.schoolId != nil) { picking = true }
            }
        }
        .sheet(isPresented: $picking) { SchoolPickerSheet { vm.setSchool(id: $0.id, name: $0.name) } }
        .sheet(isPresented: $womenOnly, onDismiss: { Task { await vm.refreshMe() } }) { GenderGateSheet() }
    }
}

/// Una quedada no mixta pide decir el género en el perfil: se explica y se lleva directamente a editarlo.
struct GenderGateSheet: View {
    @State private var editing = false
    var body: some View {
        FloatingSheet(title: L("gender_gate_dialog_quedadas_no_mixto")) {
            SheetNote(L("gender_gate_dialog_v2_las_quedadas_no_mixto_son"))
        } footer: {
            WideButton(L("gender_gate_dialog_v2_editar_perfil")) { editing = true }
        }
        .fullScreenCover(isPresented: $editing) {
            NavigationStack {
                EditProfileView().toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("common_close")) { editing = false } } }
            }
        }
    }
}

/// Elegir una escuela escribiendo su nombre: en los filtros y en los avisos de quedadas.
struct SchoolPickerSheet: View {
    var title = L("meetups_screen_v2_buscar_escuela")
    var note: String?
    let onPick: (School) -> Void
    @State private var query = ""
    @State private var results: [School] = []
    @State private var searched = false
    @FocusState private var focused: Bool
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let text = query.trimmingCharacters(in: .whitespaces)
        FloatingSheet(title: title, subtitle: note) {
            FloatingSearchField(text: $query, placeholder: L("meetups_screen_v2_ej_zarzalejo_pedriza"), focused: $focused)
            VStack(alignment: .leading, spacing: 0) {
                if searched && results.isEmpty { SheetNote(L("meetups_screen_v2_sin_resultados")).padding(.top, 8) }
                ForEach(Array(results.enumerated()), id: \.element.id) { i, school in
                    if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                    Button { onPick(school); dismiss() } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(school.name).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            if let place = school.location { Text(place).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
                        }
                        .frame(maxWidth: .infinity, minHeight: 50, alignment: .leading).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            // Alto mínimo: la hoja no salta mientras llegan los resultados.
            .frame(maxWidth: .infinity, minHeight: 340, alignment: .topLeading).padding(.top, 8)
        }
        // Al seguir escribiendo se cancela la anterior: una respuesta lenta no puede pisar la de ahora.
        .task(id: text) {
            guard text.count >= 2 else { results = []; searched = false; return }
            try? await Task.sleep(nanoseconds: 200_000_000)
            guard !Task.isCancelled, let found = try? await AppDependencies.shared.container.searchSchools.invoke(query: text, limit: 8), !Task.isCancelled else { return }
            results = found
            searched = true
        }
        .task { try? await Task.sleep(nanoseconds: 400_000_000); focused = true }
    }
}
