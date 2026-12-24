import Shared
import SwiftUI

/// Buscar una línea, una piedra, un sector o un parking de la escuela. Cómo se busca lo decide shared (`searchSchool`).
struct SchoolViaSearchSheet: View {
    let blocks: [Block]
    /// La piedra (o el sitio) y, si se ha elegido una línea, cuál.
    let onPick: (Block, String?) -> Void
    @State private var query = ""
    @FocusState private var focused: Bool
    @ObservedObject private var gradeSplits = GradeSplitsStore.shared

    var body: some View {
        let hits = SchoolSearchKt.searchSchool(blocks: blocks, query: query, limit: 30)
        VStack(spacing: 10) {
            FloatingSearchField(text: $query, placeholder: L("Buscar bloques, vías, sectores, parkings…"), focused: $focused)
            ScrollView {
                VStack(spacing: 0) {
                    if hits.isEmpty, query.trimmingCharacters(in: .whitespaces).count >= Int(SchoolSearchKt.SCHOOL_SEARCH_MIN_CHARS) {
                        Text(L("Sin resultados en esta escuela")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                            .frame(maxWidth: .infinity, alignment: .leading).padding(14)
                    }
                    ForEach(Array(hits.enumerated()), id: \.offset) { i, hit in
                        if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                        Button { if let b = blocks.first(where: { $0.id == hit.blockId }) { onPick(b, hit.lineId) } } label: { row(hit) }.buttonStyle(.plain)
                    }
                }
                .floatingCard().opacity(query.trimmingCharacters(in: .whitespaces).count < 2 ? 0 : 1)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .padding(.horizontal, 16).padding(.top, 20)
        .background(Cumbre.bg.ignoresSafeArea())
        .presentationDetents([.large])
        .task {
            // La hoja tiene que estar ya en pantalla: sin este respiro el foco se pierde y el teclado no sale.
            try? await Task.sleep(nanoseconds: 350_000_000)
            focused = true
        }
    }

    private func row(_ h: SchoolSearchHit) -> some View {
        HStack(spacing: 10) {
            badge(h.kind)
            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 6) {
                    Text(h.label).font(.system(size: 15, weight: .medium)).foregroundStyle(Cumbre.ink)
                    if let grade = h.grade { GradePill(grade: grade, small: true, split: h.lineId.flatMap { gradeSplits.splits[$0] }) }
                }
                Text(subtitle(h)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            }
            .lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 12).padding(.vertical, 9).contentShape(Rectangle())
        .onAppear { gradeSplits.want(h.lineId) }
    }

    @ViewBuilder private func badge(_ kind: SchoolSearchKind) -> some View {
        switch kind {
        case .sector: letter("S", blockTypeColor("ZONE"), 12)
        case .parking: letter("P", blockTypeColor("PARKING"), 6)
        default:
            Image(kind == .route ? "kind_route" : "kind_boulder").renderingMode(.template).resizable().scaledToFit()
                .foregroundStyle(Cumbre.terra).frame(width: 24, height: 24)
        }
    }

    private func letter(_ text: String, _ color: UIColor, _ radius: CGFloat) -> some View {
        Text(text).font(.system(size: 12, weight: .bold)).foregroundStyle(.white)
            .frame(width: 24, height: 24).background(Color(uiColor: color), in: RoundedRectangle(cornerRadius: radius))
    }

    private func subtitle(_ h: SchoolSearchHit) -> String {
        switch h.kind {
        case .sector: return L("school_map_view_sector_fallback")
        case .parking: return L("school_map_view_parking_fallback")
        default: return h.parentName.map { stoneName($0) } ?? lineCount(Int(h.lineCount), h.kind == .route ? "ROUTE" : "BOULDER")
        }
    }
}
