import SwiftUI
import UIKit

// Pantalla con el mapa detrás de todo y las tarjetas flotando encima (rediseño «flotante»). Gemelo de `MapTray.kt`.
//
// El mapa y la lista van en UIKit, uno encima del otro: así la lista solo responde desde su primera tarjeta y lo de
// arriba es del mapa, y plegar no vuelve a componer nada (solo mueve capas). Cabecera, controles y barra son SwiftUI.

/// Franjas del mapa tapadas por controles y lista: el encuadre se hace dentro de lo que queda.
struct MapInsets: Equatable { var top: CGFloat = 0; var bottom: CGFloat = 0 }

/// 0 = desplegada, 1 = plegada. Va aparte: al deslizar solo se rehacen los botones del mapa, no la pantalla entera con sus tarjetas.
@MainActor
final class MapTrayFold: ObservableObject { @Published fileprivate(set) var progress: CGFloat = 0 }

/// Estado de la bandeja: si el mapa está solo y qué parte de la lista está creada.
@MainActor
final class MapTrayState: ObservableObject {
    @Published var mapOnly = false
    /// Alto de los controles, medido (cambia con el tamaño de letra y con lo que se despliegue).
    @Published fileprivate(set) var controls: CGFloat = 0
    /// Alto de la tarjeta del punto tocado; 0 hasta medirla.
    @Published fileprivate(set) var cardHeight: CGFloat = 0
    /// Con la tarjeta de un punto abierta el mapa no se desplaza al plegar: el punto se quedaría debajo.
    fileprivate var cardOpen = false
    let fold = MapTrayFold()
    /// Dónde está cada tarjeta dentro de la lista (lo escribe `trayAnchor`).
    fileprivate var anchors: [String: CGFloat] = [:]
    fileprivate weak var scroll: UIScrollView?
    fileprivate var geometry = MapTrayGeometry(controls: 0, window: 0, shrink: 0, pill: 0)
    var measured: Bool { controls > 0 }
    /// Cuántas tarjetas están creadas: crear cientos de golpe dejaba la app sin responder. Crece al acercarse al final.
    @Published private(set) var visibleRows = MapTrayState.page
    private static let page = 12
    private var grownAt: CGFloat = 0
    /// Lo que señala la guía y está dentro de la lista, en coordenadas de su contenido.
    @Published fileprivate var guideRects: [String: CGRect] = [:]

    func resetRows() { visibleRows = Self.page; grownAt = 0 }

    /// Que la tarjeta número `index` esté creada (para poder llevar la lista hasta ella).
    func ensureRow(_ index: Int) { if index >= visibleRows { visibleRows = index + 5 } }

    /// Cerca del final (dos pantallas) → otra tanda. Una sola por cada alto: si no crece, es que no hay más.
    fileprivate func growIfNeeded() {
        guard let s = scroll, s.contentSize.height > s.bounds.height, s.contentSize.height != grownAt,
              s.contentOffset.y + s.bounds.height * 3 > s.contentSize.height else { return }
        grownAt = s.contentSize.height
        DispatchQueue.main.async { self.visibleRows += Self.page }
    }

    /// Dónde se ve ahora `id` en la pantalla.
    fileprivate func onScreen(_ rect: CGRect) -> CGRect {
        rect.offsetBy(dx: 0, dy: geometry.listTop - (scroll?.contentOffset.y ?? 0))
    }

    /// Lleva la tarjeta `id` justo debajo del mapa plegado, con el mapa a la vista.
    func reveal(_ id: String, gap: CGFloat = 14) {
        mapOnly = false
        // Un punto tocado puede acabar de desplegar su tarjeta: se espera a que la lista la haya colocado.
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) { [weak self] in
            guard let self, let y = self.anchors[id] else { return }
            self.move(to: y - self.geometry.clipTop - gap)
        }
    }

    /// Pliega el mapa para dejar sitio a la lista (por ejemplo, al escribir en el buscador).
    func collapse() {
        mapOnly = false
        if let s = scroll, s.contentOffset.y < geometry.travel { move(to: geometry.travel) }
    }

    func scrollToTop(animated: Bool = true) { mapOnly = false; scroll?.setContentOffset(.zero, animated: animated) }

    private func move(to y: CGFloat) {
        guard let s = scroll else { return }
        let limit = max(0, s.contentSize.height + s.contentInset.bottom - s.bounds.height)
        s.setContentOffset(CGPoint(x: 0, y: min(limit, max(0, y))), animated: true)
    }
}

