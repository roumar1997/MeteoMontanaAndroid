import SwiftUI
import MapLibre
import CoreLocation
import Shared

// Mapa de puntos de toda la app (escuelas, vías, rocódromos y quedadas): siempre abierto y detrás de las tarjetas.
// Los puntos son una capa nativa: al mover o hacer zoom no se rehace nada, y cambiar de selección solo actualiza la
// fuente. No sabe qué representa cada punto. Gemelo de `core/map/.../pinmap`.

/// Un punto del mapa. El dibujo va por clave: puntos con la misma `image` comparten bitmap, que se crea al pintarlo.
struct MapPin: Equatable, Identifiable {
    let id: String
    let lat: Double
    let lon: Double
    let image: String
    /// El mismo dibujo con el nombre debajo, para cuando el mapa está cerca.
    var labelled: String?
    /// Pegado al suelo, cuando se distinguen las piedras. Vacío = no se pinta.
    var close: String?
    /// A mayor número, más arriba se pinta.
    var order = 0
}

/// Lo que tapan las barras y las tarjetas: se encuadra en lo que queda libre. `breath` = aire de más por arriba y abajo.
struct PinMapPadding: Equatable {
    var top: CGFloat = 0
    var bottom: CGFloat = 0
    /// Los lados cuando el mapa lleva su columna de botones: ningún punto encuadrado queda debajo.
    static let besideButtons: CGFloat = 72
    var sides: CGFloat = 28
    var breath: CGFloat = 6
    var edges: UIEdgeInsets { UIEdgeInsets(top: top + breath, left: sides, bottom: bottom + breath, right: sides) }
}

/// Imagen estirada sobre un trozo de mapa (la lluvia del radar).
struct MapRaster: Equatable {
    let bounds: RadarOverlayBounds
    let image: UIImage?
    var opacity: Double = 1
    static func == (a: MapRaster, b: MapRaster) -> Bool { a.image === b.image && a.opacity == b.opacity }
}

/// Estado que sobrevive a que el mapa se vuelva a crear, y mandos para moverlo desde fuera.
@MainActor
final class PinMapState: ObservableObject {
    static let startZoom = 5.0
    static let clusterPrefix = "cluster:"
    /// Satélite por defecto en todos los mapas.
    @Published var satellite = true
    /// Puntos que quedan debajo de la lista con la cámara parada.
    @Published fileprivate(set) var hiddenBelow = 0
    /// Zoom con la cámara parada: quien junta puntos según la distancia los rehace al cambiar.
    @Published fileprivate(set) var zoom = PinMapState.startZoom
    fileprivate var savedCenter: CLLocationCoordinate2D?
    /// Lo último que se encuadró: no se repite hasta que cambie.
    fileprivate var fittedKey: String?
    fileprivate weak var map: MLNMapView?
    fileprivate var padding = PinMapPadding()
    /// Lo encuadrado, mientras nadie mueva el mapa con el dedo: si cambia la parte libre, se encuadra otra vez.
    fileprivate var holding: GeoFrame?
    /// Lo último que la pantalla ha pedido encuadrar, se haya movido o no el mapa después.
    fileprivate var asked: GeoFrame?
    /// Lo que hay en medio de la parte libre. Al cambiar esta se recoloca desde aquí y no desde la cámara: leerla a mitad de
    /// un viaje sumaba error cada vez, y el mapa de Quedadas acababa en el mar (Álvaro, 2026-12-25).
    fileprivate var aim: (at: CLLocationCoordinate2D, zoom: Double)?

    /// Lo que pide la pantalla. Si es lo que se está viendo y cambia (otro sitio libre), se encuadra ya lo nuevo.
    fileprivate func ask(_ frame: GeoFrame) {
        if let holding, let asked, holding == asked { self.holding = frame }
        asked = frame
    }

    var center: CLLocationCoordinate2D? { map?.centerCoordinate }

    /// Lleva el punto al centro de la parte libre, sin alejar.
    func flyTo(lat: Double, lon: Double, minZoom: Double = 0) {
        guard let map else { return }
        look(at: CLLocationCoordinate2D(latitude: lat, longitude: lon), zoom: max(map.zoomLevel, minZoom))
    }

    /// Lo que se veía antes de tocar un punto; nil = no se ha ido a ninguno, o ya lo ha movido alguien.
    fileprivate var before: (held: GeoFrame?, at: CLLocationCoordinate2D, zoom: Double)?

