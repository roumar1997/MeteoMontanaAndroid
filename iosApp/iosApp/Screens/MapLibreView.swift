import SwiftUI
import MapLibre
import CoreLocation
import Shared

// Equivalente iOS del mapa MapLibre de Android. Envuelve MLNMapView en un
// UIViewRepresentable. Soporta dos estilos de tiles (topográfico OpenTopoMap /
// satélite Esri World Imagery, igual que Android) y marcadores con FORMA por
// tipo (parking cuadrado "P", zona pin "Z", piedra polígono de roca con su
// nombre, escuela triángulo, usuario punto azul) y, en la lista, un diamante
// coloreado por score con el número y el nombre debajo.

// MARK: - Marcador

enum MarkerKind {
    case parking      // cuadrado azul "P"
    case zone         // pin verde "Z"
    case block        // polígono de roca terra con nombre corto
    case school       // triángulo oscuro
    case user         // punto azul con halo (mi ubicación)
    case score        // diamante coloreado por score (lista de escuelas)
    case dot          // puntito por score (radar a zoom país)
    case cluster      // círculo terra con contador (piedras agrupadas por zoom)
    case gym          // círculo del color del tipo con su icono (rocódromos)
    case gymCluster   // círculo de tinta de marca con el número (rocódromos agrupados)
}

/// Marcador del mapa. `kind` decide la forma; `label`, `score` y `name`
/// alimentan el dibujo.
struct CumbreMarker: Identifiable {
    let id: String
    let coordinate: CLLocationCoordinate2D
    let title: String
    var subtitle: String? = nil
    var kind: MarkerKind = .block
    /// Color del relleno (por tipo / por score).
    var color: UIColor = UIColor(red: 0.78, green: 0.40, blue: 0.13, alpha: 1)
    /// Score para el diamante de la lista (nil = sin datos → punto).
    var score: Int? = nil
    /// Nombre a pintar debajo del diamante (solo lista, con zoom suficiente).
    var name: String? = nil
    /// Si se pinta el nombre debajo (depende del zoom en la lista).
    var showName: Bool = false
    /// Solo .block: "BOULDER" (crashpad) o "ROUTE" (mosquetón). nil = polígono de roca clásico.
    var discipline: String? = nil
    /// Solo .gym: nombre del icono (assets), si está seleccionado y el rótulo bajo el círculo ("GRATIS").
    var glyph: String?
    var selected = false
    var badge: String?
    /// Solo .block: vista de lejos, pequeña y sin número.
    var small = false

    /// Firma estable para cachear/diff (incluye todo lo que afecta al dibujo).
    var drawSignature: String {
        "\(id)|\(kindKey)|\(color.hexKey)|\(score ?? -1)|\(showName ? (name ?? "") : "")|\(discipline ?? "")|\(glyph ?? "")|\(selected)|\(badge ?? "")|\(small)"
    }
    /// Para saber si hay que volver a ponerlo: también si se ha movido.
    var placeSignature: String { drawSignature + String(format: "@%.6f,%.6f", coordinate.latitude, coordinate.longitude) }
    private var kindKey: String {
        switch kind {
        case .parking: return "p"
        case .zone: return "z"
        case .block: return "b"
        case .school: return "s"
        case .user: return "u"
        case .score: return "d"
        case .dot: return "o"
        case .cluster: return "c"
        case .gym: return "g"
        case .gymCluster: return "k"
        }
    }
}

/// Esquinas geográficas del PNG del radar (los `bounds` que da el backend).
struct RadarOverlayBounds: Equatable {
    let north: Double
    let south: Double
    let west: Double
    let east: Double
}

/// Polilínea con estilo para el mapa (color/grosor/opacidad).
struct CumbrePolyline {
    let id: String
    let coordinates: [CLLocationCoordinate2D]
    var color: UIColor
    var width: CGFloat = 3
    var alpha: CGFloat = 1
    /// Firma para el diff (re-aplicar marcadores+líneas solo si cambian).
    var signature: String {
        let pts = coordinates.map { String(format: "%.5f,%.5f", $0.latitude, $0.longitude) }.joined(separator: "_")
        return "\(id)|\(color.hexKey)|\(Int(width))|\(pts)"
    }
}

