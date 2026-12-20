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
    case pin          // pin amarillo grande: el sitio que se está eligiendo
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

    /// Firma estable para cachear/diff (incluye todo lo que afecta al dibujo).
    var drawSignature: String {
        "\(id)|\(kindKey)|\(color.hexKey)|\(score ?? -1)|\(showName ? (name ?? "") : "")|\(discipline ?? "")|\(glyph ?? "")|\(selected)|\(badge ?? "")"
    }
    private var kindKey: String {
        switch kind {
        case .parking: return "p"
        case .zone: return "z"
        case .block: return "b"
        case .school: return "s"
        case .user: return "u"
        case .pin: return "n"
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
    /// Si true, `focusZoom` es un MÍNIMO: nunca aleja al usuario de donde ya
    /// estaba. Lo usa el mapa de escuela; el radar no, porque allí enfocar
    /// significa precisamente alejarse.
    var nuncaAlejar: Bool = false
    var focusToken: Int = 0
    /// Si tiene ≥2 coordenadas, el foco ENCUADRA todas (bounds) en vez de
    /// centrar en focusCoordinate — p. ej. parking + sus sectores/piedras
    /// cercanos ("parking como puerta de entrada a su zona").
    var focusFitCoordinates: [CLLocationCoordinate2D] = []
    /// Margen mínimo del encuadre, en grados de latitud. El de por defecto
    /// (~450 m) está pensado para encuadrar ESCUELAS; al ir a un SECTOR, cuyas
    /// piedras ocupan 30-55 m, ese margen lo dejaba casi sin acercar.
    var focusMargenMinimo: Double = 0.004
    /// Alto (pt) tapado ARRIBA del mapa por algo flotante (la tarjeta de sector/parking). El foco deja lo enfocado
    /// en el hueco libre de debajo en vez de en el centro, donde quedaría detrás de la tarjeta.
    var focusTopInset: CGFloat = 0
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
        map.styleURL = style.styleURL()
        map.setCenter(center, zoomLevel: zoom, animated: false)
        map.delegate = context.coordinator
        let tap = UITapGestureRecognizer(target: context.coordinator,
                                         action: #selector(Coordinator.handleTap(_:)))
        tap.cancelsTouchesInView = false
        // Solo activo cuando hace falta fijar una coordenada (proponer/corregir).
        // Si no, robaría el tap a la selección de marcadores de MapLibre.
        tap.isEnabled = (onMapTap != nil)
        map.addGestureRecognizer(tap)
        context.coordinator.tapRecognizer = tap
        context.coordinator.mapView = map
        context.coordinator.currentStyle = style
        context.coordinator.applyMarkersIfChanged(to: map, markers: markers, force: true)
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
                                                 minLon: minLon, maxLon: maxLon,
                                                 margenMinimo: focusMargenMinimo),
                    edgePadding: UIEdgeInsets(top: 60 + focusTopInset, left: 50, bottom: 60, right: 50),
                    animated: true)
            } else if let coord = focusCoordinate {
                // Con nuncaAlejar, focusZoom es un MÍNIMO y no un valor exacto:
                // si el usuario ya se había acercado con los dedos, tocar una
                // piedra no debe devolverle atrás (al cerrar su ficha tocaba
                // rehacer el zoom cada vez — Rodrigo, 2026-08-16). El radar NO
                // lo usa: allí enfocar sí significa alejarse a ver toda España.
                let zoom = nuncaAlejar ? max(map.zoomLevel, focusZoom) : focusZoom
                map.setCenter(Self.shiftedNorth(coord, byPoints: focusTopInset / 2, atZoom: zoom),
                              zoomLevel: zoom, animated: true)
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

    /// Centro que deja `coord` `points` puntos POR DEBAJO del centro de la pantalla a ese zoom (MapLibre usa
    /// teselas de 512 pt: a zoom z cada punto mide 40 075 km·cos(lat) / (512·2^z)).
    static func shiftedNorth(_ coord: CLLocationCoordinate2D, byPoints points: CGFloat,
                             atZoom zoom: Double) -> CLLocationCoordinate2D {
        guard points > 0 else { return coord }
        let metersPerPoint = 40_075_016.686 * cos(coord.latitude * .pi / 180) / (512 * pow(2, zoom))
        let dLat = Double(points) * metersPerPoint / 111_320
        return CLLocationCoordinate2D(latitude: coord.latitude + dLat, longitude: coord.longitude)
    }

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var parent: MapLibreView
        weak var mapView: MLNMapView?
        var currentStyle: MapStyleKind = .topo
        var tapRecognizer: UITapGestureRecognizer?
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
            let baseSig = others.map { $0.drawSignature }.joined(separator: ";")
                + "||" + parent.polylines.map { $0.signature }.joined(separator: ";")
            if !force && baseSig == lastSignature {
                if let u = userMarker, u.drawSignature != lastUserSignature {
                    lastUserSignature = u.drawSignature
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
            lastUserSignature = userMarker?.drawSignature ?? ""
            if let existing = map.annotations, !existing.isEmpty { map.removeAnnotations(existing) }
            byAnnotation.removeAll()
            polylineStyle.removeAll()
            // Polilíneas primero (van debajo de los marcadores).
            for poly in parent.polylines where poly.coordinates.count >= 2 {
                var coords = poly.coordinates
                let pl = MLNPolyline(coordinates: &coords, count: UInt(coords.count))
                polylineStyle[ObjectIdentifier(pl)] = poly
                map.addAnnotation(pl)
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
        private let maxUserLocationIncludeKm = 20.0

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
        ///
        /// @param margenMinimo margen mínimo a cada lado, en grados de latitud.
        ///   Por defecto 0,004° (~450 m), pensado para encuadrar ESCUELAS en el
        ///   mapa general. Para un SECTOR es enorme: sus piedras ocupan 30-55 m
        ///   (medido en Zarzalejo), así que ese mínimo convertía una caja de 55 m
        ///   en casi 1 km y el mapa "no se acercaba" al pulsar el sector
        ///   (reportado por Rodrigo en el build 142). Los sectores pasan un
        ///   margen mucho menor.
        func inflated(minLat: Double, maxLat: Double,
                      minLon: Double, maxLon: Double,
                      margenMinimo: Double = 0.004) -> MLNCoordinateBounds {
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
        func mapView(_ mapView: MLNMapView, imageFor annotation: MLNAnnotation) -> MLNAnnotationImage? {
            guard let a = annotation as? CumbreAnnotation else { return nil }
            let key = a.marker.drawSignature
            if let cached = mapView.dequeueReusableAnnotationImage(withIdentifier: key) { return cached }
            return MLNAnnotationImage(image: MarkerRenderer.image(for: a.marker),
                                      reuseIdentifier: key)
        }

        func mapView(_ mapView: MLNMapView, didSelect annotation: MLNAnnotation) {
            if let a = annotation as? CumbreAnnotation { parent.onTapMarker?(a.marker.id) }
            mapView.deselectAnnotation(annotation, animated: false)
        }

        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { false }

        // Estilo de las polilíneas (piedra→sector viejo/nuevo, etc.).
        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor {
            polylineStyle[ObjectIdentifier(annotation)]?.color ?? .clear
        }
        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat {
            polylineStyle[ObjectIdentifier(annotation)]?.width ?? 3
        }
        func mapView(_ mapView: MLNMapView, alphaForShapeAnnotation annotation: MLNShape) -> CGFloat {
            polylineStyle[ObjectIdentifier(annotation)]?.alpha ?? 1
        }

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

/// Annotation con el marcador adjunto (evita resolver por título, que colisiona
/// cuando dos elementos comparten nombre).
final class CumbreAnnotation: MLNPointAnnotation {
    var marker: CumbreMarker!
}

/// Chips "Topográfico / Satélite" para superponer sobre cualquier mapa (espejo
/// de los chips de Android). El padre mantiene el @State y lo pasa a MapLibreView.
struct MapStyleChips: View {
    @Binding var selection: MapStyleKind
    var body: some View {
        HStack(spacing: 6) {
            ForEach(MapStyleKind.allCases, id: \.self) { kind in
                let on = selection == kind
                Button { selection = kind } label: {
                    Text(kind.label)
                        .font(Cumbre.mono(11, .bold)).tracking(0.4)
                        .foregroundStyle(on ? Color.black : .white)
                        .padding(.horizontal, 10).padding(.vertical, 6)
                        .background(on ? Color.white : Color.black.opacity(0.55))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(8)
    }
}

extension UIColor {
    /// Clave estable por color. INCLUYE el alfa: el filtro de grado atenúa los
    /// pines fuera de rango (mismo RGB, distinto alfa) — sin el alfa aquí, la
    /// caché de iconos daba la misma clave y el pin no se repintaba al filtrar.
    var hexKey: String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        getRed(&r, green: &g, blue: &b, alpha: &a)
        return String(format: "%02X%02X%02X%02X",
                      Int(r * 255), Int(g * 255), Int(b * 255), Int(a * 255))
    }
}