    /// Se ha tocado un punto: se va a él, y al cerrar su ficha se vuelve (`leave`).
    func visit(lat: Double, lon: Double) {
        if before == nil, let now = aim ?? middle() { before = (holding, now.at, now.zoom) }
        flyTo(lat: lat, lon: lon)
    }

    /// Se ha cerrado la ficha: el mapa vuelve a donde estaba, para que no queden puntos debajo de la lista.
    func leave() {
        guard let back = before else { return }
        before = nil
        if let held = back.held { fit(held) } else { look(at: back.at, zoom: back.zoom) }
    }

    /// Volver a tocar la pestaña: el mapa vuelve a lo que enseña la pantalla, por lejos que se haya ido (Álvaro, 2026-12-25).
    func home() { if let asked { fit(asked) } }

    /// Dónde estoy, con sitio alrededor: ni más cerca que ver los pueblos de al lado ni más lejos que la comarca.
    func around(lat: Double, lon: Double) {
        let usual = asked.flatMap { zoomFor($0) } ?? Self.aroundZoom.upperBound
        look(at: .init(latitude: lat, longitude: lon), zoom: min(max(usual, Self.aroundZoom.lowerBound), Self.aroundZoom.upperBound))
    }
    private static let aroundZoom = 7.5...9.0

    func zoomIn(at: CLLocationCoordinate2D, by: Double = 2) { if let map { look(at: at, zoom: map.zoomLevel + by) } }

    /// Los botones + y −: acerca o aleja sin mover lo que está en medio.
    func zoomBy(_ delta: Double) {
        guard let map, let now = aim ?? middle() else { return }
        look(at: now.at, zoom: min(map.maximumZoomLevel, max(map.minimumZoomLevel, now.zoom + delta)))
    }

    private func look(at: CLLocationCoordinate2D, zoom: Double) {
        holding = nil
        aim = (at, zoom)
        recenter()
    }

    fileprivate func recenter() {
        guard let map, let aim else { return }
        map.setCenter(MapLibreView.shifted(aim.at, byPoints: (padding.top - padding.bottom) / 2, atZoom: aim.zoom), zoomLevel: aim.zoom, animated: true)
    }

    /// Lo que se ve ahora en medio de la parte libre, con la cámara parada.
    fileprivate func middle() -> (at: CLLocationCoordinate2D, zoom: Double)? {
        guard let map, map.bounds.height > 1 else { return nil }
        let point = CGPoint(x: map.bounds.midX, y: (padding.top + map.bounds.height - padding.bottom) / 2)
        return (map.convert(point, toCoordinateFrom: map), map.zoomLevel)
    }

    /// A qué zoom quedaría encuadrado `frame` en la parte libre; nil si el mapa aún no tiene tamaño.
    func zoomFor(_ frame: GeoFrame) -> Double? {
        guard let map, map.bounds.height > padding.top + padding.bottom + 40, map.bounds.width > 80 else { return nil }
        return camera(for: frame, in: map)?.zoom
    }

    /// La cámara se calcula aquí: `setVisibleCoordinateBounds` no hace nada si solo ha cambiado lo que tapan los bordes.
    private func camera(for frame: GeoFrame, in map: MLNMapView) -> GeoCamera? {
        let room = MapFrameRoom(width: map.bounds.width, height: map.bounds.height, top: padding.edges.top, bottom: padding.edges.bottom, side: padding.sides)
        return MapGeometry.shared.cameraToFit(bounds: GeoBounds(south: frame.south, west: frame.west, north: frame.north, east: frame.east), room: room)
    }

    /// Encuadra `frame` dentro de la parte libre. false = el mapa aún no tiene tamaño.
    @discardableResult
    func fit(_ frame: GeoFrame, animated: Bool = true) -> Bool {
        guard let map, map.bounds.height > padding.top + padding.bottom + 40, map.bounds.width > 80 else { return false }
        if let camera = camera(for: frame, in: map) {
            map.setCenter(.init(latitude: camera.center.lat, longitude: camera.center.lon), zoomLevel: camera.zoom, animated: animated)
            aim = (.init(latitude: (frame.south + frame.north) / 2, longitude: camera.center.lon), camera.zoom)
        } else { flyTo(lat: frame.south, lon: frame.west, minZoom: 9) }
        holding = frame
        before = nil
        return true
    }
}

