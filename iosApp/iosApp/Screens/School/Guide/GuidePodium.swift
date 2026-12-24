import Shared
import SwiftUI

/// Las tres líneas destacadas de la escuela: las más repetidas o las mejor valoradas.
struct GuidePodium: View {
    let lines: [LineSearchHit]
    let rated: Bool
    let onToggle: () -> Void
    let onOpen: (LineSearchHit) -> Void

    private static let medals = [Color(hex: 0xE0A92E), Color(hex: 0xB4B4B4), Color(hex: 0xC07A45)]

    var body: some View {
        let top = Array(lines.prefix(3))
        // Con tres, el primero va en medio.
        let order = top.count == 3 ? [1, 0, 2] : Array(top.indices)
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Text(L(rated ? "fl_guide_rated" : "fl_guide_repeated")).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Button(action: onToggle) {
                    Text(L(rated ? "fl_guide_show_repeated" : "fl_guide_show_rated")).font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(Cumbre.terra).padding(.vertical, 6).padding(.leading, 6).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 4)
            HStack(alignment: .bottom, spacing: 6) {
                ForEach(order, id: \.self) { i in step(top[i], place: i) }
            }
        }
        .padding(.horizontal, 10).padding(.vertical, 12).floatingCard()
        .guideTarget("detail_blocks.podium")
    }

    private func step(_ h: LineSearchHit, place: Int) -> some View {
        let medal = Self.medals[place]
        let side: CGFloat = place == 0 ? 88 : 74
        return Button { onOpen(h) } label: {
            VStack(spacing: 4) {
                LineThumb(photoUrl: h.photoPath, linePath: h.linePath, grade: h.grade, side: side - 10).clipShape(Circle())
                    .padding(5).overlay(Circle().strokeBorder(medal, lineWidth: 3))
                    .overlay(alignment: .bottom) {
                        Text("\(place + 1)").font(.system(size: 12, weight: .bold)).foregroundStyle(Color(hex: 0x1C1C1A))
                            .frame(width: 22, height: 22).background(medal, in: Circle()).offset(y: 8)
                    }
                    .padding(.bottom, 8)
                Text(h.lineName ?? stoneName(h.blockName)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                SplitGradePill(grade: h.grade, lineId: h.lineId)
                Text(merit(h)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func merit(_ h: LineSearchHit) -> String {
        if rated, let r = h.rating?.doubleValue { return "★ " + DecimalsKt.oneDecimal(value: r, lang: LanguageManager.shared.effectiveCode) }
        return LP("fl_people", h.repetitions?.intValue ?? 0)
    }
}