/// Espacio de coordenadas del contenido de la lista.
private let traySpace = "tray-content"

private struct TrayAnchorKey: PreferenceKey {
    static var defaultValue: [String: CGFloat] = [:]
    static func reduce(value: inout [String: CGFloat], nextValue: () -> [String: CGFloat]) { value.merge(nextValue()) { _, new in new } }
}

extension View {
    /// Marca una tarjeta para poder llevar la lista hasta ella (`MapTrayState.reveal`).
    func trayAnchor(_ id: String) -> some View {
        background(GeometryReader { Color.clear.preference(key: TrayAnchorKey.self, value: [id: $0.frame(in: .named(traySpace)).minY]) })
    }
}

/// Rectángulos de la lista que puede señalar una guía. La lista vive en su propio controlador y sus anclas no salen de él.
private struct TrayGuideKey: PreferenceKey {
    static var defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) { value.merge(nextValue()) { _, new in new } }
}

/// Alto de la cápsula de pestañas con el margen del sistema: lo que la bandeja deja libre abajo.
private struct TabBarInsetKey: EnvironmentKey { static let defaultValue: CGFloat = 0 }
extension EnvironmentValues {
    var tabBarInset: CGFloat {
        get { self[TabBarInsetKey.self] }
        set { self[TabBarInsetKey.self] = newValue }
    }
}

struct MapTrayScaffold<Map: View, Controls: View, Header: View, Top: View, Mini: View, Rows: View>: View {
    @ObservedObject var state: MapTrayState
    var onRefresh: (() async -> Void)?
    /// La tarjeta del punto tocado: sale sobre el mapa, sin tapar el punto, y la lista no se mueve (Álvaro, 2026-12-25).
    var card: AnyView?
    /// Se está buscando: la bandeja se queda plegada y el mapa encuadra en la ventana pequeña.
    var folded = false
    /// Se está escribiendo, con el teclado puesto: la lista sube hasta los controles y los botones del mapa se quitan.
    var typing = false
    @ViewBuilder var map: (MapInsets) -> Map
    /// Columna de botones del mapa; recibe si la bandeja está plegada.
    @ViewBuilder var mapControls: (Bool) -> Controls
    /// Cabecera y controles se quedan siempre a la vista (Álvaro, 2026-12-25); al deslizar solo se encoge el mapa.
    @ViewBuilder var header: () -> Header
    @ViewBuilder var controls: () -> Top
    /// Lo que queda de la lista con el mapa solo.
    @ViewBuilder var miniBar: () -> Mini
    @ViewBuilder var rows: () -> Rows
    @Environment(\.tabBarInset) private var tabBar
    @ObservedObject private var guide = GuideStore.shared
    /// Mapa que queda siempre a la vista encima de la tarjeta: cabe el punto elegido con su nombre.
    private let pinRoom: CGFloat = 96
    private let miniBarRoom: CGFloat = 70

    /// Lo que ocupa la tarjeta; 0 si no hay o aún no se ha medido.
    private var cardHeight: CGFloat { card == nil ? 0 : state.cardHeight }

    private func tray(_ height: CGFloat) -> MapTrayGeometry {
        var g = MapTrayGeometry.fitting(height: height, controls: state.controls)
        g.typing = typing
        return g
    }

