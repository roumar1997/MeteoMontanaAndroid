import SwiftUI
import CoreLocation
import MapLibre
import Shared

/// El mapa de una escuela: qué se ve, dónde mira y qué hay elegido. Lo que flota encima (chips, sectores, botones) le
/// pide cosas a este objeto y no sabe nada de MapLibre. Gemelo de `SchoolMapState.kt`.
@MainActor
final class SchoolMapState: ObservableObject {
    @Published var satellite = true
    /// Capas apagadas: PARKING, BLOCK o ZONE.
    @Published var hiddenTypes: Set<String> = []
    /// Sectores con sus piedras recogidas.
    @Published var collapsedSectors: Set<String> = []
    /// Chip encendido: a dónde se ha ido.
    @Published var litPlace: String?
    /// Piedra señalada desde la guía («Ver en el mapa»).
    @Published var pointed: Block?
    /// Abre la ficha de lo que se ha tocado.
    var onOpen: ((Block) -> Void)?
    /// Para enseñar el nombre de los sectores al acercarse.
    @Published private(set) var showsSectorNames = false
    /// El zoom con el que se pintan los sectores como zonas; nil de cerca, cuando cada uno tiene su pin.
    @Published private(set) var areaZoom: Double?
    /// El mapa se ha acercado o movido: se ofrece volver a la escuela entera.
    @Published private(set) var away = false
    @Published private(set) var bearing: Double = 0
    @Published private(set) var painted = false

    /// Alguien ha movido el mapa, ido a un sitio o plegado la tarjeta: el encuadre ya es suyo.
    var handled = false
    private(set) weak var map: MLNMapView?
    private let placingCamera = PlacingCamera()
    let areaCache = SectorAreasCache()
    private(set) var insets = MapInsets(top: 0, bottom: 0)
    /// Con una propuesta en marcha, el mapa no se encuadra solo: se perdería el sitio que se está señalando.
    private var proposing = false
    /// El último sitio pedido mientras el mapa no estaba listo.
    private var waitingAim: SchoolPlacing.Aim?
    private var framed = false
    /// Dónde quedó el mapa al encuadrar la escuela.
    @Published private(set) var whole: WholeFrame?
    private var framedStones: GeoBounds?
    /// Dónde quedó el mapa al ir al último sitio, y si desde entonces lo ha movido alguien.
    private var landed: CameraSpot?
    private var byHand = false

    private static let sectorZoom = 16.5
    private static let stoneZoom = 17.0
    private static let nearParkingKm = 0.8
    private static let includeUserKm = 1.0

    // MARK: - Qué se ve

    func toggleLayer(_ type: String) { hiddenTypes.formSymmetricDifference([type]) }

    func toggleSectorStones(_ id: String) { collapsedSectors.formSymmetricDifference([id]) }

    /// Las piedras y sitios que tocan ahora, sin las capas apagadas ni los sectores recogidos.
    func visible(_ blocks: [Block]) -> [Block] {
        blocks.filter { b in
            !hiddenTypes.contains(b.type.uppercased())
                && !(b.isStone && b.sectorBlockId.map { collapsedSectors.contains($0) } == true)
        }
    }

    // MARK: - Cámara

    func attach(_ map: MLNMapView) {
        self.map = map
        placeCompass()
    }

    func zoomChanged(_ zoom: Double) {
        let names = zoom >= SectorLabel.shared.MIN_ZOOM
        if names != showsSectorNames { showsSectorNames = names }
        let far = SectorAreas.shared.isFar(zoom: zoom) ? SectorAreas.shared.step(zoom: zoom) : nil
        if far != areaZoom { areaZoom = far }
        moved()
    }

    private func moved() {
        guard let now = look else { return }
        let next = WholeView.shared.isAway(whole: whole?.camera, now: now)
        if next != away { away = next }
        if byHand, litPlace != nil, WholeView.shared.hasLeft(landed: landed, now: now) { litPlace = nil }
    }

    func movedByHand() {
        handled = true
        byHand = true
    }

    /// Tocar otra vez el sitio marcado lo desmarca y vuelve a la escuela entera, como al entrar. false = no era el marcado.
    func letGo(_ place: Block, blocks: [Block], school: CLLocationCoordinate2D) -> Bool {
        guard litPlace == place.id else { return false }
        frameSchool(blocks, school: school)
        return true
    }

    func turned(_ degrees: Double) { if abs(degrees - bearing) > 0.5 { bearing = degrees } }

    func didPaint() { if !painted { painted = true } }

    /// Lo que tapan arriba y abajo las piezas flotantes. Hasta que alguien toca algo el mapa se reajusta (el tiempo llega
    /// después y la tarjeta crece); luego, nunca más solo.
    func cover(_ next: MapInsets, blocks: [Block], user: CLLocationCoordinate2D?, school: CLLocationCoordinate2D) {
        insets = next
        placeCompass()
        guard next.top > 0, !(framed && handled) else { return }
        frame(blocks, user: user, school: school, animated: false)
    }

