import SwiftUI
import Shared

// Lo que comparten las bandejas con mapa detrás (Escuelas y Quedadas). Gemelo de `TrayMapPieces.kt`.

/// Ampliar, capas y dónde estoy. Plegado, las capas se quitan: no caben.
struct TrayMapControls: View {
    @ObservedObject var tray: MapTrayState
    let map: PinMapState
    let lat: Double?
    let lon: Double?
    let collapsed: Bool
    let onRequestLocation: () -> Void

    var body: some View { FloatingMapControls(controls: controls) }

    private var controls: [MapControl] {
        var out = [tray.mapOnly
            ? MapControl(icon: "arrow.down.right.and.arrow.up.left", label: L("fl_back_to_list")) { tray.mapOnly = false }
            : MapControl(icon: "arrow.up.left.and.arrow.down.right", label: L("fl_only_map")) { tray.mapOnly = true }]
        if !collapsed { out.append(MapControl(icon: "square.3.layers.3d", label: L("fl_map_layers")) { map.satellite.toggle() }) }
        out.append(MapControl(icon: "location", label: L("explore_location_button")) {
            if let lat, let lon { map.flyTo(lat: lat, lon: lon, minZoom: 9) } else { onRequestLocation() }
        })
        return out
    }
}

/// «5 quedadas ⌄» o, si la lista tapa puntos, «3 debajo de la lista ⌄». Tocarla deja solo el mapa.
struct TrayCountPill: View {
    let text: String
    let tray: MapTrayState
    @ObservedObject var map: PinMapState
    var body: some View {
        FloatingCountPill(label: map.hiddenBelow > 0 ? L("fl_hidden_below", map.hiddenBelow) : text, highlighted: map.hiddenBelow > 0) { tray.mapOnly = true }
            .frame(maxWidth: .infinity).padding(.bottom, Floating.gap)
    }
}

/// Lo que dice el contador: mientras se carga o si falla, un «0» parecería un resultado.
func trayCount(loading: Bool, failed: Bool, _ count: () -> String) -> String {
    loading ? L("fl_loading") : (failed ? L("fl_not_loaded") : count())
}

/// Qué encuadra el mapa: los sitios y dónde estás tú, si estás cerca. Sin sitios, nada.
func trayFrame(_ spots: [GeoSpot], lat: Double?, lon: Double?) -> GeoFrame? {
    guard !spots.isEmpty else { return nil }
    var all = spots
    if let lat, let lon { all.append(GeoSpot(lat: lat, lon: lon)) }
    return SchoolMapFrame.shared.of(spots: all, userLat: nil, userLon: nil, radiusKm: nil)
}

/// Tarjetas vacías mientras llega la lista.
struct TraySkeletonCards: View {
    var body: some View {
        ForEach(0..<5, id: \.self) { _ in
            SkeletonRow().shimmer().frame(maxWidth: .infinity, alignment: .leading).floatingCard().trayCard()
        }
    }
}

extension View {
    /// Márgenes de una tarjeta de la bandeja.
    func trayCard() -> some View { padding(.horizontal, Floating.side).padding(.bottom, 10) }
}
