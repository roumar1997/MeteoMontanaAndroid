import SwiftUI
import Shared

/// Cómo se abre: en su sitio, o ya en Estadísticas (y en ellas, por el rocódromo).
struct ProfileOpening: Equatable { var stats = false; var gym = false }

/// El perfil, el mío o el de otra persona: detrás, el mapa de dónde ha escalado; encima, quién es y sus tarjetas. En
/// Estadísticas la tarjeta se desliza por encima del mapa. Gemela de `ProfilePage.kt`.
struct ProfilePage<Bar: View>: View {
    private enum Tab { case summary, stats }

    let m: ProfilePageData
    let go: (ProfileRoute) -> Void
    let refresh: () async -> Void
    let onPhotoChanged: () -> Void
    @ViewBuilder let bar: () -> Bar

    @StateObject private var map = ProfileMapState()
    @State private var tab: Tab
    @State private var onlyMap = false
    @State private var stats: ProfileStatsChoice
    @State private var barHeight: CGFloat = 0
    @State private var headHeight: CGFloat = 0
    @State private var cardsHeight: CGFloat = 0
    @Environment(\.tabBarInset) private var tabBar

    /// Por debajo de esto el mapa no se ve: la página entera se desliza.
    private let minMap: CGFloat = 120
    private let topId = "profile-top"

    init(_ m: ProfilePageData, opening: ProfileOpening = ProfileOpening(), go: @escaping (ProfileRoute) -> Void, refresh: @escaping () async -> Void,
         onPhotoChanged: @escaping () -> Void = {}, @ViewBuilder bar: @escaping () -> Bar) {
        self.m = m; self.go = go; self.refresh = refresh; self.onPhotoChanged = onPhotoChanged; self.bar = bar
        _tab = State(initialValue: opening.stats ? .stats : .summary)
        _stats = State(initialValue: ProfileStatsChoice(gym: opening.gym))
    }

    private var summary: Bool { tab == .summary || m.person.locked }

    var body: some View {
        GeometryReader { outer in
            let safeTop = outer.safeAreaInsets.top
            let full = outer.size.height + safeTop + outer.safeAreaInsets.bottom
            let bottom = max(tabBar, outer.safeAreaInsets.bottom)
            let measured = headHeight > 0 && cardsHeight > 0
            let free = full - bottom - barHeight - headHeight - cardsHeight
            let cramped = summary && !onlyMap && measured && free < minMap
            // Sin sitio para todo, el mapa se encuadra en la franja que se ve antes de deslizar.
            let covered = cramped ? max(0, full - barHeight - headHeight - minMap) : bottom + cardsHeight
            ZStack(alignment: .top) {
                // El mapa va suelto, como en las demás pantallas: dentro del lector de posición se quedaba sin la franja de abajo.
                ProfileMap(schools: m.journal.climbed, state: map, size: CGSize(width: outer.size.width, height: full), top: barHeight + headHeight, bottom: covered, ready: summary && measured)
                    .ignoresSafeArea()
                StatusBarShade(height: safeTop).ignoresSafeArea(edges: .top)
                ScrollViewReader { scroller in
                    VStack(spacing: 0) {
                        // La barra de iconos se queda quieta: lo que se desliza es lo de debajo.
                        bar().padding(.horizontal, Floating.side).padding(.top, safeTop + 6).readHeight { barHeight = $0 }
                        if summary { summaryBody(cramped: cramped, bottom: bottom) } else { statsBody(bottom: bottom) }
                    }
                    .frame(height: full, alignment: .top)
                    .onTabReselect(.profile) {
                        withAnimation(.easeInOut(duration: 0.3)) { onlyMap = false; scroller.scrollTo(topId, anchor: .top) }
                        map.pins.home()
                    }
                }
                .ignoresSafeArea()
            }
            .assistantRoom(lift: summary && !cramped ? cardsHeight : 0, hidden: !summary || cramped)
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .guideHost("profile")
        .toolbar(.hidden, for: .navigationBar)
        .sheet(item: $map.picked) { picked in
            SchoolsHereSheet(own: m.person.own, uid: m.uid, schools: picked.schools) { leaveSheet($0) }
        }
    }

    /// La hoja se tiene que ir antes de abrir la pantalla.
    private func leaveSheet(_ route: ProfileRoute) {
        map.picked = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { go(route) }
    }

    private var identity: some View { ProfileIdentityCard(person: m.person, rewards: m.rewards, go: go, onPhotoChanged: onPhotoChanged) }

    private var tabs: some View {
        FloatingSegmented(segments: [FloatingSegment(Tab.summary, L("pf_summary")), FloatingSegment(Tab.stats, L("pf_stats"), guide: "profile.stats")],
                          selected: tab) { tab = $0 }
    }

    // MARK: Resumen

    @ViewBuilder private func summaryBody(cramped: Bool, bottom: CGFloat) -> some View {
        if cramped {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 0) {
                    head.id(topId)
                    buttons.frame(height: minMap, alignment: .top)
                    cards
                    Color.clear.frame(height: bottom)
                }
            }
            .refreshable { await Task { await refresh() }.value }
        } else {
            VStack(spacing: 0) {
                head
                buttons
                Spacer(minLength: 0)
                cards
                Color.clear.frame(height: bottom).allowsHitTesting(false)
            }
        }
    }

    private var head: some View {
        VStack(spacing: Floating.gap) {
            if !onlyMap {
                identity
                if !m.person.locked { tabs }
            }
        }
        .padding(.horizontal, Floating.side).padding(.top, Floating.gap).frame(maxWidth: .infinity).readHeight { headHeight = $0 }
    }

    @ViewBuilder private var buttons: some View {
        if !m.person.locked {
            ProfileMapButtons(schools: m.journal.climbed, state: map, onlyMap: onlyMap) { withAnimation(.easeInOut(duration: 0.25)) { onlyMap.toggle() } }
        }
    }

    private var cards: some View {
        VStack(spacing: 7) {
            if m.person.locked {
                LockedCard(blocked: m.person.blocked)
            } else if onlyMap {
                FloatingMiniBar(title: LP(m.person.own ? "pf_map_own" : "pf_map_other", m.journal.climbed.count),
                                subtitle: LP("pf_ascents_rock_count", m.journal.done.count)) { withAnimation(.easeInOut(duration: 0.25)) { onlyMap = false } }
            } else {
                ProfileSummaryCards(m: m, go: go)
            }
        }
        .padding(.horizontal, Floating.side).padding(.bottom, Floating.gap).readHeight { cardsHeight = $0 }
    }

    // MARK: Estadísticas

    private func statsBody(bottom: CGFloat) -> some View {
        ScrollView(showsIndicators: false) {
            LazyVStack(spacing: 0, pinnedViews: [.sectionHeaders]) {
                identity.padding(.bottom, Floating.gap).id(topId)
                // Bajo las pestañas asoma un trozo de mapa.
                Section { ProfileStatsPanel(m: m, ui: $stats, go: go) } header: { tabs.padding(.bottom, 40) }
            }
            .padding(.horizontal, Floating.side).padding(.top, Floating.gap).padding(.bottom, bottom + Floating.gap)
        }
        .refreshable { await Task { await refresh() }.value }
        .modifier(StatsSheets(m: m, ui: $stats, go: go))
    }
}
