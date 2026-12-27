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
        let areas = self.areas
        MapLibreView(
            center: school.coordinate, zoom: 15, markers: markers(areas), style: state.satellite ? .satellite : .topo,
            onZoomChange: { state.zoomChanged($0) },
            onCameraChange: { _, _ in if placing.pinned { report() } },
            onTapMarker: { tapped($0) },
            onMapTap: { at in if placing.onMap { placing.tapMap(at) } else { tappedMap(at) } },
            mapTapWins: { sector(at: $0) != nil },
            polylines: SchoolMarkers.walls(state.visible(blocks)),
            onBearingChange: { state.turned($0) },
            onPainted: { state.didPaint() },
            onReady: { state.attach($0) },
            areas: areas ?? [],
            onUserMove: { state.handled = true })
            .onChange(of: state.stoneKey(blocks), initial: true) { _, _ in state.stonesChanged(blocks, user: user, school: school.coordinate) }
            // Colocando algo, el mapa no se mueve solo: se perdería el sitio que se estaba mirando.
            .onChange(of: [placing.onMap, placing.open]) { _, now in
                if now[0] { state.handled = true }
                state.followPlacing(onMap: now[0], open: now[1], sent: !now[1] && placing.sent)
            }
            .onChange(of: placing.pinned, initial: true) { _, on in if on { findStart() } }
            .onChange(of: placing.aim, initial: true) { _, aim in
                // Lo de antes se apunta antes de moverlo.
                if aim != nil { state.followPlacing(onMap: true, open: true, sent: false) }
                if let aim { state.centerOn(aim) { placing.arrived(); report() } }
            }
            .overlay { if placing.pinned { pin } }
    }

    /// La punta marca el centro exacto: la imagen va entera por encima de él.
    private var pin: some View {
        // El lienzo es doble y la punta cae en su centro.
        Image(uiImage: MarkerRenderer.placePin(placing.pinArt)).accessibilityLabel(L("pr_pin")).allowsHitTesting(false)
    }

    private func report() { if let at = state.centerOfScreen, let zoom = state.map?.zoomLevel { placing.pointAt(at, zoom: zoom) } }

    /// Sin nada que diga el sitio, donde está la persona si anda por la escuela; si no, lo que se estaba mirando. Siempre de cerca.
    private func findStart() {
        guard placing.pinned, placing.aim == nil else { return }
        // Recién abierta la escuela, el mapa todavía no sabe a dónde mira.
        guard let look = state.look else { return DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { findStart() } }
        let from = StonePlace.shared.startingPoint(user: user.map { UserLocation(lat: $0.latitude, lon: $0.longitude) }, school: school, look: look, blocks: allBlocks)
        placing.startAt(CLLocationCoordinate2D(latitude: from.lat, longitude: from.lon))
    }

    private func tapped(_ id: String) {
        // Señalando algo, tocar una piedra es señalar ahí: abrir su ficha taparía lo que se está haciendo.
        if placing.onMap { placing.tapMarker(allBlocks.first { $0.id == id }, school: id == school.id ? school : nil); return }
        if let b = allBlocks.first(where: { $0.id == id }) { state.tap(b, blocks: allBlocks) }
    }

    /// De lejos, los sectores como zonas; nil de cerca o colocando algo, que hace falta ver cada piedra con su número.
    private var areas: [SectorArea]? {
        guard let zoom = state.areaZoom, !placing.onMap else { return nil }
        return state.areaCache.of(visible: state.visible(blocks), all: blocks, zoom: zoom, school: GeoPoint(lat: school.lat, lon: school.lon), whole: state.whole)
    }

    /// El nombre o la zona de un sector lo abren como su pin.
    private func tappedMap(_ at: CLLocationCoordinate2D) {
        if state.pointed != nil { state.pointed = nil }
        if let sector = sector(at: at) { state.tap(sector, blocks: allBlocks) }
    }

    /// El sector cuyo nombre o zona está en ese punto, si se ven las zonas.
    private func sector(at: CLLocationCoordinate2D) -> Block? {
        guard let areas, let zoom = state.map?.zoomLevel,
              let id = SectorAreas.shared.hit(areas: areas, visible: state.visible(blocks), at: GeoPoint(lat: at.latitude, lon: at.longitude), zoom: zoom)
        else { return nil }
        return allBlocks.first { $0.id == id }
    }

    private func markers(_ areas: [SectorArea]?) -> [CumbreMarker] {
        var list = SchoolMarkers.of(school: school, visible: state.visible(blocks), all: allBlocks,
                                    collapsed: state.collapsedSectors, sectorNames: state.showsSectorNames, movingId: placing.movingId(school: school.id))
        if let areas {
            let shown = Set(areas.filter { !$0.needsPin }.map(\.id))
            list = list.filter { !shown.contains($0.id) }.map { var m = $0; m.small = m.kind == .block; m.showName = false; return m }
        }
        if let user { list.append(SchoolMarkers.user(user, heading: heading)) }
        return list
    }
}

/// Los marcadores de una escuela. También los usa el mapa de trazar un muro.
enum SchoolMarkers {
    static func of(school: School, visible: [Block], all: [Block], collapsed: Set<String> = [], sectorNames: Bool = false,
                   movingId: String? = nil) -> [CumbreMarker] {
        // Con todas, también las filtradas: si no, al filtrar cambiarían de sitio.
        let spread = StonePlace.shared.spread(blocks: all)
        let schoolColor = UIColor(red: 0.11, green: 0.11, blue: 0.10, alpha: 1)
        let list = [CumbreMarker(id: school.id, coordinate: school.coordinate, title: school.name, kind: .school,
                                 color: movingId == school.id ? schoolColor.withAlphaComponent(0.35) : schoolColor)]
            + visible.map { marker($0, at: spread[$0.id], all: all, collapsed: collapsed, sectorNames: sectorNames, moving: movingId == $0.id) }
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

    /// `at` = dónde se pinta si en su punto la taparía otra.
    private static func marker(_ b: Block, at: GeoPoint?, all: [Block], collapsed: Set<String>, sectorNames: Bool, moving: Bool) -> CumbreMarker {
        let isSector = b.type.uppercased() == "ZONE"
        let hidden = isSector && collapsed.contains(b.id) ? all.filter { $0.sectorBlockId == b.id }.count : 0
        let color = blockTypeColor(b.type)
        return CumbreMarker(id: b.id, coordinate: at.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) } ?? b.coordinate, title: b.name.isEmpty ? L("fl_unnamed") : b.name,
                            kind: markerKindFor(b.type), color: moving ? color.withAlphaComponent(0.35) : color,
                            name: isSector ? SectorLabel.shared.of(name: b.name, hidden: Int32(hidden)) : b.name,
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
