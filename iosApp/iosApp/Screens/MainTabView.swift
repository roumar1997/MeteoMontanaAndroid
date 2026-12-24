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
