import SwiftUI
import CoreLocation
import Shared

/// El mapa de la escuela, sin nada encima. Gemelo de `SchoolMapCanvas.kt`.
struct SchoolMapCanvas: View {
    let school: School
    /// Las que pasan los filtros.
    let blocks: [Block]
    @ObservedObject var state: SchoolMapState
    @ObservedObject var placing: SchoolPlacing
    let user: CLLocationCoordinate2D?
    let heading: Int?
    /// Todas: tocar un sector enseña también las que el filtro ha quitado de la vista.
    let allBlocks: [Block]

    var body: some View {
        MapLibreView(
            center: school.coordinate, zoom: 15, markers: markers, style: state.satellite ? .satellite : .topo,
            onZoomChange: { state.zoomChanged($0) },
            onTapMarker: { tapped($0) },
            onMapTap: { at in if placing.onMap { placing.tapMap(at) } else if state.pointed != nil { state.pointed = nil } },
            polylines: SchoolMarkers.walls(state.visible(blocks)),
            onBearingChange: { state.turned($0) },
            onPainted: { state.didPaint() },
            onReady: { state.attach($0) },
            onUserMove: { state.handled = true })
            .onChange(of: state.stoneKey(blocks), initial: true) { _, _ in state.stonesChanged(blocks, user: user, school: school.coordinate) }
            // Colocando algo, el mapa no se mueve solo: se perdería el sitio que se estaba mirando.
            .onChange(of: placing.onMap) { _, on in if on { state.handled = true } }
            // Puede caer fuera de la vista, y entonces no hay nada que juzgar.
            .onChange(of: placing.photoPlace?.latitude) { _, _ in if let at = placing.photoPlace { state.flyTo(at, zoom: 17.5) } }
    }

    private func tapped(_ id: String) {
        // Señalando algo, tocar una piedra es señalar ahí: abrir su ficha taparía lo que se está haciendo.
        if placing.onMap { placing.tapMarker(allBlocks.first { $0.id == id }, school: id == school.id ? school : nil); return }
        if let b = allBlocks.first(where: { $0.id == id }) { state.tap(b, blocks: allBlocks) }
    }

    private var markers: [CumbreMarker] {
        var list = SchoolMarkers.of(school: school, visible: state.visible(blocks), all: allBlocks,
                                    collapsed: state.collapsedSectors, sectorNames: state.showsSectorNames, movingId: placing.movingId)
        if let user { list.append(SchoolMarkers.user(user, heading: heading)) }
        if let at = placing.pin { list.append(CumbreMarker(id: "__NEW__", coordinate: at, title: L("pr_the_school"), kind: .pin)) }
        return list
    }
}

/// Los marcadores de una escuela. También los usa el mapa de trazar un muro.
enum SchoolMarkers {
    static func of(school: School, visible: [Block], all: [Block], collapsed: Set<String> = [], sectorNames: Bool = false,
                   movingId: String? = nil) -> [CumbreMarker] {
        let schoolColor = UIColor(red: 0.11, green: 0.11, blue: 0.10, alpha: 1)
        let list = [CumbreMarker(id: school.id, coordinate: school.coordinate, title: school.name, kind: .school,
                                 color: movingId == school.id ? schoolColor.withAlphaComponent(0.35) : schoolColor)]
            + visible.map { marker($0, all: all, collapsed: collapsed, sectorNames: sectorNames, moving: movingId == $0.id) }
        // Las piedras, debajo: si no, taparían parkings, sectores y la escuela.
        return list.sorted { rank($0.kind) < rank($1.kind) }
    }

    static func user(_ at: CLLocationCoordinate2D, heading: Int?) -> CumbreMarker {
        CumbreMarker(id: "__USER__", coordinate: at, title: "", kind: .user, score: heading)
    }

    static func walls(_ visible: [Block]) -> [CumbrePolyline] {
        visible.compactMap { b in
            guard b.isStone, b.geometry.uppercased() == "LINE" else { return nil }
            let points = parseWallPath(b.path)
            return points.count < 2 ? nil : CumbrePolyline(id: "wall-\(b.id)", coordinates: points, color: blockTypeColor("BLOCK"), width: 5)
        }
    }

    private static func marker(_ b: Block, all: [Block], collapsed: Set<String>, sectorNames: Bool, moving: Bool) -> CumbreMarker {
        let isSector = b.type.uppercased() == "ZONE"
        let hidden = isSector && collapsed.contains(b.id) ? all.filter { $0.sectorBlockId == b.id }.count : 0
        let color = blockTypeColor(b.type)
        return CumbreMarker(id: b.id, coordinate: b.coordinate, title: b.name.isEmpty ? L("fl_unnamed") : b.name,
                            kind: markerKindFor(b.type), color: moving ? color.withAlphaComponent(0.35) : color,
                            name: hidden > 0 ? "\(b.name) (+\(hidden))" : b.name,
                            showName: isSector && !b.name.isEmpty && sectorNames,
                            discipline: b.isStone ? b.discipline : nil)
    }

    private static func rank(_ kind: MarkerKind) -> Int {
        switch kind { case .block: return 0; case .parking: return 1; case .zone: return 2; case .school: return 3; default: return 4 }
    }
}

extension School {
    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: lat, longitude: lon) }
}

extension SchoolMapState {
    /// Cambia cuando cambian las piedras que se ven por un filtro, no al recoger un sector.
    func stoneKey(_ blocks: [Block]) -> String { blocks.filter(\.isStone).map(\.id).joined(separator: ",") }
}