struct MapLibreView: UIViewRepresentable {
    let center: CLLocationCoordinate2D
    var zoom: Double = 12
    var markers: [CumbreMarker] = []
    var style: MapStyleKind = .topo
    /// Si true, re-encuadra a los marcadores cuando cambia el conjunto (espejo
    /// del fitBounds de Android al cambiar filtros). El primer encuadre no se
    /// fuerza (se respeta el centrado inicial en el usuario).
    var autoFitToMarkers: Bool = false
    /// Si true, re-encuadra SIEMPRE que cambie el conjunto de ids (crezca O
    /// encoja). Lo activa la LISTA de escuelas: al BAJAR el radio de distancia el
    /// conjunto es un subconjunto de lo ya visto y, con la lógica normal (solo
    /// ids nuevos), el mapa no encogía el zoom. Los mapas de DETALLE lo dejan en
    /// false: ahí ocultar una capa (subconjunto) NO debe pegar saltos de zoom.
    var refitOnAnyChange: Bool = false
    /// Si cambia (p. ej. el alto del mapa), se vuelven a encuadrar los marcadores.
    var refitKey: CGFloat = 0
    /// Encuadre propio (Escuelas lo calcula en shared). nil = el de todos los marcadores.
    var frameFor: (([CumbreMarker]) -> MLNCoordinateBounds?)? = nil
    /// Notifica el nivel de zoom actual (para mostrar/ocultar etiquetas).
    var onZoomChange: ((Double) -> Void)? = nil
    /// Notifica centro+zoom al moverse (para restaurar la cámara si el view se recrea).
    var onCameraChange: ((CLLocationCoordinate2D, Double) -> Void)? = nil
    /// Se llama al tocar un marcador (por id).
    var onTapMarker: ((String) -> Void)? = nil
    /// Si está presente, un tap en el mapa (no en un marcador) devuelve la
    /// coordenada — para fijar la posición al proponer una mejora.
    var onMapTap: ((CLLocationCoordinate2D) -> Void)? = nil
    /// Ese toque es del mapa: el marcador que MapLibre encuentre cerca del dedo no se abre.
    var mapTapWins: ((CLLocationCoordinate2D) -> Bool)? = nil
    /// Coords a encuadrar UNA sola vez al terminar de cargar el mapa (≥2). Para
    /// mapas estáticos como la corrección de posición (viejo ✕ + nuevo ★): así
    /// se garantiza que AMBOS marcadores entran en pantalla aunque el movimiento
    /// sea grande (p. ej. mover la escuela entera).
    var fitToCoordinatesOnLoad: [CLLocationCoordinate2D] = []
    /// Polilíneas a dibujar (p. ej. de la piedra a su sector viejo/nuevo al revisar
    /// un cambio de sector). Color y grosor por línea.
    var polylines: [CumbrePolyline] = []
    /// Recentra el mapa aquí cuando `focusToken` cambia (p. ej. al pulsar un
    /// parking en la lista). `focusToken` es un contador: incrementarlo fuerza
    /// el re-centrado aunque la coordenada sea la misma que la última vez.
    var focusCoordinate: CLLocationCoordinate2D? = nil
    var focusZoom: Double = 15.2
    var focusToken: Int = 0
    /// Si tiene ≥2 coordenadas, el foco ENCUADRA todas (bounds) en vez de
    /// centrar en focusCoordinate — p. ej. parking + sus sectores/piedras
    /// cercanos ("parking como puerta de entrada a su zona").
    var focusFitCoordinates: [CLLocationCoordinate2D] = []
    /// Capa de radar (lluvia AEMET cocinada por el backend): imagen
    /// georreferenciada que se estira entre las esquinas dadas.
    var radarImage: UIImage? = nil
    var radarBounds: RadarOverlayBounds? = nil
    var radarOpacity: Double = 1.0
    /// Margen vertical de la brújula nativa (top-left), por debajo de los
    /// botones flotantes propios que dibujamos encima del mapa. A pantalla
    /// completa esos botones bajan más (bajo la isla/notch) y si la brújula
    /// se queda en su margen normal, ambos se solapan (Álvaro, 2026-09-01).
    var compassTopMargin: CGFloat = 56
    /// Rumbo del mapa mientras se gira (las estelas del viento giran con él).
    var onBearingChange: ((Double) -> Void)? = nil
    var onPainted: (() -> Void)? = nil   // el mapa ya está pintado entero
    /// Lo dan los mapas con piezas flotando encima: reciben el mapa y llevan ellos la cámara, la brújula solo sale al
    /// girar, no se inclina y un toque avisa siempre (también sobre un marcador).
    var onReady: ((MLNMapView) -> Void)? = nil
    /// De lejos: los sectores como zonas, con su nombre. Van debajo de los marcadores.
    var areas: [SectorArea] = []
    /// Alguien ha movido el mapa con los dedos.
    var onUserMove: (() -> Void)? = nil

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> MLNMapView {
        let map = MLNMapView(frame: .zero)
        // La brujula del propio mapa: gira sola y al tocarla vuelve al norte.
        // Se deja SIEMPRE visible; antes se desvanecia mirando al norte, y por
        // eso llegamos a dibujar otra al lado.
        map.compassView.compassVisibility = .visible
        // A la IZQUIERDA y bajo el boton de ampliar, igual que en Android.
        // Arriba a la derecha chocaba con el boton de PROPONER.
        map.compassViewPosition = .topLeft
        map.compassViewMargins = CGPoint(x: 12, y: compassTopMargin)
        if onReady != nil {
            map.compassView.compassVisibility = .adaptive
            map.logoView.isHidden = true
            map.attributionButton.isHidden = true
            map.allowsTilting = false
        }
        map.styleURL = style.styleURL()
        map.setCenter(center, zoomLevel: zoom, animated: false)
        map.delegate = context.coordinator
        let tap = UITapGestureRecognizer(target: context.coordinator,
                                         action: #selector(Coordinator.handleTap(_:)))
        tap.cancelsTouchesInView = false
        // Solo activo cuando hace falta fijar una coordenada (proponer/corregir).
        // Si no, robaría el tap a la selección de marcadores de MapLibre.
        tap.isEnabled = (onMapTap != nil)
        if onReady != nil { tap.delegate = context.coordinator }
        map.addGestureRecognizer(tap)
        context.coordinator.tapRecognizer = tap
        context.coordinator.mapView = map
        context.coordinator.currentStyle = style
        context.coordinator.applyMarkersIfChanged(to: map, markers: markers, force: true)
        if let onReady { DispatchQueue.main.async { onReady(map) } }
        return map
    }

    func updateUIView(_ map: MLNMapView, context: Context) {
        context.coordinator.parent = self
        context.coordinator.tapRecognizer?.isEnabled = (onMapTap != nil)
        // Cambiar estilo de tiles si el usuario tocó topo/satélite.
        if context.coordinator.currentStyle != style {
            context.coordinator.currentStyle = style
            map.styleURL = style.styleURL()
            // Tras recargar el estilo re-aplicamos los marcadores.
            context.coordinator.applyMarkersIfChanged(to: map, markers: markers, force: true)
        } else {
            // Solo re-sincroniza si los marcadores cambian de verdad (evita el
            // flicker y que el mapa se "reinicie" en cada update de SwiftUI).
            context.coordinator.applyMarkersIfChanged(to: map, markers: markers, force: false)
        }
        // OJO: no re-centramos aquí a propósito — re-centrar en cada update era
        // la causa de que el mapa de la lista se "perdiera" al cambiar filtros.
        // El encuadre programático se hace vía fitBounds(...) cuando procede.

        // Foco explícito (p. ej. pulsar un parking en la lista): solo cuando
        // `focusToken` cambia, para no recentrar en cada recomposición.
        if focusToken != context.coordinator.lastFocusToken,
           (focusCoordinate != nil || focusFitCoordinates.count >= 2) {
            context.coordinator.lastFocusToken = focusToken
            if focusFitCoordinates.count >= 2 {
                var minLat = focusFitCoordinates[0].latitude, maxLat = minLat
                var minLon = focusFitCoordinates[0].longitude, maxLon = minLon
                for c in focusFitCoordinates {
                    minLat = min(minLat, c.latitude); maxLat = max(maxLat, c.latitude)
                    minLon = min(minLon, c.longitude); maxLon = max(maxLon, c.longitude)
                }
                map.setVisibleCoordinateBounds(
                    context.coordinator.inflated(minLat: minLat, maxLat: maxLat,
                                                 minLon: minLon, maxLon: maxLon),
                    edgePadding: UIEdgeInsets(top: 60, left: 50, bottom: 60, right: 50),
                    animated: true)
            } else if let coord = focusCoordinate {
                map.setCenter(coord, zoomLevel: focusZoom, animated: true)
            }
        }

        context.coordinator.applyRadar(to: map)

        if let last = context.coordinator.lastRefitKey, last != refitKey {
            let coordinator = context.coordinator
            let current = markers
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { coordinator.refit(map, markers: current) }
        }
        context.coordinator.lastRefitKey = refitKey
    }

    final class Coordinator: NSObject, MLNMapViewDelegate, UIGestureRecognizerDelegate {
        var parent: MapLibreView
        weak var mapView: MLNMapView?
        var currentStyle: MapStyleKind = .topo
        var tapRecognizer: UITapGestureRecognizer?
        private var touchIsForMap = false
        private var lastSignature: String = ""
        var lastUserSignature = ""
        private var lastFittedIds: Set<String> = []
        var lastRefitKey: CGFloat?

        func refit(_ map: MLNMapView, markers: [CumbreMarker]) {
            fit(map, to: markers.filter { $0.id != "__USER__" })
        }
        private var didLoadFit = false
        // autoFitToMarkers: el fit inicial se hace en mapViewDidFinishLoadingMap
        // (makeUIView no tiene layout aún). Esta bandera evita re-fit en cambio de estilo.
        private var didAutoFitOnLoad = false
        /// Último `focusToken` aplicado — evita recentrar de más en cada update.
        var lastFocusToken = 0
        /// Mapa annotation→marker para resolver taps sin depender del título.
        private var byAnnotation: [ObjectIdentifier: CumbreMarker] = [:]
        /// Estilo (color/grosor) por polilínea para los delegates de MapLibre.
        private var polylineStyle: [ObjectIdentifier: CumbrePolyline] = [:]

        init(_ parent: MapLibreView) { self.parent = parent }

        /// Capa del radar: la fuente se crea una vez y luego solo se cambia la
        /// imagen (fluido al animar/arrastrar). El cambio de estilo topo↔satélite
        /// destruye las capas → didFinishLoading la re-crea.
        private weak var radarSource: MLNImageSource?
        func applyRadar(to map: MLNMapView) {
            guard let style = map.style else { return }
            guard let img = parent.radarImage, let b = parent.radarBounds else { return }
            let quad = MLNCoordinateQuad(
                topLeft: CLLocationCoordinate2D(latitude: b.north, longitude: b.west),
                bottomLeft: CLLocationCoordinate2D(latitude: b.south, longitude: b.west),
                bottomRight: CLLocationCoordinate2D(latitude: b.south, longitude: b.east),
                topRight: CLLocationCoordinate2D(latitude: b.north, longitude: b.east))
            if let src = style.source(withIdentifier: "radar-source") as? MLNImageSource {
                src.image = img
                radarSource = src
            } else {
                let src = MLNImageSource(identifier: "radar-source", coordinateQuad: quad, image: img)
                style.addSource(src)
                let layer = MLNRasterStyleLayer(identifier: "radar-layer", source: src)
                style.addLayer(layer)
                radarSource = src
            }
            (style.layer(withIdentifier: "radar-layer") as? MLNRasterStyleLayer)?
                .rasterOpacity = NSExpression(forConstantValue: parent.radarOpacity)
        }

        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            // Tras cargar un estilo nuevo (o alternar topo/satélite), re-crear el radar.
            applyRadar(to: mapView)
        }

        func gestureRecognizer(_ g: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
            other is UITapGestureRecognizer
        }

        /// Se decide al poner el dedo: cuando MapLibre elige el marcador, el mapa ya puede estar acercándose.
        func gestureRecognizer(_ g: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
            if let map = mapView { touchIsForMap = parent.mapTapWins?(map.convert(touch.location(in: map), toCoordinateFrom: map)) ?? false }
            return true
        }

        func mapView(_ mapView: MLNMapView, regionWillChangeWith reason: MLNCameraChangeReason, animated: Bool) {
            let byHand: MLNCameraChangeReason = [.gesturePan, .gesturePinch, .gestureRotate, .gestureZoomIn, .gestureZoomOut, .gestureOneFingerZoom]
            if !reason.isDisjoint(with: byHand) { parent.onUserMove?() }
        }

        @objc func handleTap(_ g: UITapGestureRecognizer) {
            guard let onTap = parent.onMapTap, let map = mapView else { return }
            let point = g.location(in: map)
            let coord = map.convert(point, toCoordinateFrom: map)
            onTap(coord)
        }

        func applyMarkersIfChanged(to map: MLNMapView, markers: [CumbreMarker], force: Bool) {
            // Firma en DOS niveles: el marcador de usuario (brújula/GPS) cambia
            // varias veces por segundo — si SOLO cambió él, se reemplaza esa
            // anotación y punto. Antes se recreaban TODAS (~100) por cada giro
            // de 15° → trabajo pesado sostenido en el hilo principal (watchdog).
            let others = markers.filter { $0.id != "__USER__" }
            let userMarker = markers.first { $0.id == "__USER__" }
            let baseSig = others.map { $0.placeSignature }.joined(separator: ";")
                + "||" + parent.polylines.map { $0.signature }.joined(separator: ";")
                + "||" + parent.areas.map(\.signature).joined(separator: ";")
            if !force && baseSig == lastSignature {
                if let u = userMarker, u.placeSignature != lastUserSignature {
                    lastUserSignature = u.placeSignature
                    if let old = byAnnotation.first(where: { $0.value.id == "__USER__" }) {
                        if let ann = map.annotations?.first(where: { ObjectIdentifier($0) == old.key }) {
                            map.removeAnnotation(ann)
                        }
                        byAnnotation.removeValue(forKey: old.key)
                    }
                    let a = CumbreAnnotation()
                    a.coordinate = u.coordinate
                    a.title = u.title
                    a.marker = u
                    byAnnotation[ObjectIdentifier(a)] = u
                    map.addAnnotation(a)
                }
                return
            }
            let sig = baseSig
            lastSignature = sig
            lastUserSignature = userMarker?.placeSignature ?? ""
            if let existing = map.annotations, !existing.isEmpty { map.removeAnnotations(existing) }
            byAnnotation.removeAll()
            polylineStyle.removeAll()
            for area in parent.areas { map.addAnnotations(area.annotations) }
            // Polilíneas primero (van debajo de los marcadores).
            for poly in parent.polylines where poly.coordinates.count >= 2 {
                var coords = poly.coordinates
                let pl = MLNPolyline(coordinates: &coords, count: UInt(coords.count))
                polylineStyle[ObjectIdentifier(pl)] = poly
                map.addAnnotation(pl)
            }
            // Los nombres de los sectores, antes que dónde estoy: los dos van como vistas y el último queda encima.
            for m in markers where m.kind == .zone && m.showName {
                let a = SectorNameAnnotation()
                a.coordinate = m.coordinate
                a.text = m.name ?? m.title
                map.addAnnotation(a)
            }
            for m in markers {
                let a = CumbreAnnotation()
                a.coordinate = m.coordinate
                a.title = m.title
                a.subtitle = m.subtitle
                a.marker = m
                byAnnotation[ObjectIdentifier(a)] = m
                map.addAnnotation(a)
            }
            // Re-encuadre al cambiar el conjunto de escuelas (no en el primer
            // apply ni con cambio de estilo: ahí respetamos el centrado inicial).
            guard parent.autoFitToMarkers else { return }
            let ids = Set(markers.filter { $0.id != "__USER__" }.map { $0.id })
            // Primer apply / cambio de estilo: registrar la base sin re-encuadrar
            // (se respeta el centrado inicial). En modo refitOnAnyChange la base
            // debe ser EXACTA (reemplaza) para diffear bien el siguiente cambio.
            if force {
                if parent.refitOnAnyChange { lastFittedIds = ids }
                else { lastFittedIds.formUnion(ids) }
                return
            }
            if parent.refitOnAnyChange {
                // Lista de escuelas: re-encuadra si el CONJUNTO cambia (crece O
                // encoge) — p. ej. subir/bajar el radio de distancia. Reemplaza,
                // no acumula, para detectar también cuando el conjunto se reduce.
                if ids != lastFittedIds {
                    lastFittedIds = ids
                    fit(map, to: markers.filter { $0.id != "__USER__" })
                }
            } else {
                // Detalle de escuela: solo re-encuadra si hay ids NUNCA VISTOS
                // (llegaron datos nuevos). Ocultar/mostrar una capa (subconjunto
                // de lo ya visto) no debe pegar saltos de zoom.
                if !ids.subtracting(lastFittedIds).isEmpty {
                    lastFittedIds.formUnion(ids)
                    fit(map, to: markers.filter { $0.id != "__USER__" })
                }
            }
        }

        /// Si el usuario está más lejos de esto del centro de los elementos, su
        /// ubicación NO entra en el encuadre (evita que "verlo desde casa" estire
        /// el zoom para abarcarte a ti también). Espejo de Android (SchoolMap.kt).
        private let maxUserLocationIncludeKm = 1.0

        /// Devuelve [marker de usuario] si está razonablemente cerca del centro de
        /// `nonUser`, o [] si no (para no incluirlo en el fitBounds inicial).
        private func userMarkerIfNearby(all: [CumbreMarker], nonUser: [CumbreMarker]) -> [CumbreMarker] {
            guard let userMarker = all.first(where: { $0.id == "__USER__" }), !nonUser.isEmpty else { return [] }
            let avgLat = nonUser.map { $0.coordinate.latitude }.reduce(0, +) / Double(nonUser.count)
            let avgLon = nonUser.map { $0.coordinate.longitude }.reduce(0, +) / Double(nonUser.count)
            let distKm = Geo.shared.haversineKm(
                lat1: userMarker.coordinate.latitude, lon1: userMarker.coordinate.longitude,
                lat2: avgLat, lon2: avgLon)
            return distKm <= maxUserLocationIncludeKm ? [userMarker] : []
        }

        /// Infla unos bounds con margen proporcional y un MÍNIMO absoluto: con
        /// puntos casi coincidentes, fitBounds se iba a zoom extremo.
        func inflated(minLat: Double, maxLat: Double,
                      minLon: Double, maxLon: Double) -> MLNCoordinateBounds {
            let margenMinimo = 0.004
            // El margen en longitud se corrige por la latitud: a 40°, un grado
            // de longitud mide un 77% de uno de latitud, y sin corregirlo el
            // encuadre sale más estrecho de lo pedido.
            let correccionLon = max(0.2, cos(((minLat + maxLat) / 2) * .pi / 180))
            let latSpan = max((maxLat - minLat) * 0.30, margenMinimo)
            let lonSpan = max((maxLon - minLon) * 0.30, margenMinimo / correccionLon)
            return MLNCoordinateBounds(
                sw: CLLocationCoordinate2D(latitude: minLat - latSpan, longitude: minLon - lonSpan),
                ne: CLLocationCoordinate2D(latitude: maxLat + latSpan, longitude: maxLon + lonSpan))
        }

        private func fit(_ map: MLNMapView, to markers: [CumbreMarker]) {
            guard !markers.isEmpty else { return }
            // Sin tamaño todavía, MapLibre encuadra el mundo entero: se reintenta cuando lo tenga.
            if map.bounds.height < 1 {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { [weak self, weak map] in
                    if let self, let map, map.bounds.height >= 1 { self.fit(map, to: markers) }
                }
                return
            }
            // El margen nunca puede comerse el mapa: en uno bajito (filtrando) 90 pt arriba y abajo no caben.
            let margin = min(90, map.bounds.height * 0.15)
            if let frame = parent.frameFor?(markers) {
                let pad = min(28, margin)
                map.setVisibleCoordinateBounds(frame,
                    edgePadding: UIEdgeInsets(top: pad, left: pad, bottom: pad, right: pad), animated: true)
                return
            }
            let lats = markers.map { $0.coordinate.latitude }
            let lons = markers.map { $0.coordinate.longitude }
            let minLat = lats.min()!, maxLat = lats.max()!
            let minLon = lons.min()!, maxLon = lons.max()!
            // Encuadre degenerado (1 escuela o todas muy juntas, p.ej. al filtrar por
            // favoritas): fitBounds podría disparar un zoom inestable y "pillar" el
            // mapa. En ese caso centramos con un zoom fijo cómodo.
            if markers.count == 1 {
                map.setCenter(markers[0].coordinate, zoomLevel: 13, animated: true)  // M1: menos cerca
                return
            }
            // M1: más padding (48→90) → el mapa de escuela abre más ABIERTO (se ven
            // sectores/piedras y contexto), a la par que Android, en vez de tan pegado.
            map.setVisibleCoordinateBounds(
                inflated(minLat: minLat, maxLat: maxLat, minLon: minLon, maxLon: maxLon),
                edgePadding: UIEdgeInsets(top: margin, left: margin, bottom: margin, right: margin),
                animated: true)
        }

        // Imagen del marcador por tipo (cacheada por firma de dibujo).
        /// Dónde estoy va como vista, siempre por encima: las imágenes se tapan entre sí según su altura en la pantalla, y con una
        /// piedra al lado el punto azul no se veía (Álvaro, 2026-12-26). No recoge toques: son de lo que tenga debajo.
        func mapView(_ mapView: MLNMapView, viewFor annotation: MLNAnnotation) -> MLNAnnotationView? {
            if let name = annotation as? SectorNameAnnotation {
                let view = MLNAnnotationView.still(annotation, MarkerRenderer.label(name.text))
                view.centerOffset = CGVector(dx: 0, dy: view.frame.height / 2 + 2)
                return view
            }
            if let area = annotation as? AreaNameAnnotation { return MLNAnnotationView.still(annotation, MarkerRenderer.areaLabel(area.text, count: area.count)) }
            guard let a = annotation as? CumbreAnnotation, a.marker.id == "__USER__" else { return nil }
            return MLNAnnotationView.still(annotation, MarkerRenderer.image(for: a.marker))
        }

        func mapView(_ mapView: MLNMapView, imageFor annotation: MLNAnnotation) -> MLNAnnotationImage? {
            guard let a = annotation as? CumbreAnnotation, a.marker.id != "__USER__" else { return nil }
            let key = a.marker.drawSignature
            if let cached = mapView.dequeueReusableAnnotationImage(withIdentifier: key) { return cached }
            return MLNAnnotationImage(image: MarkerRenderer.image(for: a.marker),
                                      reuseIdentifier: key)
        }

        func mapView(_ mapView: MLNMapView, didSelect annotation: MLNAnnotation) {
            if !touchIsForMap, let a = annotation as? CumbreAnnotation { parent.onTapMarker?(a.marker.id) }
            mapView.deselectAnnotation(annotation, animated: false)
        }

        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { false }

        // Estilo de las polilíneas (piedra→sector viejo/nuevo, etc.).
        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor {
            annotation is AreaOutline ? .white : polylineStyle[ObjectIdentifier(annotation)]?.color ?? .clear
        }
        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat {
            annotation is AreaOutline ? 2.2 : polylineStyle[ObjectIdentifier(annotation)]?.width ?? 3
        }
        func mapView(_ mapView: MLNMapView, alphaForShapeAnnotation annotation: MLNShape) -> CGFloat {
            annotation is AreaVeil ? AreaVeil.alpha : polylineStyle[ObjectIdentifier(annotation)]?.alpha ?? 1
        }
        func mapView(_ mapView: MLNMapView, fillColorForPolygonAnnotation annotation: MLNPolygon) -> UIColor { AreaVeil.color }
        /// Las líneas y las zonas no recogen toques: se los quitarían a las piedras.
        func mapView(_ mapView: MLNMapView, shapeAnnotationIsEnabled annotation: MLNShape) -> Bool { !(annotation is MLNMultiPoint) }

        func mapViewDidFinishRenderingMap(_ mapView: MLNMapView, fullyRendered: Bool) { if fullyRendered { parent.onPainted?() } }
        func mapViewRegionIsChanging(_ mapView: MLNMapView) { parent.onBearingChange?(mapView.direction) }

        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
            parent.onBearingChange?(mapView.direction)
            parent.onZoomChange?(mapView.zoomLevel)
            parent.onCameraChange?(mapView.centerCoordinate, mapView.zoomLevel)
        }