    var body: some View {
        GeometryReader { outer in
            let safeTop = outer.safeAreaInsets.top
            let full = outer.size.height + safeTop + outer.safeAreaInsets.bottom
            let geometry = tray(full)
            let extra = geometry.shrink / 2
            let bottom = max(tabBar, outer.safeAreaInsets.bottom)
            let cardTop = state.mapOnly
                ? full - bottom - miniBarRoom - Floating.gap - cardHeight
                : geometry.cardTop(cardHeight, minMap: pinRoom, limit: full - bottom - Floating.gap)
            let covered = cardHeight > 0 ? full - cardTop : (state.mapOnly ? bottom + miniBarRoom : max(0, full - state.controls - geometry.window + 40))
            let small = folded && !state.mapOnly && cardHeight == 0 ? geometry.foldedInsets(full: full) : nil
            let insets = MapInsets(top: (small?.top ?? state.controls) + extra, bottom: (small?.bottom ?? covered) + extra)
            ZStack(alignment: .top) {
                MapTrayLayers(state: state, geometry: geometry, bottom: bottom + Floating.bubbleRoom, cardOpen: card != nil, onRefresh: onRefresh, map: map(insets), rows: rows())
                    .ignoresSafeArea()
                TrayTopBar(state: state, fold: state.fold, safeTop: safeTop, cardOpen: card != nil, typing: typing, header: header(), controls: controls(), mapControls: mapControls)
                    .ignoresSafeArea(edges: .top)
                if let card {
                    card
                        .background(GeometryReader { g in Color.clear.preference(key: CardHeightKey.self, value: g.size.height) })
                        .onPreferenceChange(CardHeightKey.self) { h in if abs(h - state.cardHeight) > 1 { state.cardHeight = h.rounded() } }
                        .padding(.horizontal, Floating.side).padding(.top, cardTop)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                        // Hasta medirla no se sabe dónde va.
                        .opacity(cardHeight > 0 ? 1 : 0)
                        .ignoresSafeArea()
                }
                if state.mapOnly {
                    VStack { Spacer(); miniBar() }
                        .padding(.horizontal, Floating.side).padding(.bottom, bottom + 10).ignoresSafeArea(edges: .bottom)
                        .transition(.opacity)
                }
            }
        }
        .preference(key: GuideRectKey.self, value: guide.activeKey == nil ? [:] : state.guideRects.mapValues { state.onScreen($0) })
        .onChange(of: guide.activeKey) { _, key in if key != nil { state.scrollToTop(animated: false); state.objectWillChange.send() } }
        .animation(.easeInOut(duration: 0.2), value: state.mapOnly)
        .assistantRoom(lift: !state.mapOnly ? 0 : (cardHeight > 0 ? miniBarRoom + cardHeight : 66))
    }

}

/// Cabecera, controles y botones del mapa.
private struct TrayTopBar<Header: View, Top: View, Controls: View>: View {
    let state: MapTrayState
    @ObservedObject var fold: MapTrayFold
    let safeTop: CGFloat
    let cardOpen: Bool
    let typing: Bool
    let header: Header
    let controls: Top
    let mapControls: (Bool) -> Controls

    var body: some View {
        VStack(alignment: .trailing, spacing: 6) {
            VStack(spacing: 0) {
                header.padding(.bottom, Floating.gap)
                controls
            }
            .padding(.horizontal, Floating.side).padding(.top, safeTop + 6)
            .background(GeometryReader { g in
                Color.clear.preference(key: ControlsHeightKey.self, value: g.size.height)
            })
            // Con la tarjeta de un punto tampoco caben los tres botones.
            if !typing { mapControls(!state.mapOnly && (cardOpen || fold.progress > 0.25)).padding(.trailing, 10) }
        }
        .frame(maxWidth: .infinity)
        .background(alignment: .top) { StatusBarShade(height: safeTop) }
        .onPreferenceChange(ControlsHeightKey.self) { h in if abs(h - state.controls) > 1 { state.controls = h.rounded() } }
    }
}

private struct ControlsHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

private struct RowsHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

private struct CardHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

