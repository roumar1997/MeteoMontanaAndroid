import Shared
import SwiftUI

/// Un sector a pantalla completa: su foto aérea con las piedras, sus grados y cada piedra con sus líneas.
struct GuideSectorPage: View {
    let sector: GuideSector
    let schoolId: String
    let hours: SectorHours?
    @ObservedObject var model: SchoolBlocksExplorerModel
    let safeTop: CGFloat
    let bottom: CGFloat
    let actions: GuideActions
    @State private var grade: String?
    @Environment(\.schoolRestrictions) private var restrictions

    private var stones: [GuideBlock] {
        guard let grade else { return sector.blocks }
        return sector.blocks.filter { b in b.lines.contains { ($0.grade ?? "?") == grade } }
    }

    var body: some View {
        ZStack(alignment: .top) {
            Cumbre.bg
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 10) {
                        SectorAerial(sector: sector, schoolId: schoolId, model: model) { id in
                            grade = nil
                            DispatchQueue.main.async {
                                withAnimation(.easeInOut(duration: 0.35)) { proxy.scrollTo(id, anchor: UnitPoint(x: 0.5, y: 0.15)) }
                            }
                        }
                        facts
                        grades
                        ForEach(stones, id: \.blockId) { GuideStoneCard(stone: $0, grade: grade, model: model, actions: actions).id($0.blockId) }
                    }
                    .padding(.horizontal, Floating.side).padding(.top, safeTop + Floating.headerHeight + 16).padding(.bottom, bottom)
                }
            }
            // Nada se lee por detrás del reloj ni asoma por encima de la cabecera.
            Cumbre.bg.frame(height: safeTop + 6 + Floating.headerHeight / 2)
            FloatingHeader {
                FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back")) { close() }.frame(width: 44)
                Text(sectorTitle(sector)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                    .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
                if let restrictions, !sector.unknownFace { RestrictionMarkButton(items: restrictions.allInSectorNamed(sector.sector)) }
                GuideHelpButton(topicKey: "detail_blocks", plain: true).font(.system(size: 18)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 44)
            }
            .padding(.top, safeTop + 6).padding(.horizontal, Floating.side)
        }
        .ignoresSafeArea()
    }

    private func close() { withAnimation(.easeInOut(duration: 0.2)) { model.openSector = nil } }

    private var facts: some View {
        let done = Int(sector.doneCount(doneIds: model.doneIds))
        return HStack(spacing: 10) {
            MutedText(sectorSummary(sector, hours), lines: 3).frame(maxWidth: .infinity, alignment: .leading)
            if done > 0 { Text(L("fl_done_n", done)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ok) }
            FloatingHeaderIcon(icon: "map", label: L("fl_see_on_map"), action: showOnMap).frame(width: 44)
        }
        .padding(.leading, 4)
    }

    /// El mapa vuela al sector; si no tiene marca, a su primera piedra.
    private func showOnMap() {
        let zone = model.overviewBlocks.first { $0.type.uppercased() == "ZONE" && $0.name == sector.sector }?.id
        guard let target = zone ?? sector.blocks.first?.blockId else { return }
        model.openSector = nil
        actions.onShowOnMap(target)
    }

    /// Cuántas hay de cada grado; tocar uno deja solo las piedras que lo tienen.
    private var grades: some View {
        let intro = model.sectorIntros[sector.key]
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(intro?.grades ?? [], id: \.self) { g in
                    let count = intro?.chipsByGrade[g]?.count ?? 0
                    Button { grade = grade == g ? nil : g } label: {
                        HStack(spacing: 7) {
                            GradePill(grade: g)
                            Text("\(count)").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        }
                        .padding(.leading, 6).padding(.trailing, 11).padding(.vertical, 5)
                        .background(Cumbre.cardBg, in: Capsule())
                        .overlay(Capsule().strokeBorder(g == grade ? Cumbre.terra : .clear, lineWidth: 1.5)).contentShape(Capsule())
                    }
                    .buttonStyle(.plain).accessibilityLabel(L("fl_grade_count", g.uppercased(), count)).accessibilityAddTraits(g == grade ? .isSelected : [])
                }
            }
            .padding(.vertical, 2)
        }
        .scrollClipDisabled()
    }
}

/// Foto aérea del sector; tocar una ficha baja hasta esa piedra. Sin red ni copia guardada, la foto de una piedra.
private struct SectorAerial: View {
    let sector: GuideSector
    let schoolId: String
    @ObservedObject var model: SchoolBlocksExplorerModel
    let onStone: (String) -> Void

    private var stones: [Block] {
        let ids = Set(sector.blocks.map(\.blockId))
        return model.overviewBlocks.filter { ids.contains($0.id) && ($0.lat != 0 || $0.lon != 0) }
    }

    var body: some View {
        content
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .task(id: "\(sector.key)\(model.overviewLoaded)") { await model.loadSectorMap(schoolId: schoolId, sector: sector) }
    }

    @ViewBuilder private var content: some View {
        if let map = model.sectorMaps[sector.key] {
            frame.overlay {
                GeometryReader { g in
                    Image(uiImage: map).resizable().contentShape(Rectangle())
                        .onTapGesture { p in
                            if let id = stone(at: CGPoint(x: p.x / g.size.width, y: p.y / g.size.height)) { onStone(id) }
                        }
                }
            }
        } else if !model.sectorMapsTried.contains(sector.key) {
            frame.overlay { Rectangle().fill(Cumbre.paper).shimmer() }
        } else if let photo = sector.blocks.compactMap(\.photoPath).first {
            frame.overlay { PhotoFill(path: photo) }
        }
    }

    private var frame: some View { Color.clear.aspectRatio(GuideOverviewStore.sectorSize.width / GuideOverviewStore.sectorSize.height, contentMode: .fit) }

    /// La piedra más cercana al dedo (en 0–1 de la foto), si hay alguna a menos de 90 puntos de los 1100 de la imagen.
    private func stone(at p: CGPoint) -> String? {
        let size = GuideOverviewStore.sectorSize
        guard let region = GuideOverviewStore.sectorRegion(stones) else { return nil }
        // MapKit agranda la zona pedida hasta que llena la forma de la imagen.
        let shrink = cos(region.center.latitude * .pi / 180)
        let ratio = Double(size.width / size.height)
        var wide = region.span.longitudeDelta * shrink, tall = region.span.latitudeDelta
        if wide / tall < ratio { wide = tall * ratio } else { tall = wide / ratio }
        let near = stones.map { b -> (id: String, far: Double) in
            let x = 0.5 + (b.lon - region.center.longitude) * shrink / wide
            let y = 0.5 - (b.lat - region.center.latitude) / tall
            return (b.id, hypot((x - Double(p.x)) * Double(size.width), (y - Double(p.y)) * Double(size.height)))
        }.min { $0.far < $1.far }
        guard let near, near.far < 90 else { return nil }
        return near.id
    }
}
