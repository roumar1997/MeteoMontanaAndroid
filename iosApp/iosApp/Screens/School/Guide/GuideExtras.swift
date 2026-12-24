import Shared
import SwiftUI

/// Para llevar: el mapa general de la escuela y la guía en PDF.
struct GuideExtras: View {
    let school: School
    @ObservedObject var model: SchoolBlocksExplorerModel
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @State private var mapOpen = false
    @State private var choosing = false

    private var pdfOn: Bool { flags.isEnabled(FeatureKey.shared.GUIDE_PDF) }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(L("fl_guide_paper")).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink).padding(.bottom, 2)
            if model.overview != nil { SheetAction(icon: "map", label: L("fl_school_map")) { mapOpen = true } }
            SheetAction(icon: "arrow.down.doc", label: L(model.makingPDF ? "sguide_making_pdf" : "sguide_download_pdf"), action: download) {
                if model.makingPDF { ProgressView().controlSize(.small) }
            }
            .disabled(!pdfOn || model.makingPDF).opacity(pdfOn ? 1 : 0.5)
            if !pdfOn { FeatureOffNotice(message: flags.message(FeatureKey.shared.GUIDE_PDF)) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 12).floatingCard()
        .fullScreenCover(isPresented: $mapOpen) { fullMap }
        .sheet(isPresented: $choosing) { chooser }
    }

    /// Con red, un mapa de verdad; sin ella, la última imagen guardada.
    @ViewBuilder private var fullMap: some View {
        if model.isOnline, !model.overviewBlocks.isEmpty {
            GuideLiveMap(blocks: model.overviewBlocks) { name in model.openSectorNamed(name) }
        } else if let overview = model.overview {
            GuideOverviewFullScreen(overview: overview) { name in model.openSectorNamed(name) }
        }
    }

    private func download() {
        if (model.guideView?.sectors.count ?? 0) > 1 { choosing = true } else { make(nil) }
    }

    private func make(_ key: String?) {
        choosing = false
        Task { await model.exportPDF(schoolId: school.id, schoolName: school.name, sectorKey: key) }
    }

    private var chooser: some View {
        FloatingSheet(title: L("sguide_download_pdf")) {
            SheetAction(icon: "book", label: L("sguide_whole_school")) { make(nil) }
            SheetNote(L("sguide_one_sector"))
            ForEach(model.guideView?.sectors ?? [], id: \.key) { s in
                SheetAction(icon: "mappin.and.ellipse", label: sectorTitle(s), detail: s.linesLabel(lang: LanguageManager.shared.effectiveCode)) { make(s.key) }
            }
        } footer: { EmptyView() }
    }
}
