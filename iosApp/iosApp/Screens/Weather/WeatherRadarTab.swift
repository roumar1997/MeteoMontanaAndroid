import SwiftUI
import Shared

/// Adónde se va desde Tiempo y Radar.
enum WeatherRoute: Hashable {
    case school(String)
    case stone(school: String, id: String)

    @MainActor @ViewBuilder var screen: some View {
        switch self {
        case .school(let id): SchoolDetailLoaderView(schoolId: id)
        case .stone(let school, let id): SchoolDetailLoaderView(schoolId: school, openVia: id)
        }
    }
}

/// Primera pestaña: Tiempo y Radar, cada uno con su mapa. Los dos siguen vivos al cambiar (el radar desde que se abre por primera
/// vez), así que volver no recarga ni parpadea. Gemela de `WeatherRadarTab.kt`.
struct WeatherRadarTab: View {
    @State private var radar = false
    @State private var radarOpened = false
    /// La pestaña está a la vista y sin nada encima.
    @State private var onScreen = false
    @State private var route: WeatherRoute?

    var body: some View {
        NavigationStack {
            ZStack {
                WeatherScreen(visible: onScreen && !radar, route: $route) { header }
                    .guideHost("weather").layer(shown: !radar)
                if radarOpened { RadarScreen(visible: onScreen && radar, route: $route) { header }.layer(shown: radar) }
            }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(item: $route) { $0.screen }
            .onAppear { onScreen = true }
            .onDisappear { onScreen = false }
        }
        .onTabReselect(.weather) { route = nil }
        .onChange(of: radar) { _, now in if now { radarOpened = true } }
    }

    private var header: some View {
        HStack(spacing: 6) {
            FloatingSegmented(segments: [FloatingSegment(false, L("weather_toggle_weather")), FloatingSegment(true, L("weather_toggle_radar"))], selected: radar) { radar = $0 }
                .guideTarget("weather.toggle", when: !radar)
            GuideHelpButton(topicKey: "weather").buttonStyle(.plain).font(.system(size: 18)).foregroundStyle(Cumbre.ink2)
                .frame(width: Floating.controlHeight, height: Floating.controlHeight).floatingBar()
        }
        .padding(.horizontal, Floating.side)
    }
}

private extension View {
    /// Una de las dos capas: la que no se ve tampoco se toca ni la lee el lector de pantalla.
    func layer(shown: Bool) -> some View {
        opacity(shown ? 1 : 0).zIndex(shown ? 1 : 0).allowsHitTesting(shown).accessibilityHidden(!shown)
    }
}

/// El alto de una pieza, cuando cambia de verdad.
extension View {
    func onHeight(_ change: @escaping (CGFloat) -> Void) -> some View {
        background(GeometryReader { g in
            Color.clear.onAppear { change(g.size.height) }.onChange(of: g.size.height) { old, now in if abs(old - now) > 0.5 { change(now) } }
        })
    }
}