struct PinMap: View {
    let pins: [MapPin]
    /// Quien sabe dibujar cada clave. Las agrupaciones piden «cluster:12».
    let paint: (String) -> UIImage?
    @ObservedObject var state: PinMapState
    var user: CLLocationCoordinate2D?
    /// Qué encuadrar; se repite solo cuando cambia `frameKey`.
    var frame: GeoFrame?
    var frameKey = ""
    var padding = PinMapPadding()
    var clustered = false
    var raster: MapRaster?
    /// Los nombres de los pueblos encima del satélite.
    var names = false
    let onSelect: (String) -> Void
    var onTapEmpty: () -> Void = {}
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        PinMapCore(pins: pins, paint: paint, state: state, user: user, frame: frame, frameKey: frameKey, padding: padding,
                   clustered: clustered, raster: raster, style: state.satellite ? (names ? .satelliteNames : .satellite) : (dark ? .darkPaper : .osmPaper),
                   onSelect: onSelect, onTapEmpty: onTapEmpty)
            .overlay(alignment: .bottomLeading) {
                // El crédito que piden el mapa y las fotos de satélite, siempre dentro de la parte libre.
                Text(state.satellite ? "MapLibre · Esri" : "MapLibre · © OpenStreetMap").font(.system(size: 10))
                    .foregroundStyle(state.satellite || dark ? Color.white : Color(uiColor: UIColor(rgb: 0x5A574F)))
                    .shadow(color: state.satellite ? .black.opacity(0.7) : .clear, radius: 2)
                    .padding(.leading, 8).padding(.bottom, max(2, padding.bottom - 14)).allowsHitTesting(false)
            }
    }
}

private struct PinMapCore: UIViewRepresentable {
    let pins: [MapPin]
    let paint: (String) -> UIImage?
    let state: PinMapState
    let user: CLLocationCoordinate2D?
    let frame: GeoFrame?
    let frameKey: String
    let padding: PinMapPadding
    let clustered: Bool
    let raster: MapRaster?
    let style: MapStyleKind
    let onSelect: (String) -> Void
    let onTapEmpty: () -> Void

    func makeCoordinator() -> PinMapCoordinator { PinMapCoordinator(state: state) }

    func makeUIView(context: Context) -> MLNMapView {
        let map = MLNMapView(frame: CGRect(x: 0, y: 0, width: 390, height: 844), styleURL: style.styleURL())
        map.delegate = context.coordinator
        map.allowsTilting = false
        map.allowsRotating = false
        map.compassView.compassVisibility = .hidden
        map.logoView.isHidden = true
        map.attributionButton.isHidden = true
        // Lo que tapan las barras lo descuenta `padding`; si MapLibre lo descontara también, se movería solo.
        map.automaticallyAdjustsContentInset = false
        map.setCenter(state.savedCenter ?? CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7), zoomLevel: state.zoom, animated: false)
        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(PinMapCoordinator.tapped(_:)))
        for other in map.gestureRecognizers ?? [] {
            if let double = other as? UITapGestureRecognizer, double.numberOfTapsRequired == 2 { tap.require(toFail: double) }
        }
        map.addGestureRecognizer(tap)
        context.coordinator.attach(map, style: style, clustered: clustered)
        return map
    }

    func updateUIView(_ map: MLNMapView, context: Context) {
        let c = context.coordinator
        c.paint = paint
        c.onSelect = onSelect
        c.onTapEmpty = onTapEmpty
        c.show(style: style, clustered: clustered)
        c.show(pins: pins, user: user, raster: raster)
        if let frame { state.ask(frame) }
        c.show(padding: padding)
        c.show(frame: frame, key: frameKey)
    }

    static func dismantleUIView(_ map: MLNMapView, coordinator: PinMapCoordinator) { map.delegate = nil }
}

@MainActor
final class PinMapCoordinator: NSObject, MLNMapViewDelegate {
    private static let pinsId = "pins", pinsLayer = "pins-layer", userId = "me", userLayer = "me-layer", rasterId = "raster"
    /// Zoom a partir del cual los puntos enseñan su nombre, y en el que ya se distinguen las piedras de una escuela.
    private static let labelZoom = 8.5, closeZoom = 13.0
    /// Media anchura del dedo: se busca el punto más cercano dentro de ese cuadrado.
    private static let touch: CGFloat = 20

    var paint: (String) -> UIImage? = { _ in nil }
    var onSelect: (String) -> Void = { _ in }
    var onTapEmpty: () -> Void = {}
    private let state: PinMapState
    private weak var map: MLNMapView?
    private var styleKind: MapStyleKind = .satellite
    private var clustered = false
    private var pins: [MapPin] = []
    private var user: CLLocationCoordinate2D?
    private var raster: MapRaster?
    private var pending: (frame: GeoFrame, key: String)?
    /// Lo está moviendo un dedo: al parar, lo que quede en medio es lo nuevo.
    private var byHand = false

