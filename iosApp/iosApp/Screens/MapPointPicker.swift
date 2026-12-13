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

    init(start: CLLocationCoordinate2D?, onPick: @escaping (CLLocationCoordinate2D) -> Void) {
        self.start = start
        self.onPick = onPick
        _center = State(initialValue: start ?? CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7))
    }

    var body: some View {
        ZStack {
            MapLibreView(center: start ?? CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7),
                         zoom: start == nil ? 5 : 16,
                         style: .satellite,
                         onCameraChange: { c, _ in center = c },
                         focusCoordinate: focus, focusZoom: focusZoom, focusToken: focusToken)
                .ignoresSafeArea()

            // La punta del pin marca el centro exacto.
            Image(systemName: "mappin")
                .font(.system(size: 40, weight: .bold))
                .foregroundStyle(Cumbre.terra)
                .offset(y: -20)
                .ignoresSafeArea()
                .allowsHitTesting(false)

            VStack(spacing: 8) {
                searchBar
                Text(notFound ? L("No encuentro ese sitio") : L("Mueve el mapa hasta poner el pin en la piedra"))
                    .font(.system(size: 13)).foregroundStyle(Cumbre.ink)
                    .padding(.horizontal, 14).padding(.vertical, 6)
                    .background(Cumbre.cardBg, in: Capsule())
                Spacer()
                HStack {
                    Spacer()
                    Button { Task { await goHere() } } label: {
                        Image(systemName: "location.fill").foregroundStyle(Cumbre.terra)
                            .frame(width: 48, height: 48).background(Cumbre.cardBg, in: Circle())
                    }.buttonStyle(.plain).accessibilityLabel(L("Estoy aquí"))
                }
                Button { onPick(center); dismiss() } label: {
                    Text(L("USAR ESTE PUNTO")).font(Cumbre.mono(13, .bold)).tracking(0.8)
                        .foregroundStyle(.white).frame(maxWidth: .infinity).padding(.vertical, 16)
                        .background(Cumbre.terra, in: Capsule())
                }.buttonStyle(.plain)
            }
            .padding(16)
        }
    }

    private var searchBar: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Cumbre.terra)
            TextField(L("Busca un pueblo o un lugar"), text: $query)
                .foregroundStyle(Cumbre.ink)
                .submitLabel(.search)
                .autocorrectionDisabled()
                .onSubmit { Task { await search() } }
                .onChange(of: query) { _, _ in notFound = false }
            Button { dismiss() } label: {
                Image(systemName: "xmark").foregroundStyle(Cumbre.ink2).frame(width: 32, height: 32)
            }.buttonStyle(.plain)
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
        .background(Cumbre.cardBg, in: Capsule())
    }

    private func go(_ c: CLLocationCoordinate2D, zoom: Double) {
        focusZoom = zoom
        focus = c
        focusToken += 1
    }

    private func search() async {
        let request = MKLocalSearch.Request()
        request.naturalLanguageQuery = query
        let found = try? await MKLocalSearch(request: request).start().mapItems.first
        notFound = found == nil
        if let c = found?.placemark.coordinate { go(c, zoom: 14) }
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
