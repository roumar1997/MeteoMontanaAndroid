import CoreLocation

// Desplazar el centro del mapa para que algo quede en la parte libre.

extension MapLibreView {
    /// Centro que deja `coord` `points` puntos POR DEBAJO del centro de la pantalla a ese zoom (MapLibre usa
    /// teselas de 512 pt: a zoom z cada punto mide 40 075 km·cos(lat) / (512·2^z)).
    static func shiftedNorth(_ coord: CLLocationCoordinate2D, byPoints points: CGFloat,
                             atZoom zoom: Double) -> CLLocationCoordinate2D {
        guard points > 0 else { return coord }
        return shifted(coord, byPoints: points, atZoom: zoom)
    }

    /// Como `shiftedNorth`, y con `points` negativo lo deja por encima.
    static func shifted(_ coord: CLLocationCoordinate2D, byPoints points: CGFloat, atZoom zoom: Double) -> CLLocationCoordinate2D {
        let metersPerPoint = 40_075_016.686 * cos(coord.latitude * .pi / 180) / (512 * pow(2, zoom))
        let dLat = Double(points) * metersPerPoint / 111_320
        return CLLocationCoordinate2D(latitude: coord.latitude + dLat, longitude: coord.longitude)
    }
}
