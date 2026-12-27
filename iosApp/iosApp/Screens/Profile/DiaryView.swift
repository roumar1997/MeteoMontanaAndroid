import SwiftUI
import Shared

enum DiaryTab: Hashable { case boulders, routes, gym }

/// Cómo se abre el diario: en qué lista y, si se viene de una escuela, solo lo de allí.
struct DiaryOpening: Equatable {
    var tab: DiaryTab?
    var hardest = false
    var school: String?
    var sector: String?

    static func of(_ filter: String?) -> DiaryOpening {
        guard let filter else { return DiaryOpening() }
        if filter.hasPrefix("school:") {
            let parts = filter.dropFirst(7).components(separatedBy: "|sector:")
            return DiaryOpening(school: parts[0], sector: parts.count > 1 ? parts[1].nilIfBlank : nil)
        }
        switch filter {
        case DiaryKey.boulders: return DiaryOpening(tab: .boulders)
        case DiaryKey.routes: return DiaryOpening(tab: .routes)
        case DiaryKey.hardest: return DiaryOpening(hardest: true)
        default: return DiaryOpening()
        }
    }
}

/// El diario de una persona: lo hecho en roca (bloques o vías) por meses, y lo de rocódromo. Gemelo de `DiaryScreen.kt`.
struct DiaryView: View {
    let uid: String?
    let opening: DiaryOpening
    @StateObject private var vm = ProfileJournalModel()
    @StateObject private var gym = ProfileClimbModel()
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @State private var picked: DiaryTab?
    @State private var filter = DiaryChoice()
    @State private var selected: JournalSession?
    @State private var nav: ProfileRoute?

    init(uid: String?, filter: String? = nil) { self.init(uid: uid, opening: DiaryOpening.of(filter)) }

    init(uid: String?, opening: DiaryOpening) {
        self.uid = uid
        self.opening = opening
        _picked = State(initialValue: opening.tab)
    }

    private var s: ProfileJournalState { vm.state }
    private var own: Bool { uid == nil }
    private var gymsOn: Bool { opening.school == nil && flags.flags.isGymsEnabled }

    /// Lo hecho que toca enseñar: todo, o solo lo de esa escuela y ese sector.
    private var here: [JournalSession] {
        guard let school = opening.school else { return s.done }
        let there = Diary.shared.inSchool(entries: s.done, name: school)
        return opening.sector.map { Diary.shared.inSector(entries: there, info: s.info, name: $0) } ?? there
    }

    var body: some View {
        let here = self.here
        // Quien solo escala vías no abre su diario en una lista vacía.
        let tab = picked ?? (!here.isEmpty && here.allSatisfy { Diary.shared.isRoute(e: $0) } ? .routes : .boulders)
        FullListPage(title: opening.sector ?? opening.school ?? L(own ? "pf_diary" : "dy_title_other"), onRefresh: { await load() }, actions: {
            if opening.school != nil, let id = here.first?.schoolId { OpenLink { nav = .school(id: id, via: nil, viaId: nil) } }
        }, content: {
            if opening.school == nil { tabs(here, tab) }
            if tab == .gym && gymsOn { GymDiaryList(vm: gym, uid: uid) { nav = $0 } } else {
                rock(opening.school != nil ? here : here.filter { Diary.shared.isRoute(e: $0) == (tab == .routes) }, tab)
            }
        })
        .diaryEntryActions($selected, vm)
        .profileRoutes($nav)
        .task { await load() }
        .onChange(of: vm.infoReady) { _, ready in if ready { openHardest() } }
    }

    private func load() async {
        async let journal: Void = vm.load(uid: uid)
        if gymsOn { await gym.load(uid: uid) }
        _ = await journal
    }

    private func openHardest() {
        guard opening.hardest, picked == nil,
              let top = s.done.max(by: { rank($0) < rank($1) }) else { return }
        picked = Diary.shared.isRoute(e: top) ? .routes : .boulders
        if let g = s.gradeOf(e: top)?.lowercased().split(separator: "/").last { filter.grades = [String(g)] }
    }

    private func rank(_ e: JournalSession) -> Int { Int(JournalStatsCalculator.shared.gradeRank(grade: s.gradeOf(e: e) ?? "")) }