        // Encuadre inicial a ≥2 coords (corrección viejo+nuevo). Se hace aquí —
        // no en makeUIView — porque el mapa ya tiene tamaño y setVisibleCoordinateBounds
        // calcula bien el zoom. Solo una vez (didLoadFit) para no pisar el pan del
        // usuario al alternar topo/satélite (que vuelve a disparar este callback).
        func mapViewDidFinishLoadingMap(_ mapView: MLNMapView) {
            // Encuadre inicial a ≥2 coords (corrección viejo+nuevo en admin).
            // Solo una vez: no re-centrar al cambiar topo↔satélite.
            if !didLoadFit && parent.fitToCoordinatesOnLoad.count >= 2 {
                didLoadFit = true
                let coords = parent.fitToCoordinatesOnLoad
                let lats = coords.map { $0.latitude }, lons = coords.map { $0.longitude }
                let bounds = MLNCoordinateBounds(
                    sw: CLLocationCoordinate2D(latitude: lats.min()!, longitude: lons.min()!),
                    ne: CLLocationCoordinate2D(latitude: lats.max()!, longitude: lons.max()!))
                mapView.setVisibleCoordinateBounds(bounds,
                    edgePadding: UIEdgeInsets(top: 90, left: 60, bottom: 90, right: 60), animated: false)
                // Tope de zoom inicial 15 (antes 16.5): el mapa de escuela abría
                // demasiado cerca cuando los elementos estaban juntos; con 15 se ve
                // más contexto, a la par que Android (M1).
                if mapView.zoomLevel > 15.0 {
                    mapView.setCenter(mapView.centerCoordinate, zoomLevel: 15.0, animated: false)
                }
            }
            // autoFitToMarkers: makeUIView llama con force=true que salta el fit
            // (el mapa no tiene layout aún). Lo hacemos aquí, una sola vez, para
            // que todos los marcadores sean visibles al abrir (ej: mapa de quedadas
            // con Albarracín a 200 km — zoom inicial 8 no lo cubre sin este fit).
            if parent.autoFitToMarkers && !didAutoFitOnLoad {
                didAutoFitOnLoad = true
                let all = Array(byAnnotation.values)
                let nonUser = all.filter { $0.id != "__USER__" }
                if !nonUser.isEmpty {
                    fit(mapView, to: nonUser + userMarkerIfNearby(all: all, nonUser: nonUser))
                }
            }
        }
    }
}