    init(state: PinMapState) { self.state = state }

    func attach(_ map: MLNMapView, style: MapStyleKind, clustered: Bool) {
        self.map = map
        state.map = map
        styleKind = style
        self.clustered = clustered
    }

    // MARK: Lo que llega de la pantalla

    func show(style: MapStyleKind, clustered: Bool) {
        guard let map, style != styleKind || clustered != self.clustered else { return }
        styleKind = style
        self.clustered = clustered
        // Al acabar de cargar el estilo se vuelven a poner las capas (`didFinishLoading`).
        if map.styleURL == style.styleURL() { map.reloadStyle(nil) } else { map.styleURL = style.styleURL() }
    }

    func show(pins: [MapPin], user: CLLocationCoordinate2D?, raster: MapRaster?) {
        if pins != self.pins { self.pins = pins; updatePins(); countHidden() }
        if user?.latitude != self.user?.latitude || user?.longitude != self.user?.longitude { self.user = user; updateUser() }
        if raster != self.raster { self.raster = raster; updateRaster() }
    }

    func show(padding: PinMapPadding) {
        guard state.padding != padding else { return }
        state.padding = padding
        // Encuadrado y sin tocar: se encuadra de nuevo. Desplazar cortaría a medias el viaje hacia el sitio recién elegido.
        if let frame = state.holding, state.fit(frame) { return }
        // La parte libre cambia (pantalla completa, días desplegados): lo que estaba centrado sigue centrado.
        guard state.fittedKey != nil else { return }
        state.recenter()
        countHidden()
    }

    func show(frame: GeoFrame?, key: String) {
        guard let frame, state.fittedKey != key else { return }
        pending = (frame, key)
        fitPending()
    }

    private func fitPending() {
        guard let (frame, key) = pending else { return }
        let first = state.fittedKey == nil
        if state.fit(frame, animated: !first) {
            state.fittedKey = key
            pending = nil
        } else {
            // El mapa aún no tiene tamaño.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in self?.fitPending() }
        }
    }

    // MARK: Capas

    func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
        style.setImage(PinImages.userDot(), forName: Self.userId)
        let me = MLNShapeSource(identifier: Self.userId, shape: nil, options: nil)
        style.addSource(me)
        let dot = MLNSymbolStyleLayer(identifier: Self.userLayer, source: me)
        dot.iconImageName = NSExpression(forConstantValue: Self.userId)
        dot.iconAllowsOverlap = NSExpression(forConstantValue: true)
        dot.iconIgnoresPlacement = NSExpression(forConstantValue: true)
        style.addLayer(dot)

