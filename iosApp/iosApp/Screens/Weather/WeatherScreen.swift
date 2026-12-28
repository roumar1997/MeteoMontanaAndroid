import SwiftUI
import CoreLocation
import Shared

/// Tiempo: el mapa detrás, el sitio elegido arriba y su previsión en la tarjeta. Tocar una escuela del mapa la elige. Gemela de
/// `WeatherScreen.kt`.
struct WeatherScreen<Header: View>: View {
    /// La pestaña está a la vista; al volver a ella se refresca sin perder lo elegido.
    let visible: Bool
    @Binding var route: WeatherRoute?
    @ViewBuilder let header: () -> Header

    @StateObject private var vm = WeatherModel()
    @StateObject private var map = PinMapState()
    @State private var stage = TodayStage.hours
    @State private var top: CGFloat = 0
    @State private var card: CGFloat = 0
    @State private var day: DayPick?
    @Environment(\.scenePhase) private var phase

    @Environment(\.tabBarInset) private var tabBar

    var body: some View {
        GeometryReader { geo in
            let safeTop = geo.safeAreaInsets.top, bottom = max(tabBar, geo.safeAreaInsets.bottom)
            let covered = bottom - geo.safeAreaInsets.bottom
            ZStack(alignment: .top) {
                weatherMap(PinMapPadding(top: safeTop + top, bottom: bottom + card, sides: PinMapPadding.besideButtons)).ignoresSafeArea()
                StatusBarShade(height: safeTop).ignoresSafeArea()
                VStack(alignment: .trailing, spacing: 8) {
                    VStack(spacing: Floating.gap) {
                        header()
                        PlaceChips(vm: vm)
                    }
                    .padding(.top, 6).onHeight { top = $0 + 8 }
                    if stage != .full { controls.padding(.trailing, 10) }
                }
                WeatherCard(vm: vm, stage: $stage, maxHeight: max(160, geo.size.height - covered - top - Floating.gap), onDay: { pick($0) }, onSchool: { route = .school($0) })
                    .onHeight { card = $0 + Floating.gap }
                    .padding(.horizontal, Floating.side).padding(.bottom, Floating.gap + covered)
                    .frame(maxHeight: .infinity, alignment: .bottom)
            }
        }
        .modifier(BubbleRoom(on: visible, lift: card, hidden: stage == .full))
        .sheet(item: $day) { DayDetailView(forecast: $0.forecast, place: $0.place, start: $0.index).risen() }
        .onChange(of: visible, initial: true) { _, now in if now { vm.refresh() } }
        // Al volver de Ajustes o de contestar al permiso, se mira otra vez.
        .onChange(of: phase) { _, now in if now == .active, visible { vm.refresh() } }
        .onTabReselect(.weather) { withAnimation(.easeInOut(duration: 0.22)) { stage = .hours }; map.home() }
    }

    private func pick(_ index: Int) {
        if let f = vm.forecast { day = DayPick(forecast: f, place: vm.place?.name, index: index) }
    }

    private func weatherMap(_ padding: PinMapPadding) -> some View {
        let school = vm.place.flatMap { p in vm.onMap.schools.first { $0.id == p.id } }
        let frame: GeoFrame? = vm.place == nil
            ? vm.me.map { WeatherFrames.shared.aroundMe(lat: $0.lat, lon: $0.lon) }
            : school.map { WeatherFrames.shared.aroundSchool(lat: $0.lat, lon: $0.lon, stones: vm.stones) }
        return PinMap(pins: WeatherPins.weather(vm.onMap.withScoreOf(id: vm.place?.id, forecast: vm.forecast), stones: vm.stones, selected: vm.place?.id), paint: WeatherPins.paint, state: map,
                      user: vm.me.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) },
                      frame: top > 0 && card > 0 ? frame : nil, frameKey: "\(vm.picks)|\(vm.place?.id ?? "")|\(vm.place != nil && !vm.stones.isEmpty)", padding: padding,
                      onSelect: tapped)
    }

    private func tapped(_ pin: String) {
        if let stone = WeatherPins.stoneId(pin) {
            if let place = vm.place { route = .stone(school: place.id, id: stone) }
        } else if let s = vm.onMap.schools.first(where: { $0.id == pin }) { vm.choose(WeatherPlace(id: s.id, name: s.name)) }
    }

    private var controls: some View {
        FloatingMapControls(controls: [
            MapControl(icon: "plus", label: L("rt_zoom_in")) { map.zoomBy(1) },
            MapControl(icon: "minus", label: L("rt_zoom_out")) { map.zoomBy(-1) },
            MapControl(icon: "location", label: L("fl_my_location"), tint: Cumbre.rain) {
                vm.choose(nil)
                if vm.me == nil { vm.askPermission() }
            }
        ])
    }
}

private struct DayPick: Identifiable {
    let id = UUID()
    let forecast: Forecast
    let place: String?
    let index: Int
}

/// La burbuja de Cumbri, encima de la tarjeta. Solo manda la capa que se está viendo: Tiempo y Radar están vivos a la vez.
struct BubbleRoom: ViewModifier {
    let on: Bool
    let lift: CGFloat
    var hidden = false
    func body(content: Content) -> some View {
        content.background { if on { Color.clear.assistantRoom(lift: lift, hidden: hidden) } }
    }
}

/// «Tu ubicación» y las favoritas.
private struct PlaceChips: View {
    @ObservedObject var vm: WeatherModel

    var body: some View {
        // Elegida en el mapa y sin ser favorita: también sale, para que se vea qué se está mirando.
        let own = vm.favorites.map { WeatherPlace(id: $0.id, name: $0.name) }
        let places = own + [vm.place].compactMap { $0 }.filter { p in !own.contains { $0.id == p.id } }
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    FloatingPill(L("weather_your_location"), active: vm.place == nil, leading: "location", minHeight: 36) { vm.choose(nil) }.id("")
                    ForEach(places, id: \.id) { p in FloatingPill(p.name, active: p.id == vm.place?.id, minHeight: 36) { vm.choose(p) }.id(p.id) }
                }
                .padding(.horizontal, Floating.side).padding(.vertical, 3)
            }
            .onChange(of: vm.place?.id) { _, id in withAnimation { proxy.scrollTo(id ?? "", anchor: .center) } }
        }
        .guideTarget("weather.chips")
    }
}
