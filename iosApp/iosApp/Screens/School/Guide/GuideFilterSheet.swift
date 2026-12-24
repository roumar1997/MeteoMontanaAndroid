import Shared
import SwiftUI

/// Lo que se filtra menos: a qué cara miran, lo que te falta y la altura de los vídeos.
struct GuideFilterSheet: View {
    @ObservedObject var model: SchoolBlocksExplorerModel

    /// N/S/E/O de `SchoolLinesExplorer.FACES`.
    private static let faces = [("N", "sguide_north"), ("E", "sguide_east"), ("S", "sguide_south"), ("O", "sguide_west")]

    private var result: String {
        guard model.isFiltering else { return L("fl_see_all") }
        let n = model.guideView.map { Int($0.lineCount) } ?? 0
        return n == 0 ? L("fl_none_like_this") : L("fl_see", LP("fl_lines", n))
    }

    var body: some View {
        FloatingFilterSheet(title: L("fl_more_filters"), resultLabel: result, canClear: model.moreFilters > 0, onClear: model.clearMoreFilters) {
            FilterSection("faces", L("fl_faces_to")) {
                ForEach(SchoolLinesExplorer.shared.FACES, id: \.self) { f in
                    ChoicePill(Self.faces.first { $0.0 == f }.map { L($0.1) } ?? f, model.faces.contains(f)) {
                        if model.faces.contains(f) { model.faces.remove(f) } else { model.faces.insert(f) }
                    }
                }
            }
            FilterSection("mine", L("fl_guide_mine")) { ChoicePill(L("fl_not_done"), model.onlyNotDone) { model.onlyNotDone.toggle() } }
            FilterSection("height", L("fl_height")) {
                height(BetaHeights.shared.TALL, L("fl_height_tall"))
                height(BetaHeights.shared.SHORT, L("fl_height_short_people"))
            }
            if model.picksHeight {
                FilterSection("source", L("fl_beta_source")) {
                    ForEach(["", "_VIDEO", "_SENDS"], id: \.self) { s in
                        ChoicePill(SchoolBlocksExplorerModel.sourceLabel(s), model.betaSource == s) { model.betaSource = s }
                    }
                }
            }
        }
    }

    private func height(_ h: String, _ label: String) -> some View {
        ChoicePill(label, model.betas.contains(h)) {
            var next = model.betas.subtracting([BetaHeights.shared.ANY])
            if next.contains(h) { next.remove(h) } else { next.insert(h) }
            model.betas = next
        }
    }
}