    /// Las piedras llegan después que el mapa, y cambian con los filtros. Si no queda ninguna, no se mueve.
    func stonesChanged(_ blocks: [Block], user: CLLocationCoordinate2D?, school: CLLocationCoordinate2D) {
        let now = MapGeometry.shared.boundsForVisibleBlocks(blocks: blocks, dimmedIds: [])
        guard now != framedStones else { return }
        let first = framedStones == nil
        framedStones = now
        guard framed, now != nil, !proposing else { return }
        if first { if litPlace == nil { frame(blocks, user: user, school: school, animated: false) } }
        else { frame(blocks, user: nil, school: school, animated: true) }
    }

    /// Vuelve a la escuela entera.
    func frameSchool(_ blocks: [Block], school: CLLocationCoordinate2D) {
        litPlace = nil
        frame(blocks, user: nil, school: school, animated: true)
    }

    /// Solo las piedras; sin ninguna, todo lo que haya. Quien mira entra si ya está al lado.
    private func frame(_ blocks: [Block], user: CLLocationCoordinate2D?, school: CLLocationCoordinate2D, animated: Bool) {
        guard let map, map.bounds.height > 1 else {
            // Sin tamaño, MapLibre encuadra el mundo entero: se repite cuando lo tenga.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in
                guard let self, self.map != nil, !(self.framed && self.handled) else { return }
                self.frame(blocks, user: user, school: school, animated: animated)
            }
            return
        }
        framed = true
        var points: [CLLocationCoordinate2D]
        if let b = MapGeometry.shared.boundsForVisibleBlocks(blocks: blocks, dimmedIds: []) {
            points = [.init(latitude: b.south, longitude: b.west), .init(latitude: b.north, longitude: b.east)]
        } else {
            points = blocks.map(\.coordinate) + [school]
        }
        if let user {
            let lat = points.map(\.latitude).reduce(0, +) / Double(points.count)
            let lon = points.map(\.longitude).reduce(0, +) / Double(points.count)
            if Geo.shared.haversineKm(lat1: user.latitude, lon1: user.longitude, lat2: lat, lon2: lon) <= Self.includeUserKm { points.append(user) }
        }
        let lats = points.map(\.latitude), lons = points.map(\.longitude)
        let sw = CLLocationCoordinate2D(latitude: lats.min()!, longitude: lons.min()!)
        let ne = CLLocationCoordinate2D(latitude: lats.max()!, longitude: lons.max()!)
        let room = map.bounds.height - insets.top - insets.bottom
        let top = insets.top + 44, bottom = insets.bottom + 40
        let free = room > 120 ? (top: top, bottom: bottom) : (top: 60, bottom: 60)
        // La cámara se calcula aquí: `setVisibleCoordinateBounds` no hace nada si solo ha cambiado lo que tapan los bordes.
        let space = MapFrameRoom(width: map.bounds.width, height: map.bounds.height, top: free.top, bottom: free.bottom, side: 40,
                                 right: MapFrameRoom.companion.BESIDE_CONTROLS)
        // Un solo punto no define ningún marco.
        guard ne.latitude - sw.latitude > 0.00002 || ne.longitude - sw.longitude > 0.00002 else {
            whole = center(sw, zoom: Self.sectorZoom, animated: animated).map { WholeFrame(camera: $0, free: space) }
            if !animated { moved() }
            return
        }
        let bounds = GeoBounds(south: sw.latitude, west: sw.longitude, north: ne.latitude, east: ne.longitude)
        guard let camera = MapGeometry.shared.cameraToFit(bounds: bounds, room: space) else { return }
        // Antes de mover: el mapa avisa mientras se mueve, y comparado con el encuadre viejo parecía que se había ido.
        whole = WholeFrame(camera: CameraSpot(lat: camera.center.lat, lon: camera.center.lon, zoom: camera.zoom, bearing: 0), free: space)
        map.setCenter(.init(latitude: camera.center.lat, longitude: camera.center.lon), zoomLevel: camera.zoom, direction: 0, animated: animated)
        if !animated { moved() }
    }

    func flyTo(_ at: CLLocationCoordinate2D, zoom: Double) {
        handled = true
        framed = true
        byHand = false
        landed = center(at, zoom: zoom, animated: true)
    }

    /// Colocando, el sitio es el centro exacto de la pantalla: ahí está la punta.
    func centerOn(_ aim: SchoolPlacing.Aim, done: @escaping () -> Void) {
        handled = true
        framed = true
        waitingAim = aim
        guard let map, map.bounds.height > 1 else {
            // Recién abierta la escuela: se va en cuanto se pueda, salvo que ya se haya pedido otro sitio.
            return DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in
                if let self, self.waitingAim == aim { self.centerOn(aim, done: done) }
            }
        }
        map.setCenter(aim.at, zoomLevel: aim.zoom ?? map.zoomLevel, direction: map.direction, animated: true) { DispatchQueue.main.async(execute: done) }
    }

    /// Al dejar de colocar sin enviar, el mapa vuelve a donde estaba: donde se buscaba sitio puede no haber nada (`PlacingCamera.kt`).
    func followPlacing(onMap: Bool, open: Bool, sent: Bool) {
        proposing = open
        if !open { waitingAim = nil }
        guard let map, let now = look, let back = placingCamera.update(onMap: onMap, open: open, sent: sent, now: now) else { return }
        map.setCenter(CLLocationCoordinate2D(latitude: back.lat, longitude: back.lon), zoomLevel: back.zoom, direction: back.bearing, animated: true)
    }

    /// Dónde mira el mapa; nil mientras no tenga tamaño.
    var look: CameraSpot? {
        guard let map, map.bounds.height > 1 else { return nil }
        return CameraSpot(lat: map.centerCoordinate.latitude, lon: map.centerCoordinate.longitude, zoom: map.zoomLevel, bearing: map.direction)
    }

    var centerOfScreen: CLLocationCoordinate2D? {
        guard let map, map.bounds.height > 1 else { return nil }
        return map.convert(CGPoint(x: map.bounds.midX, y: map.bounds.midY), toCoordinateFrom: map)
    }

    /// El punto queda en medio de lo que se ve, no de la pantalla: abajo tapa la tarjeta y arriba los chips.
    @discardableResult
    private func center(_ at: CLLocationCoordinate2D, zoom: Double, animated: Bool) -> CameraSpot? {
        guard let map else { return nil }
        let c = MapGeometry.shared.centerForVisibleArea(target: GeoPoint(lat: at.latitude, lon: at.longitude), zoom: zoom,
                                                        bearingDeg: map.direction, shiftDp: Double(insets.bottom - insets.top) / 2)
        map.setCenter(CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon), zoomLevel: zoom, direction: map.direction, animated: animated)
        return CameraSpot(lat: c.lat, lon: c.lon, zoom: zoom, bearing: map.direction)
    }

    /// Nunca aleja: si ya se está más cerca, solo centra.
    private func approach(_ at: CLLocationCoordinate2D, minZoom: Double) { flyTo(at, zoom: max(map?.zoomLevel ?? 0, minZoom)) }

    private func placeCompass() {
        guard let map else { return }
        map.compassViewMargins = CGPoint(x: 12, y: max(8, insets.top + 8 - map.safeAreaInsets.top))
    }

    // MARK: - Ir a un sitio

    /// Va a un sector, un parking o una piedra, enseñando las piedras de alrededor aunque estuvieran recogidas.
    func goTo(_ target: Block, blocks: [Block]) {
        litPlace = target.id
        switch target.type.uppercased() {
        case "PARKING":
            let near = MapGeometry.shared.blocksWithinKm(blocks: blocks, lat: target.lat, lon: target.lon, km: Self.nearParkingKm, excludeId: target.id)
            collapsedSectors.subtract(near.filter { $0.type.uppercased() == "ZONE" }.map(\.id))
            collapsedSectors.subtract(near.compactMap(\.sectorBlockId))
            flyTo(target.coordinate, zoom: near.isEmpty ? 14.3 : 14.6)
        case "ZONE":
            collapsedSectors.remove(target.id)
            let points = ([target] + blocks.filter { $0.sectorBlockId == target.id }).map { GeoPoint(lat: $0.lat, lon: $0.lon) }
            guard let c = MapGeometry.shared.centroid(points: points) else { return }
            approach(.init(latitude: c.lat, longitude: c.lon), minZoom: Self.sectorZoom)
        default:
            if let sector = target.sectorBlockId { collapsedSectors.remove(sector) }
            approach(target.coordinate, minZoom: Self.stoneZoom)
        }
    }

    /// Toque en un marcador: se va allí y se abre su ficha.
    func tap(_ target: Block, blocks: [Block]) {
        goTo(target, blocks: blocks)
        pointed = nil
        onOpen?(target)
    }

    /// «Ver en el mapa»: la señala sin abrir nada.
    func point(at stone: Block, blocks: [Block]) {
        goTo(stone, blocks: blocks)
        pointed = stone
    }
}

extension Block {
    /// Dónde va su marcador: en un muro, el medio de la línea y no la esquina donde se empezó.
    var coordinate: CLLocationCoordinate2D {
        if geometry.uppercased() == "LINE", let mid = MapGeometry.shared.wallMidpoint(path: path) {
            return CLLocationCoordinate2D(latitude: mid.lat, longitude: mid.lon)
        }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }
}
