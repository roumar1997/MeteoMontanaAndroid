import SwiftUI
import Shared

/// Lo elegido para mirar el diario.
struct DiaryChoice: Equatable {
    var query = ""
    var grades = Set<String>()
    var onsight = false
    var flash = false
    var shared: DiaryFilter { DiaryFilter(query: query, grades: grades, onsight: onsight, flash: flash) }
}

/// Buscar por nombre, escuela, sector o número de piedra, y elegir grados (varios a la vez) y cómo salió.
struct DiaryFilters: View {
    let entries: [JournalSession]
    let info: [String: ViaCatalogInfo]
    @Binding var filter: DiaryChoice
    @FocusState private var searching: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            FloatingSearchField(text: $filter.query, placeholder: L("dy_search"), focused: $searching)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ChoicePill(L("dy_all_count", entries.count), filter.grades.isEmpty && !filter.onsight && !filter.flash) { filter = DiaryChoice(query: filter.query) }
                    ForEach(counts, id: \.0) { g, n in
                        GradeFilterPill(grade: g, label: "\(g.uppercased()) · \(n)", selected: filter.grades.contains(g)) { filter.grades.formSymmetricDifference([g]) }
                    }
                    if filter.flash || entries.contains(where: { $0.alFlash }) { ChoicePill(L("dy_flash"), filter.flash) { filter.flash.toggle() } }
                    if filter.onsight || entries.contains(where: { $0.aVista }) { ChoicePill(L("dy_onsight"), filter.onsight) { filter.onsight.toggle() } }
                }
            }
        }
        .padding(.bottom, 10)
    }

    private var counts: [(String, Int)] {
        Diary.shared.grades(entries: entries, info: info).compactMap { p in (p.first as? String).map { ($0, p.second?.intValue ?? 0) } }
    }
}

/// Las líneas del diario, un mes por tarjeta.
struct DiaryMonths: View {
    let entries: [JournalSession]
    let info: [String: ViaCatalogInfo]
    let withSchool: Bool
    let go: (ProfileRoute) -> Void
    var onMore: ((JournalSession) -> Void)?

    var body: some View {
        ForEach(Diary.shared.months(entries: entries), id: \.month) { month in
            ListCard(rows: month.entries, id: { $0.id }) { GroupTitle(title: monthName(month.month), count: month.entries.count) } row: { e in
                DiaryRow(e: e, info: info[e.id], withSchool: withSchool, go: go, onMore: onMore)
            }
        }
    }
}
