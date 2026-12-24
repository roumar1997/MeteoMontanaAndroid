import SwiftUI

// Las cinco pestañas y la cápsula flotante de abajo. Réplica de MainScreen.kt de Android.
struct MainTabView: View {
    @State private var tab: MainTab = .schools
    /// Sube al pulsar "Feed" estando YA en esa pestaña: la pantalla lo escucha para volver arriba del todo.
    @State private var feedScrollToTopSignal = 0
    /// Una escuela pedida desde el asistente: salta a la pestaña Escuelas, que la abre.
    @ObservedObject private var router = ShareLinkRouter.shared
    @ObservedObject private var chrome = AppChrome.shared

    init() {
        // La barra del sistema no se usa: la cápsula va encima. Se conserva TabView porque avisa a cada pantalla de
        // cuándo se ve (`onAppear`) y no la destruye.
        UITabBar.appearance().isHidden = true
    }

    var body: some View {
        TabView(selection: $tab) {
            ForEach(MainTab.allCases) { t in
                screen(t)
                    .toolbar(.hidden, for: .tabBar)
                    .safeAreaInset(edge: .bottom, spacing: 0) { Color.clear.frame(height: chrome.hideTabBar ? 0 : MainTabBar.height) }
                    .tag(t)
            }
        }
        .tint(Cumbre.terra)
        .onChange(of: router.tabSchoolRequest?.id) { _, id in
            if id != nil { tab = .schools }
        }
        .overlay(alignment: .bottom) {
            if !chrome.hideTabBar {
                MainTabBar(selected: tab) { t in
                    if t == tab { chrome.reselected.send(t) }
                    if t == .feed && tab == .feed { feedScrollToTopSignal += 1 }
                    tab = t
                }
            }
        }
        // Burbuja del asistente, encima de la cápsula y de lo que cada pantalla ponga justo sobre ella.
        .overlay(alignment: .bottomTrailing) {
            if !chrome.hideAssistant && !chrome.hideTabBar {
                AssistantBubble().padding(.trailing, 14).padding(.bottom, MainTabBar.height + 8 + chrome.bubbleLift)
            }
        }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    @ViewBuilder private func screen(_ t: MainTab) -> some View {
        switch t {
        case .weather: WeatherRadarTab()
        case .feed: FeedView(scrollToTopSignal: feedScrollToTopSignal)
        case .schools: SchoolListView()
        case .meetups: MeetupsView()
        case .profile: AccountView(showClose: false)
        }
    }
}

/// Primera pestaña: Radar (por defecto) + Tiempo, con conmutador
/// TIEMPO ⇄ RADAR. Las dos capas quedan compuestas (keep-alive, mismo truco
/// zIndex/alpha que Android) → alternar no recrea el mapa del radar.
struct WeatherRadarTab: View {
    /// true = Radar visible — ES la vista por defecto (la pestaña se llama Radar).
    @State private var showRadar = true

    var body: some View {
        ZStack {
            // ── Capa TIEMPO ──
            VStack(spacing: 0) {
                WeatherRadarToggle(showRadar: false) { showRadar = $0 }
                    .padding(.top, 8)
                    .guideTarget("weather.toggle")
                WeatherView()
            }
            .guideHost("weather")
            .opacity(showRadar ? 0 : 1)
            .zIndex(showRadar ? 0 : 1)
            .allowsHitTesting(!showRadar)

            // ── Capa RADAR (mapa a pantalla completa) ──
            ZStack(alignment: .top) {
                // El rótulo "Lluvia en directo" baja 48pt para no quedar
                // debajo del conmutador flotante (paridad Android).
                RadarView(titleTopInset: 48)
                WeatherRadarToggle(showRadar: true) { showRadar = $0 }
                    .padding(.top, 8)
            }
            .opacity(showRadar ? 1 : 0)
            .zIndex(showRadar ? 1 : 0)
            .allowsHitTesting(showRadar)
        }
    }
}

/// Conmutador TIEMPO ⇄ RADAR (segmented estilo Cumbre: cápsula con borde
/// Rule, segmento activo Terra) — espejo de WeatherRadarToggle de MainScreen.kt.
struct WeatherRadarToggle: View {
    let showRadar: Bool
    let onSelect: (_ radar: Bool) -> Void

    var body: some View {
        HStack(spacing: 0) {
            segment(L("TIEMPO"), active: !showRadar) { onSelect(false) }
            segment(L("RADAR"), active: showRadar) { onSelect(true) }
        }
        .background(Cumbre.bg.opacity(0.95))
        .clipShape(Capsule())
        .overlay(Capsule().stroke(Cumbre.rule, lineWidth: 1))
    }

    private func segment(_ label: String, active: Bool,
                         action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(Cumbre.mono(10, .bold)).tracking(1.8)
                .foregroundStyle(active ? .white : Cumbre.ink3)
                .padding(.horizontal, 18).padding(.vertical, 9)
                .background(active ? Cumbre.terra : Color.clear, in: Capsule())
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
