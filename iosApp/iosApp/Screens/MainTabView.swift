import Shared
import SwiftUI

// Las cinco pestañas y la cápsula flotante de abajo. Réplica de MainScreen.kt de Android.
struct MainTabView: View {
    @State private var tab: MainTab = .schools
    /// Sube al pulsar "Feed" estando YA en esa pestaña: la pantalla lo escucha para volver arriba del todo.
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
        .safeAreaInset(edge: .top, spacing: 0) { OfflineStrip() }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    @ViewBuilder private func screen(_ t: MainTab) -> some View {
        switch t {
        case .weather: WeatherRadarTab()
        case .feed: FeedView()
        case .schools: SchoolListView()
        case .meetups: MeetupsView()
        case .profile: AccountView(showClose: false)
        }
    }
}

/// Franja de arriba, en cualquier pestaña, mientras no hay conexión. Gemela de `NetworkBanner` (Android).
private struct OfflineStrip: View {
    @State private var online = true

    var body: some View {
        ZStack {
            if !online {
                Text(L("network_banner_v2_sin_conexion_usando_datos_guardados")).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.bad)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 16).padding(.vertical, 6)
                    .background(Cumbre.bad.opacity(0.12)).background(Cumbre.bg)
            }
        }
        .task {
            guard let monitor = AppDependencies.shared.container.networkMonitor else { return }
            for await now in monitor.isOnline { online = now.boolValue }
        }
    }
}