/// Velo tras la hora, del color del papel: los números son oscuros con el tema claro y claros con el oscuro.
struct StatusBarShade: View {
    let height: CGFloat
    var body: some View {
        LinearGradient(colors: [Cumbre.bg.opacity(0.8), Cumbre.bg.opacity(0)], startPoint: .top, endPoint: .bottom)
            .frame(height: height + 24).allowsHitTesting(false)
    }
}

// MARK: - Mapa y lista, en UIKit

private struct MapTrayLayers<Map: View, Rows: View>: UIViewControllerRepresentable {
    let state: MapTrayState
    let geometry: MapTrayGeometry
    let bottom: CGFloat
    let cardOpen: Bool
    let onRefresh: (() async -> Void)?
    let map: Map
    let rows: Rows

    func makeUIViewController(context: Context) -> MapTrayController {
        let c = MapTrayController(state: state)
        update(c, context)
        return c
    }
    func updateUIViewController(_ c: MapTrayController, context: Context) { update(c, context) }

    private func update(_ c: MapTrayController, _ context: Context) {
        let state = self.state
        let env = context.environment
        state.cardOpen = cardOpen
        c.apply(
            map: AnyView(map.environment(\.self, env)),
            rows: AnyView(
                VStack(spacing: 0) { rows }
                    .fixedSize(horizontal: false, vertical: true)
                    .background(GeometryReader { g in Color.clear.preference(key: RowsHeightKey.self, value: g.size.height) })
                    .onPreferenceChange(RowsHeightKey.self) { [weak c] in c?.rowsHeight($0) }
                    .coordinateSpace(name: traySpace)
                    .onPreferenceChange(TrayAnchorKey.self) { state.anchors = $0 }
                    .backgroundPreferenceValue(GuideTargetKey.self) { anchors in
                        GeometryReader { geo in Color.clear.preference(key: TrayGuideKey.self, value: anchors.mapValues { geo[$0] }) }
                    }
                    .onPreferenceChange(TrayGuideKey.self) { if state.guideRects != $0 { state.guideRects = $0 } }
                    .frame(maxHeight: .infinity, alignment: .top)
                    .environment(\.self, env)),
            geometry: geometry, bottom: bottom, listHidden: state.mapOnly, onRefresh: onRefresh)
    }
}

/// Lista que solo responde desde `touchTop`: por encima, el toque es de lo que hay detrás.
private final class TrayScrollView: UIScrollView {
    var touchTop: () -> CGFloat = { 0 }
    override func point(inside point: CGPoint, with event: UIEvent?) -> Bool {
        super.point(inside: point, with: event) && point.y - contentOffset.y >= touchTop()
    }
}

final class MapTrayController: UIViewController, UIScrollViewDelegate {
    private let state: MapTrayState
    private let mapHost = UIHostingController(rootView: AnyView(EmptyView()))
    private let rowsHost = UIHostingController(rootView: AnyView(EmptyView()))
    private let scroll = TrayScrollView()
    private let fade = CAGradientLayer()
    private var geometry = MapTrayGeometry(controls: 0, window: 0, shrink: 0, pill: 0)
    private var top: NSLayoutConstraint?
    private var height: NSLayoutConstraint?
    private var onRefresh: (() async -> Void)?

