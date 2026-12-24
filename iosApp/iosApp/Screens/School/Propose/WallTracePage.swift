import CoreLocation
import SwiftUI

/// Trazar el muro sobre el mapa entero: cada toque añade un punto. Se empieza de cero; si se cancela, queda el que había.
struct WallTracePage: View {
    let center: CLLocationCoordinate2D
    /// Las otras piedras y mi ubicación, para orientarse.
    let context: [CumbreMarker]
    let onDone: ([CLLocationCoordinate2D]) -> Void
    @State private var points: [CLLocationCoordinate2D] = []
    @State private var satellite = true
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let terra = UIColor(Cumbre.terra)
        let dots = points.enumerated().map { i, p in CumbreMarker(id: "pt\(i)", coordinate: p, title: "\(i + 1)", kind: .cluster, color: terra, score: i + 1) }
        GeometryReader { geo in
            ZStack {
                MapLibreView(center: center, zoom: 17, markers: context + dots, style: satellite ? .satellite : .topo, onMapTap: { points.append($0) },
                             polylines: points.count < 2 ? [] : [CumbrePolyline(id: "trace", coordinates: points, color: terra, width: 5)])
                    .ignoresSafeArea()
                StatusBarShade(height: geo.safeAreaInsets.top).ignoresSafeArea(edges: .top).frame(maxHeight: .infinity, alignment: .top)
                FloatingMapControls(controls: [MapControl(icon: "square.3.layers.3d", label: L("fl_map_layers")) { satellite.toggle() }])
                    .padding(Floating.side).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topTrailing)
                card.padding(.horizontal, Floating.side).padding(.bottom, Floating.gap).frame(maxHeight: .infinity, alignment: .bottom)
            }
        }
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(L("pr_trace_title")).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                    Text(points.count < 2 ? L("pr_trace_note") : LP("pr_points", points.count)).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if !points.isEmpty { FloatingRoundButton(icon: "arrow.uturn.backward", label: L("pr_undo")) { points.removeLast() } }
            }
            WeightedRow(spacing: 8) {
                WideButton(L("common_cancel"), look: .soft) { dismiss() }.rowWeight(1)
                WideButton(L("pr_done"), enabled: points.count >= 2) { onDone(points); dismiss() }.rowWeight(1.4)
            }
        }
        .padding(14).floatingCard()
    }
}