    private func tabs(_ here: [JournalSession], _ tab: DiaryTab) -> some View {
        let routes = here.filter { Diary.shared.isRoute(e: $0) }.count
        var segments = [FloatingSegment(DiaryTab.boulders, tabLabel("pf_boulders", vm.state.known ? here.count - routes : nil)),
                        FloatingSegment(DiaryTab.routes, tabLabel("pf_routes", vm.state.known ? routes : nil))]
        if gymsOn { segments.append(FloatingSegment(DiaryTab.gym, tabLabel("pf_gym", gym.loaded && gym.summaryKnown ? Int(gym.summary.ascents) : nil))) }
        return FloatingSegmented(segments: segments, selected: tab) { picked = $0; filter.grades = [] }.padding(.bottom, 10)
    }

    @ViewBuilder private func rock(_ list: [JournalSession], _ tab: DiaryTab) -> some View {
        let rows = Diary.shared.filter(entries: list, info: s.info, f: filter.shared)
        if !list.isEmpty { DiaryFilters(entries: list, info: s.info, filter: $filter) }
        if rows.isEmpty {
            if !list.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("dy_nothing_match")) } else {
                DiaryNotice(state: s, icon: "book", title: L(tab == .routes ? "dy_empty_routes" : "dy_empty_boulders"), note: own ? L("dy_empty_own") : nil) { await load() }
            }
        }
        DiaryMonths(entries: rows, info: s.info, withSchool: opening.school == nil, go: { nav = $0 }, onMore: own ? { selected = $0 } : nil)
    }
}

/// Las escuelas donde ha escalado una persona, primero en la que más ha hecho.
struct DiarySchoolsView: View {
    let uid: String?
    @StateObject private var vm = ProfileJournalModel()
    @State private var nav: ProfileRoute?

    var body: some View {
        let s = vm.state
        let schools = Diary.shared.bySchool(entries: s.done).filter { $0.name.nilIfBlank != nil }
        let top = schools.map { $0.entries.count }.max() ?? 1
        FullListPage(title: L(uid == nil ? "dy_your_schools" : "dy_their_schools"), onRefresh: { await vm.load(uid: uid) }) {
            if schools.isEmpty {
                DiaryNotice(state: s, icon: "mountain.2", title: L("dy_schools_empty"), note: uid == nil ? L("dy_empty_own") : nil) { await vm.load(uid: uid) }
            }
            ListCard(rows: schools, id: { $0.id ?? $0.name }) { school in
                CountedRow(name: school.name, count: school.entries.count, top: top, maxGrade: hardest(school.entries, s), onTap: { nav = .sectors(school: school.name, uid: uid) }) { EmptyView() }
            }
        }
        .profileRoutes($nav)
        .task { await vm.load(uid: uid) }
    }

    private func hardest(_ list: [JournalSession], _ s: ProfileJournalState) -> String? {
        list.compactMap { s.gradeOf(e: $0) }.max { JournalStatsCalculator.shared.gradeRank(grade: $0) < JournalStatsCalculator.shared.gradeRank(grade: $1) }
    }
}

/// Lo hecho en una escuela: por sectores (lo que no tiene, suelto debajo) o, al buscar o elegir grado, las líneas que casan.
struct DiarySectorsView: View {
    let uid: String?
    let school: String
    @StateObject private var vm = ProfileJournalModel()
    @State private var filter = DiaryChoice()
    @State private var selected: JournalSession?
    @State private var nav: ProfileRoute?

    var body: some View {
        let s = vm.state
        let here = Diary.shared.inSchool(entries: s.done, name: school)
        FullListPage(title: school, onRefresh: { await vm.load(uid: uid) }, actions: {
            if let id = here.compactMap({ $0.schoolId }).first { OpenLink { nav = .school(id: id, via: nil, viaId: nil) } }
        }, content: {
            if here.isEmpty {
                DiaryNotice(state: s, icon: "mountain.2", title: L("dy_school_empty")) { await vm.load(uid: uid) }
            } else if !vm.infoReady {
                // Hasta saber de qué sector es cada cosa no se enseña nada: si no, saldría todo como «Sin sector» y se movería.
                ProgressView().tint(Cumbre.terra).padding(.top, 60)
            } else {
                DiaryFilters(entries: here, info: s.info, filter: $filter)
                if filter.shared.active { matching(here, s) } else { sectors(here, s) }
            }
        })
        .diaryEntryActions($selected, vm)
        .profileRoutes($nav)
        .task { await vm.load(uid: uid) }
    }

