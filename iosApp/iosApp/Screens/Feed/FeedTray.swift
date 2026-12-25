import Shared
import SwiftUI

/// Cuánto se ha escondido el título del Feed. Va aparte para que al deslizar solo se repinte la cabecera, no la lista.
@MainActor
private final class FeedScroll: ObservableObject {
    @Published private(set) var hidden: CGFloat = 0
    var titleHeight: CGFloat = 0 { didSet { update() } }
    /// Dónde acaba la cabecera desplegada y dónde empieza la lista, en la pantalla.
    var headerBottom: CGFloat = 0 { didSet { update() } }
    var listTop: CGFloat = 0 { didSet { update() } }

    private func update() {
        let now = min(max(headerBottom - listTop, 0), titleHeight)
        if abs(now - hidden) > 0.4 || (now != hidden && (now == 0 || now == titleHeight)) { hidden = now }
    }
}

/// La lista del Feed con su cabecera: al bajar, el título se esconde y se queda solo el selector de vistas. Gemela de `FeedTray.kt`.
struct FeedTray<Content: View>: View {
    let tab: FeedTab
    let filter: FeedFilter
    /// Se está viendo esta: las otras vistas siguen debajo con su sitio en la lista.
    let visible: Bool
    let onTab: (FeedTab) -> Void
    let onFilter: () -> Void
    let onRefresh: () async -> Void
    @ViewBuilder let content: () -> Content
    @StateObject private var scroll = FeedScroll()

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 12) { content() }
                    .padding(.horizontal, Floating.side).padding(.top, 4).padding(.bottom, Floating.side)
                    .background(GeometryReader { g in
                        let top = g.frame(in: .global).minY
                        Color.clear.onAppear { scroll.listTop = top }.onChange(of: top) { _, y in scroll.listTop = y }
                    })
                    .id("feed")
            }
            .refreshable { await Task { await onRefresh() }.value }
            .safeAreaInset(edge: .top, spacing: 0) {
                FeedHeader(tab: tab, filter: filter, visible: visible, onTab: onTab, onFilter: onFilter, scroll: scroll)
            }
            .onTabReselect(.feed) { if visible { withAnimation { proxy.scrollTo("feed", anchor: .top) } } }
        }
        .background(Cumbre.bg.ignoresSafeArea())
    }
}

private struct FeedHeader: View {
    let tab: FeedTab
    let filter: FeedFilter
    let visible: Bool
    let onTab: (FeedTab) -> Void
    let onFilter: () -> Void
    @ObservedObject var scroll: FeedScroll
    @State private var height: CGFloat = 0
    private let fade: CGFloat = 26

    private var titleOpacity: Double {
        guard scroll.titleHeight > 0 else { return 1 }
        return max(0, 1 - Double(scroll.hidden) / (Double(scroll.titleHeight) * 0.7))
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 4) {
                Text(L("feed_title")).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                    .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
                if tab != .ranking { FloatingPill(filter.label(all: "fd_show_all"), active: filter != .all, trailing: "chevron.down", action: onFilter) }
                GuideHelpButton(topicKey: "community").buttonStyle(.plain).font(.system(size: 19)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44)
            }
            .padding(.leading, 16).padding(.trailing, 6).padding(.vertical, 2)
            .background(GeometryReader { g in Color.clear.onAppear { scroll.titleHeight = g.size.height }.onChange(of: g.size.height) { _, h in scroll.titleHeight = h } })
            .opacity(titleOpacity)
            .offset(y: -scroll.hidden)
            .allowsHitTesting(scroll.hidden < 8)
            FloatingSegmented(segments: FeedTab.allCases.map { FloatingSegment($0, L($0.label), icon: $0 == .ranking ? "trophy" : nil, guide: visible && $0 == .ranking ? "community.ranking" : nil) },
                              selected: tab, onSelect: onTab)
                .guideTarget("community.tabs", when: visible)
                .padding(.horizontal, Floating.side).padding(.bottom, 6).offset(y: -scroll.hidden)
        }
        .background(alignment: .top) { paper }
        .background(GeometryReader { g in
            let f = g.frame(in: .global)
            Color.clear.onAppear { measure(f) }.onChange(of: f) { _, f in measure(f) }
        })
    }

    private func measure(_ f: CGRect) { scroll.headerBottom = f.maxY; if abs(height - f.height) > 0.5 { height = f.height } }

    /// Opaco hasta la mitad del selector y, desde ahí, se deshace: las fotos pasan por detrás sin cortarse de golpe.
    private var paper: some View {
        let over: CGFloat = 200
        return VStack(spacing: 0) {
            Cumbre.bg.frame(height: max(0, height - scroll.hidden - fade) + over)
            LinearGradient(colors: [Cumbre.bg, Cumbre.bg.opacity(0)], startPoint: .top, endPoint: .bottom).frame(height: fade)
        }
        .offset(y: -over).allowsHitTesting(false)
    }
}
