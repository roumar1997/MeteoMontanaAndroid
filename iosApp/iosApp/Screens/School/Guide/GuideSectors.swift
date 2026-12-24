import Shared
import SwiftUI

/// «Zona alta», «Sin sector» o, al filtrar por orientación, las que nadie ha votado.
func sectorTitle(_ s: GuideSector) -> String {
    s.unknownFace ? L("sguide_unknown_face") : s.sector ?? L("blocks_no_sector")
}

/// «4 piedras · 12 bloques · mejor de 11 a 15 h».
func sectorSummary(_ s: GuideSector, _ hours: SectorHours?) -> String {
    var parts = [LP("fl_stones", s.blocks.count), s.linesLabel(lang: LanguageManager.shared.effectiveCode)]
    if let from = hours?.bestFrom?.intValue, let to = hours?.bestTo?.intValue { parts.append(L("fl_best_hours", from, to + 1)) }
    return parts.joined(separator: " · ")
}

/// Los sectores de la escuela: dónde están, cuánto tienen y cuánto llevas hecho.
struct GuideSectorsCard: View {
    let sectors: [GuideSector]
    let doneIds: Set<String>
    let hours: (GuideSector) -> SectorHours?
    let onOpen: (GuideSector) -> Void
    @Environment(\.schoolRestrictions) private var restrictions

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(L(sectors.contains { $0.sector != nil } ? "fl_guide_sectors" : "fl_guide_all_stones"))
                .font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
            ForEach(Array(sectors.enumerated()), id: \.element.key) { i, s in
                if i > 0 { Divider().overlay(Cumbre.rule) }
                row(s)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 12).floatingCard()
    }

    private func row(_ s: GuideSector) -> some View {
        let done = Int(s.doneCount(doneIds: doneIds)), total = Int(s.lineCount)
        return HStack(spacing: 10) {
            if let c = center(s) { MiniSatellite(lat: c.lat, lon: c.lon, side: 70) }
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(sectorTitle(s)).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                    if let restrictions, !s.unknownFace { RestrictionMarkButton(items: restrictions.allInSectorNamed(s.sector)) }
                }
                MutedText(sectorSummary(s, hours(s)), lines: 2)
                GeometryReader { g in
                    let full = g.size.width * 0.7
                    let part = total > 0 ? CGFloat(done) / CGFloat(total) : 0
                    ZStack(alignment: .leading) {
                        Capsule().fill(Cumbre.paper).frame(width: full)
                        Capsule().fill(Cumbre.ok).frame(width: full * part)
                    }
                }
                .frame(height: 4).padding(.top, 2)
                MutedText(done > 0 ? L("fl_done_of", done, total) : L("fl_done_none"))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2)
        }
        .multilineTextAlignment(.leading).padding(.vertical, 10).contentShape(Rectangle())
        .onTapGesture { onOpen(s) }
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityIdentifier("guide_sector")
    }

    private func center(_ s: GuideSector) -> (lat: Double, lon: Double)? {
        let spots = s.blocks.compactMap { b in b.lat.flatMap { la in b.lon.map { (la.doubleValue, $0.doubleValue) } } }
        guard !spots.isEmpty else { return nil }
        let n = Double(spots.count)
        return (spots.reduce(0) { $0 + $1.0 } / n, spots.reduce(0) { $0 + $1.1 } / n)
    }
}