    @ViewBuilder private func matching(_ here: [JournalSession], _ s: ProfileJournalState) -> some View {
        let rows = Diary.shared.filter(entries: here, info: s.info, f: filter.shared)
        if rows.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("dy_nothing_match")) }
        DiaryMonths(entries: rows, info: s.info, withSchool: false, go: { nav = $0 }, onMore: uid == nil ? { selected = $0 } : nil)
    }

    @ViewBuilder private func sectors(_ here: [JournalSession], _ s: ProfileJournalState) -> some View {
        let sectors = Diary.shared.sectors(entries: here, info: s.info)
        let top = sectors.map { Int($0.count) }.max() ?? 1
        let loose = Diary.shared.withoutSector(entries: here, info: s.info)
        ListCard(rows: sectors, id: { $0.name }) { x in
            CountedRow(name: x.name, count: Int(x.count), top: top, maxGrade: x.maxGrade, onTap: { nav = .diary(filter: "school:\(school)|sector:\(x.name)", uid: uid) }) {
                LineThumb(photoUrl: x.photoUrl, linePath: x.linePath, grade: x.maxGrade, side: 46)
            }
        }
        ListCard(rows: loose, id: { $0.id }) { GroupTitle(title: L("dy_no_sector"), count: loose.count) } row: { e in
            DiaryRow(e: e, info: s.info[e.id], withSchool: false, go: { nav = $0 }, onMore: uid == nil ? { selected = $0 } : nil)
        }
    }
}

/// Mientras no se sabe cuántos hay, la pestaña va sin número.
private func tabLabel(_ key: String, _ count: Int?) -> String { count.map { L("dy_count", L(key), $0) } ?? L(key) }

private extension ProfileJournalState {
    /// Ya se sabe cuántos hay: sin eso no se dice «0».
    var known: Bool { !entries.isEmpty || !(loading || failed) }
}

/// Lo que se está probando y aún no ha salido, por escuelas, con la nota que tiene hoy cada una.
struct ProjectsView: View {
    let uid: String?
    @StateObject private var vm = ProfileJournalModel()
    @State private var picked: Bool?
    @State private var nav: ProfileRoute?

    var body: some View {
        let s = vm.state
        let count = s.projects.filter { Diary.shared.isRoute(e: $0) }.count
        // Si solo hay vías, se abre en vías.
        let routes = picked ?? (count > 0 && count == s.projects.count)
        let shown = s.projects.filter { Diary.shared.isRoute(e: $0) == routes }
        FullListPage(title: L("pf_projects"), onRefresh: { await vm.load(uid: uid) }) {
            HStack(spacing: 6) {
                ChoicePill(tabLabel("pf_boulders", s.known ? s.projects.count - count : nil), !routes) { picked = false }
                ChoicePill(tabLabel("pf_routes", s.known ? count : nil), routes) { picked = true }
                Spacer(minLength: 0)
            }
            .padding(.bottom, 10)
            if shown.isEmpty {
                DiaryNotice(state: s, icon: "circle", title: L(routes ? "dy_projects_empty_routes" : "dy_projects_empty_boulders"),
                            note: uid == nil ? L("dy_projects_empty_note") : nil) { await vm.load(uid: uid) }
            }
            ForEach(Diary.shared.bySchool(entries: shown), id: \.name) { school in
                ListCard(rows: school.entries, id: { $0.id }) { head(school, s) } row: { e in
                    DiaryRow(e: e, info: s.info[e.id], withSchool: false, withDate: false, go: { nav = $0 })
                }
            }
        }
        .profileRoutes($nav)
        .task { await vm.load(uid: uid) }
    }

    private func head(_ school: DiarySchool, _ s: ProfileJournalState) -> some View {
        HStack(spacing: 6) {
            Text(school.name.nilIfBlank ?? L("dy_school_missing")).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
            if let score = school.id.flatMap({ s.places.score(id: $0) })?.intValue { MeetupTag(L("dy_today", score), color: .white, fill: Cumbre.score(score)) }
            Spacer(minLength: 0)
            if let id = school.id { OpenLink { nav = .school(id: id, via: nil, viaId: nil) } }
        }
    }
}
