import SwiftUI
import CoreLocation
import Shared

/// El mapa entero con la lluvia de AEMET encima y, abajo, el mando para pasar las horas de hoy o de ayer. Gemela de
/// `RadarScreen.kt`.
struct RadarScreen<Header: View>: View {
    let visible: Bool
    @Binding var route: WeatherRoute?
    @ViewBuilder let header: () -> Header

    @StateObject private var vm = RadarModel()
    @StateObject private var map = PinMapState()
    @State private var me: UserLocation?
    @State private var showSchools = true
    @State private var strength = 1.0
    @State private var tuning = false
    @State private var school: School?
    @State private var expanded = true
    @State private var top: CGFloat = 0
    @State private var card: CGFloat = 0

    @Environment(\.tabBarInset) private var tabBar

    var body: some View {
        GeometryReader { geo in
            let safeTop = geo.safeAreaInsets.top, bottom = max(tabBar, geo.safeAreaInsets.bottom)
            let covered = bottom - geo.safeAreaInsets.bottom
            ZStack(alignment: .top) {
                radarMap(PinMapPadding(top: safeTop + top, bottom: bottom + card, sides: 6)).ignoresSafeArea()
                StatusBarShade(height: safeTop).ignoresSafeArea()
                VStack(alignment: .trailing, spacing: 8) {
                    header().padding(.top, 6).onHeight { top = $0 + 8 }
                    HStack(alignment: .top, spacing: 8) {
                        if tuning { strengthPanel }
                        controls
                    }
                    .padding(.trailing, 10)
                }
                VStack(spacing: Floating.gap) {
                    if let school { schoolCard(school) }
                    RadarPlayer(vm: vm, expanded: $expanded)
                }
                .onHeight { card = $0 + Floating.gap }
                .padding(.horizontal, Floating.side).padding(.bottom, Floating.gap + covered)
                .frame(maxHeight: .infinity, alignment: .bottom)
            }
        }
        .modifier(BubbleRoom(on: visible, lift: card))
        .onTabReselect(.weather) { map.home() }
        .onChange(of: visible, initial: true) { _, now in
            if now { vm.refresh(); Task { await locate() } } else { vm.stop() }
        }
    }

    private func locate() async {
        guard AppDependencies.shared.locationBridge.hasPermission() else { return }
        if let at = (try? await AppDependencies.shared.container.locationProvider?.current()) ?? nil { me = at }
    }

    private func radarMap(_ padding: PinMapPadding) -> some View {
        PinMap(pins: showSchools ? WeatherPins.radar(vm.onMap) : [], paint: WeatherPins.paint, state: map,
               user: me.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) },
               frame: top > 0 && card > 0 ? WeatherFrames.shared.spain : nil, frameKey: "spain", padding: padding,
               raster: vm.bounds.map { MapRaster(bounds: $0, image: vm.current?.image, opacity: strength) },
               onSelect: { id in school = vm.onMap.schools.first { $0.id == id } }, onTapEmpty: { school = nil; tuning = false })
    }

    private var controls: some View {
        var list = [
            MapControl(icon: "square.3.layers.3d", label: L("fl_map_layers")) { map.satellite.toggle() },
            MapControl(icon: "mappin", label: L("rt_show_schools"), tint: showSchools ? Cumbre.terra : Cumbre.ink) { showSchools.toggle(); school = nil },
            MapControl(icon: "drop", label: L("rt_rain_strength"), tint: Cumbre.rain) { tuning.toggle() }
        ]
        if let me { list.append(MapControl(icon: "location", label: L("fl_my_location"), tint: Cumbre.rain) { map.flyTo(lat: me.lat, lon: me.lon, minZoom: 9) }) }
        return FloatingMapControls(controls: list)
    }

    /// Cuánto se ve la lluvia sobre el mapa.
    private var strengthPanel: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("\(L("rt_rain_strength")) · \(Int((strength * 100).rounded()))\u{A0}%").font(.system(size: 12.5, weight: .medium)).foregroundStyle(Cumbre.ink2)
            Slider(value: $strength, in: 0.2...1).tint(Cumbre.terraFill).accessibilityLabel(L("rt_rain_strength"))
        }
        .padding(.horizontal, 14).padding(.vertical, 10).frame(width: 200).floatingCard()
    }

    private func schoolCard(_ s: School) -> some View {
        HStack(spacing: 6) {
            VStack(alignment: .leading, spacing: 1) {
                Text(s.name).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
                if let region = s.region { Text(region).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            FloatingPill(L("rt_open_school"), active: true) { route = .school(s.id) }
            FloatingHeaderIcon(icon: "xmark", label: L("common_close")) { school = nil }.frame(width: 44)
        }
        .padding(.leading, 14).padding(.trailing, 4).padding(.vertical, 6).floatingCard()
    }
}