        let options: [MLNShapeSourceOption: Any] = clustered ? [.clustered: true, .clusterRadius: 34, .maximumZoomLevelForClustering: 12] : [:]
        let source = MLNShapeSource(identifier: Self.pinsId, shape: nil, options: options)
        style.addSource(source)
        let layer = MLNSymbolStyleLayer(identifier: Self.pinsLayer, source: source)
        layer.iconImageName = NSExpression(mglJSONObject: imageExpression())
        layer.iconAllowsOverlap = NSExpression(forConstantValue: true)
        layer.iconIgnoresPlacement = NSExpression(forConstantValue: true)
        layer.symbolSortKey = NSExpression(mglJSONObject: ["coalesce", ["get", "order"], 0] as [Any])
        style.addLayer(layer)
        updatePins(); updateUser(); updateRaster()
        fitPending()
    }

    /// `zoom` solo puede ir en la expresión de fuera: el grupo se resuelve dentro de cada escalón.
    private func imageExpression() -> [Any] {
        func image(_ name: String) -> [Any] {
            let one: [Any] = ["get", name]
            guard clustered else { return one }
            let group: [Any] = ["concat", PinMapState.clusterPrefix, ["to-string", ["get", "point_count"]] as [Any]]
            return ["case", ["has", "point_count"] as [Any], group, one]
        }
        return ["step", ["zoom"] as [Any], image("image"), Self.labelZoom, image("labelled"), Self.closeZoom, image("close")]
    }

    private func updatePins() {
        guard let source = map?.style?.source(withIdentifier: Self.pinsId) as? MLNShapeSource else { return }
        source.shape = MLNShapeCollectionFeature(shapes: pins.map { p in
            let f = MLNPointFeature()
            f.coordinate = CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon)
            f.identifier = p.id
            f.attributes = ["id": p.id, "image": p.image, "labelled": p.labelled ?? p.image,
                            "close": p.close ?? p.labelled ?? p.image, "order": p.order]
            return f
        })
    }

    private func updateUser() {
        guard let source = map?.style?.source(withIdentifier: Self.userId) as? MLNShapeSource else { return }
        guard let user else { source.shape = nil; return }
        let f = MLNPointFeature()
        f.coordinate = user
        source.shape = f
    }

    private func updateRaster() {
        guard let style = map?.style else { return }
        let layer = style.layer(withIdentifier: Self.rasterId) as? MLNRasterStyleLayer
        guard let raster, let image = raster.image else {
            layer?.rasterOpacity = NSExpression(forConstantValue: 0)
            return
        }
        if let source = style.source(withIdentifier: Self.rasterId) as? MLNImageSource {
            if source.image !== image { source.image = image }
            layer?.rasterOpacity = NSExpression(forConstantValue: raster.opacity)
            return
        }
        let b = raster.bounds
        let quad = MLNCoordinateQuad(
            topLeft: CLLocationCoordinate2D(latitude: b.north, longitude: b.west),
            bottomLeft: CLLocationCoordinate2D(latitude: b.south, longitude: b.west),
            bottomRight: CLLocationCoordinate2D(latitude: b.south, longitude: b.east),
            topRight: CLLocationCoordinate2D(latitude: b.north, longitude: b.east))
        let source = MLNImageSource(identifier: Self.rasterId, coordinateQuad: quad, image: image)
        style.addSource(source)
        let rain = MLNRasterStyleLayer(identifier: Self.rasterId, source: source)
        rain.rasterOpacity = NSExpression(forConstantValue: raster.opacity)
        if let below = style.layer(withIdentifier: Self.userLayer) { style.insertLayer(rain, below: below) } else { style.addLayer(rain) }
    }

    /// Cada dibujo se crea cuando hace falta por primera vez: con 190 escuelas, solo los que están a la vista.
    func mapView(_ mapView: MLNMapView, didFailToLoadImage imageName: String) -> UIImage? { imageName.isEmpty ? nil : paint(imageName) }

    // MARK: Cámara y toques

    func mapView(_ mapView: MLNMapView, regionWillChangeWith reason: MLNCameraChangeReason, animated: Bool) {
        if !reason.isDisjoint(with: [.gesturePan, .gesturePinch, .gestureZoomIn, .gestureZoomOut, .gestureOneFingerZoom]) {
            state.holding = nil
            state.aim = nil
            state.before = nil
            byHand = true
        }
    }

    func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
        state.savedCenter = mapView.centerCoordinate
        if byHand { byHand = false; state.aim = state.middle() }
        countHidden()
    }

    private func countHidden() {
        // Fuera de la actualización de vistas en curso.
        DispatchQueue.main.async { [weak self] in
            guard let self, let map = self.map, map.bounds.height > 1 else { return }
            let limit = map.bounds.height - self.state.padding.bottom
            let hidden = self.pins.filter {
                let p = map.convert(CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon), toPointTo: map)
                return p.y > limit && p.y < map.bounds.height && p.x > 0 && p.x < map.bounds.width
            }.count
            if hidden != self.state.hiddenBelow { self.state.hiddenBelow = hidden }
            if map.zoomLevel != self.state.zoom { self.state.zoom = map.zoomLevel }
        }
    }

    @objc func tapped(_ g: UITapGestureRecognizer) {
        guard let map, g.state == .ended else { return }
        let p = g.location(in: map)
        let rect = CGRect(x: p.x - Self.touch, y: p.y - Self.touch, width: Self.touch * 2, height: Self.touch * 2)
        let found = map.visibleFeatures(in: rect, styleLayerIdentifiers: [Self.pinsLayer])
        // De los que caen bajo el dedo, el más cercano a la yema.
        let nearest = found.min { a, b in distance(a, p, map) < distance(b, p, map) }
        guard let nearest else { return onTapEmpty() }
        if nearest.attribute(forKey: "point_count") != nil { state.zoomIn(at: nearest.coordinate) }
        else if let id = nearest.attribute(forKey: "id") as? String { onSelect(id) }
    }

    private func distance(_ f: MLNFeature, _ p: CGPoint, _ map: MLNMapView) -> CGFloat {
        let q = map.convert(f.coordinate, toPointTo: map)
        return hypot(q.x - p.x, q.y - p.y)
    }
}