    init(state: MapTrayState) { self.state = state; super.init(nibName: nil, bundle: nil) }
    required init?(coder: NSCoder) { fatalError("no storyboard") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        for host in [mapHost, rowsHost] { addChild(host); host.view.backgroundColor = .clear; host.safeAreaRegions = [] }
        view.addSubview(mapHost.view)
        scroll.delegate = self
        scroll.contentInsetAdjustmentBehavior = .never
        scroll.showsVerticalScrollIndicator = false
        scroll.alwaysBounceVertical = true
        scroll.keyboardDismissMode = .onDrag
        scroll.delaysContentTouches = true
        scroll.touchTop = { [weak self] in
            guard let self else { return 0 }
            return self.geometry.touchTop(self.scroll.contentOffset.y)
        }
        view.addSubview(scroll)
        rowsHost.sizingOptions = []
        let content = rowsHost.view!
        let height = content.heightAnchor.constraint(equalToConstant: 1)
        self.height = height
        content.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(content)
        let top = content.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor)
        self.top = top
        NSLayoutConstraint.activate([
            top, height,
            content.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor),
            content.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor),
            content.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            content.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor),
        ])
        for host in [mapHost, rowsHost] { host.didMove(toParent: self) }
        fade.colors = [UIColor.clear.cgColor, UIColor.black.cgColor]
        state.scroll = scroll
    }

    func apply(map: AnyView, rows: AnyView, geometry: MapTrayGeometry, bottom: CGFloat, listHidden: Bool, onRefresh: (() async -> Void)?) {
        loadViewIfNeeded()
        mapHost.rootView = map
        rowsHost.rootView = rows
        self.onRefresh = onRefresh
        if onRefresh != nil, scroll.refreshControl == nil {
            let r = UIRefreshControl()
            r.tintColor = .white
            r.addTarget(self, action: #selector(refresh), for: .valueChanged)
            scroll.refreshControl = r
        }
        let typed = geometry.typing != self.geometry.typing
        if geometry != self.geometry {
            self.geometry = geometry
            state.geometry = geometry
            top?.constant = geometry.listTop
            // El giro de recarga, en la ventana de mapa: arriba del todo lo taparían los controles.
            scroll.refreshControl?.bounds.origin.y = -(geometry.controls + 6)
            view.setNeedsLayout()
        }
        scroll.contentInset.bottom = bottom
        if scroll.isUserInteractionEnabled == listHidden {
            scroll.isUserInteractionEnabled = !listHidden
            UIView.animate(withDuration: 0.2) { self.scroll.alpha = listHidden ? 0 : 1 }
        }
        fold()
        // Lo deslizado era para plegar el mapa, que ya no está.
        if typed, geometry.typing { scroll.setContentOffset(.zero, animated: false) }
    }

    /// Alto de las tarjetas, medido. El que calcula el sistema se quedaba corto al crecer la lista: se pintaba más arriba de donde
    /// recibe los toques y la primera fila («Comparar tus favoritas») no respondía (Álvaro, 2026-12-26).
    func rowsHeight(_ h: CGFloat) {
        guard let height, h > 0, abs(h - height.constant) > 0.5 else { return }
        height.constant = h
    }

    @objc private func refresh() {
        Task { [weak self] in
            await self?.onRefresh?()
            self?.scroll.refreshControl?.endRefreshing()
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        scroll.frame = view.bounds
        // El mapa es algo más alto que la pantalla: al plegar sube y no puede enseñar el borde.
        let extra = geometry.shrink / 2
        mapHost.view.transform = .identity
        mapHost.view.frame = view.bounds.insetBy(dx: 0, dy: -extra)
        fold()
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) { fold(); state.growIfNeeded() }

    /// Coloca mapa y recorte según lo deslizado. No compone nada; a los botones del mapa solo les llega el progreso si cambia.
    private func fold() {
        let scrolled = min(geometry.travel, max(0, scroll.contentOffset.y))
        let k = geometry.progress(scrolled)
        mapHost.view.transform = CGAffineTransform(translationX: 0, y: state.mapOnly || state.cardOpen ? 0 : geometry.mapShift(k))
        if scroll.contentOffset.y > 0 {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            // La máscara vive en coordenadas del contenido: se mueve con lo deslizado.
            let clipTop = geometry.clipTop
            let h = max(1, scroll.bounds.height)
            fade.frame = CGRect(x: 0, y: scroll.contentOffset.y, width: scroll.bounds.width, height: h)
            fade.locations = [NSNumber(value: Double(clipTop / h)), NSNumber(value: Double((clipTop + 18) / h))]
            scroll.layer.mask = fade
            CATransaction.commit()
        } else {
            scroll.layer.mask = nil
        }
        if abs(k - state.fold.progress) > 0.004 || (k != state.fold.progress && (k == 0 || k == 1)) {
            // Fuera de la actualización de vistas en curso.
            DispatchQueue.main.async { [state] in state.fold.progress = k }
        }
    }
}
