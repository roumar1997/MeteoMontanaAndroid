import Shared
import SwiftUI

/// Una piedra de la guía: sus fotos con las líneas pintadas y debajo una fila por línea, con el mismo número que en la foto.
struct GuideStoneCard: View {
    let stone: GuideBlock
    /// Grado elegido arriba: las demás líneas se apagan.
    let grade: String?
    @ObservedObject var model: SchoolBlocksExplorerModel
    let actions: GuideActions
    @State private var photo = 0
    @State private var ratios: [Int: CGFloat] = [:]
    @Environment(\.schoolRestrictions) private var restrictions

    /// Una foto con su cara y el número de su primera línea.
    private struct Shot { let face: GuideFace; let first: Int }

    var body: some View {
        let faces = stone.faces
        let lines = faces.flatMap(\.lines)
        let positions = faces.flatMap { Array($0.lines.indices) }
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 4) {
                Text(stoneName(stone.blockName)).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if let restrictions { RestrictionMarkButton(items: restrictions.forBlockId(stone.blockId)) }
                FloatingHeaderIcon(icon: "map", label: L("fl_see_on_map")) { actions.onShowOnMap(stone.blockId) }.frame(width: 40)
                FloatingHeaderIcon(icon: "arrow.triangle.turn.up.right.diamond", label: L("fl_menu_directions")) { actions.onDirections(stone.blockId) }.frame(width: 40)
                HStack(spacing: 3) {
                    Text(L("fl_open")).font(.system(size: 13, weight: .semibold))
                    Image(systemName: "chevron.right").font(.system(size: 11, weight: .semibold))
                }
                .foregroundStyle(Cumbre.terra)
            }
            .contentShape(Rectangle())
            .onTapGesture { actions.onOpen(lines.first?.lineId, stone.blockId) }
            .accessibilityAddTraits(.isButton)
            photos(shots(faces))
            ForEach(Array(lines.enumerated()), id: \.offset) { i, h in
                if i > 0 { Divider().overlay(Cumbre.rule) }
                row(h, title: h.lineName?.nilIfBlank ?? L("esc_line_n", positions[i] + 1), number: i + 1)
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 10).floatingCard()
    }

    private func shots(_ faces: [GuideFace]) -> [Shot] {
        var next = 1
        var out: [Shot] = []
        for f in faces {
            if f.photo != nil { out.append(Shot(face: f, first: next)) }
            next += f.lines.count
        }
        return out
    }

    @ViewBuilder private func photos(_ shots: [Shot]) -> some View {
        if !shots.isEmpty {
            PhotoCarousel(photos: shots.map { CarouselPhoto(url: $0.face.photo ?? "", firstNumber: $0.first, count: $0.face.lines.count) },
                          current: $photo, ratios: ratios) { i in
                TopoFill(photo: shots[i].face.photo ?? "", vias: shots[i].face.topoVias(from: shots[i].first)) { ratios[i] = $0 }
                    .contentShape(Rectangle())
                    .onTapGesture { actions.onOpen(shots[i].face.lines.first?.lineId, stone.blockId) }
                    .accessibilityElement().accessibilityLabel(L("fl_photo_of", stoneName(stone.blockName))).accessibilityAddTraits(.isButton)
            }
            .padding(.bottom, 4)
        }
    }

    private func row(_ h: LineSearchHit, title: String, number: Int) -> some View {
        HStack(spacing: 9) {
            LineNumber(number: number, grade: h.grade)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                let facts = [startTypeLabel(h.startType), stars(h)].compactMap { $0 }.joined(separator: " · ")
                if !facts.isEmpty { MutedText(facts) }
                CommunityBadgesRow(hit: h)
                if let d = h.lineDescription, !d.trimmingCharacters(in: .whitespaces).isEmpty {
                    Text(d).font(.system(size: 12.5)).italic().foregroundStyle(Cumbre.ink2).lineLimit(4)
                }
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            SplitGradePill(grade: h.grade, lineId: h.lineId)
            TickButton(hit: h, model: model, actions: actions)
        }
        .padding(.vertical, 7).contentShape(Rectangle())
        .opacity(grade != nil && (h.grade ?? "?") != grade ? 0.35 : 1)
        .onTapGesture { actions.onOpen(h.lineId, h.blockId) }
    }

    private func stars(_ h: LineSearchHit) -> String? {
        guard let r = h.rating?.doubleValue, (h.ratingCount?.intValue ?? 0) > 0 else { return nil }
        return "★ " + DecimalsKt.oneDecimal(value: r, lang: LanguageManager.shared.effectiveCode)
    }
}
