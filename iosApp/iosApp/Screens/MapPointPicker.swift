import SwiftUI
import MapKit
import Shared

// Elegir un punto en el mapa — espejo de MapPointPicker.kt de Android: se busca un
// sitio del mundo (no las escuelas de la app) para acercarse y se mueve el mapa
// hasta dejar el pin fijo del centro sobre la piedra.
struct MapPointPicker: View {
    let start: CLLocationCoordinate2D?
    let onPick: (CLLocationCoordinate2D) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var center: CLLocationCoordinate2D
    @State private var focus: CLLocationCoordinate2D?
    @State private var focusZoom = 14.0
    @State private var focusToken = 0
    @State private var query = ""
    @State private var notFound = false
    @State private var found: [FoundPlace] = []
    @State private var zoom: Double
    @FocusState private var focused: Bool

    init(start: CLLocationCoordinate2D?, onPick: @escaping (CLLocationCoordinate2D) -> Void) {
        self.start = start
        self.onPick = onPick
        _center = State(initialValue: start ?? CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7))
        _zoom = State(initialValue: start == nil ? 5 : 16)
    }

    /// Desde más lejos, el pin tapa medio valle y el punto no diría nada.
    private static let preciseZoom = 13.0

    var body: some View {
        ZStack {
            MapLibreView(center: start ?? CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7), zoom: start == nil ? 5 : 16, style: .satelliteNames,
                         onCameraChange: { c, z in center = c; zoom = z }, focusCoordinate: focus, focusZoom: focusZoom, focusToken: focusToken)
                // La punta del pin marca el centro exacto: su lienzo es doble y ella cae en medio.
                .overlay {
                    Image(uiImage: MarkerRenderer.placePin(.school)).allowsHitTesting(false)
                }
                .ignoresSafeArea()
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    FloatingSearchField(text: $query, placeholder: L("map_pick_search"), focused: $focused)
                        .onSubmit { Task { await search() } }
                        .onChange(of: query) { _, _ in notFound = false; found = [] }
                    FloatingRoundButton(icon: "location", label: L("map_pick_here")) { Task { await goHere() } }
                }
                if !found.isEmpty {
                    VStack(spacing: 0) {
                        ForEach(Array(found.enumerated()), id: \.element.name) { i, place in
                            if i > 0 { RowRule() }
                            Button { choose(place) } label: {
                                Text(place.name).font(.system(size: 15)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                                    .frame(maxWidth: .infinity, minHeight: 48, alignment: .leading).contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 16).padding(.vertical, 4).floatingCard()
                }
                Spacer(minLength: 0)
                VStack(alignment: .leading, spacing: 10) {
                    Text(L("sb_where")).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                    Text(L(notFound ? "map_pick_none" : zoom >= Self.preciseZoom ? "map_pick_move" : "sb_zoom_in")).font(.system(size: 13.5))
                        .foregroundStyle(notFound ? Cumbre.bad : Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                    WeightedRow(spacing: 8) {
                        WideButton(L("common_cancel"), look: .soft) { dismiss() }.rowWeight(1)
                        WideButton(L("map_pick_use"), enabled: zoom >= Self.preciseZoom) { onPick(center); dismiss() }.rowWeight(1.4)
                    }
                }
                .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
            }
            .padding(Floating.side)
        }
    }

    private func go(_ c: CLLocationCoordinate2D, zoom: Double) {
        focusZoom = zoom
        focus = c
        focusToken += 1
    }

    private func search() async {
        let asked = query.trimmingCharacters(in: .whitespaces)
        guard !asked.isEmpty else { return }
        focused = false
        let finder = AppDependencies.shared.container.searchPlaces
        var places = (try? await finder.invoke(query: asked)) ?? []
        if places.isEmpty { places = finder.tidy(places: await searchOnDevice(asked)) }
        // Mientras contestaba se ha escrito otra cosa.
        guard asked == query.trimmingCharacters(in: .whitespaces) else { return }
        notFound = places.isEmpty
        if places.count == 1 { choose(places[0]) } else { found = places }
    }

    private func choose(_ place: FoundPlace) {
        found = []
        go(CLLocationCoordinate2D(latitude: place.lat, longitude: place.lon), zoom: 14)
    }

    /// Fuera de España el servidor no busca: lo hace el móvil.
    private func searchOnDevice(_ asked: String) async -> [FoundPlace] {
        let request = MKLocalSearch.Request()
        request.naturalLanguageQuery = asked
        return ((try? await MKLocalSearch(request: request).start().mapItems) ?? []).map { item in
            let p = item.placemark
            let name = [item.name, p.locality, p.administrativeArea, p.country].compactMap { $0 }.joined(separator: ", ")
            return FoundPlace(name: name, lat: p.coordinate.latitude, lon: p.coordinate.longitude)
        }
    }

    private func goHere() async {
        if let here = await OneShotPosition.current() { go(here, zoom: 17) }
    }
}

/// Posición actual pidiendo el permiso si hace falta; nil si se niega o no llega en 8 s.
enum OneShotPosition {
    static func current() async -> CLLocationCoordinate2D? {
        let bridge = AppDependencies.shared.locationBridge
        if !bridge.hasPermission() {
            if bridge.isDeniedOrRestricted() { return nil }
            bridge.requestPermission()
            for _ in 0..<60 where !bridge.hasPermission() {
                try? await Task.sleep(for: .milliseconds(500))
                if bridge.isDeniedOrRestricted() { return nil }
            }
            guard bridge.hasPermission() else { return nil }
        }
        let location: Shared.UserLocation? = await AsyncTimeout.run(8) {
            await withCheckedContinuation { (cont: CheckedContinuation<Shared.UserLocation?, Never>) in
                bridge.current { cont.resume(returning: $0) }
            }
        }
        return location.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
    }
}
