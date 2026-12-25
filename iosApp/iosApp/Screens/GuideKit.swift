import SwiftUI
import Shared

// Guías por pantalla (2026-10-14): un recorrido corto que señala elementos REALES de la pantalla. Opcional: se abre desde
// el "?" de cada pantalla (que parpadea las primeras visitas) y, la primera vez tras crear la cuenta, la de Escuelas
// sale sola (saltable). El CONTENIDO (qué se señala y qué se cuenta, ES/EN) vive en shared (`GuideCatalog`, con tests);
// aquí solo está la maquinaria de pintarlo: registrar el elemento, el foco sobre él y la tarjeta.

// MARK: - Estado

/// Qué guía está abierta y en qué punto va. Una sola a la vez (la pantalla visible).
@MainActor
final class GuideStore: ObservableObject {
    static let shared = GuideStore()

    @Published private(set) var activeKey: String?
    @Published private(set) var index = 0
    /// Sube cada vez que se abre una guía: los "?" que parpadean lo observan y dejan de parpadear al momento
    /// (antes seguían hasta volver a entrar en la pantalla).
    @Published private(set) var usedVersion = 0
    /// Guía que arranca sola al terminar la actual (la de la pantalla seguida de la de su pestaña).
    private var chained: String?

    /// Interruptor general de las guías: lo decide el usuario al empezar y se cambia desde Ajustes. Apagado, ningún
    /// "?" parpadea y la de Escuelas no sale sola; los "?" siguen abriendo su guía si se pulsan.
    nonisolated static var enabled: Bool { UserDefaults.standard.object(forKey: "guides_enabled") as? Bool ?? true }
    nonisolated static func setEnabled(_ on: Bool) { UserDefaults.standard.set(on, forKey: "guides_enabled") }

    /// Detrás de esta viene otra.
    var hasNext: Bool { chained != nil }

    var guide: Guide? {
        activeKey.flatMap { GuideCatalog.shared.byKey(key: $0, lang: LanguageManager.shared.effectiveCode, hidden: notOnIOS) }
    }

    /// Abre la guía de esa pantalla. Si no existe, no hace nada (el llamante cae a la ayuda de texto).
    @discardableResult
    func start(_ key: String, then followUp: String? = nil) -> Bool {
        guard GuideCatalog.shared.byKey(key: key, lang: LanguageManager.shared.effectiveCode, hidden: notOnIOS) != nil else { return false }
        activeKey = key
        index = 0
        chained = followUp
        UserDefaults.standard.set(true, forKey: Self.usedKey(key))   // ya la ha abierto: el "?" deja de parpadear
        usedVersion += 1
        return true
    }

    /// UN solo "?" por pantalla: la primera vez cuenta la pantalla y, a continuación, la pestaña que se está viendo;
    /// las siguientes, solo la de la pestaña.
    @discardableResult
    func startScreenAndTab(screen: String, tab: String) -> Bool {
        if UserDefaults.standard.bool(forKey: Self.usedKey(screen)) { return start(tab) }
        return start(screen, then: tab)
    }

    func next() {
        guard let g = guide else { return stop() }
        if index + 1 < g.steps.count { index += 1; return }
        if let follow = chained, start(follow) { return }   // terminó la de la pantalla: sigue la de la pestaña
        stop()
    }

    func stop() { activeKey = nil; index = 0; chained = nil }

    static func usedKey(_ key: String) -> String { "guide_used_\(key)" }

    /// "Volver a ver las guías": borra lo que recuerda (visitas y guías abiertas) y deja la de Escuelas pendiente.
    nonisolated static func resetAll() {
        let d = UserDefaults.standard
        for k in d.dictionaryRepresentation().keys where k.hasPrefix("guide_visits_") || k.hasPrefix("guide_used_") {
            d.removeObject(forKey: k)
        }
        d.set(true, forKey: "guide_pending_schools")
        setEnabled(true)
    }
}

// MARK: - Registrar elementos

struct GuideTargetKey: PreferenceKey {
    static var defaultValue: [String: Anchor<CGRect>] = [:]
    static func reduce(value: inout [String: Anchor<CGRect>], nextValue: () -> [String: Anchor<CGRect>]) {
        value.merge(nextValue()) { _, new in new }
    }
}

/// Lo mismo, ya en coordenadas de pantalla: lo usan las listas que viven en su propio controlador.
struct GuideRectKey: PreferenceKey {
    static var defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) { value.merge(nextValue()) { _, new in new } }
}

extension View {
    /// Marca este elemento como señalable por una guía (`id` = el `target` del `GuideStep`). `when: false` lo ignora
    /// (p. ej. solo la primera fila de una lista).
    func guideTarget(_ id: String, when active: Bool = true) -> some View {
        anchorPreference(key: GuideTargetKey.self, value: .bounds) { active ? [id: $0] : [:] }
    }

    /// Pone esta vista como "anfitriona" de la guía `key`: pinta el foco y la tarjeta encima de toda la pantalla.
    func guideHost(_ key: String) -> some View { modifier(GuideHost(key: key)) }
}

// MARK: - Anfitrión y capa

private struct GuideHost: ViewModifier {
    let key: String
    @ObservedObject private var store = GuideStore.shared
    /// Si se cambia el idioma con una guía abierta, se vuelve a pintar en el idioma nuevo.
    @ObservedObject private var language = LanguageManager.shared
    @State private var rects: [String: CGRect] = [:]
    @State private var moreHelp = false

    /// Una pantalla atiende su guía ("detail") y las de sus pestañas ("detail_map", "detail_blocks"…).
    private func isMine(_ active: String?) -> Bool {
        guard let active else { return false }
        return active == key || active.hasPrefix(key + "_")
    }

    func body(content: Content) -> some View {
        content.onPreferenceChange(GuideRectKey.self) { rects = $0 }.overlayPreferenceValue(GuideTargetKey.self) { anchors in
            GeometryReader { geo in
                if isMine(store.activeKey), let g = store.guide, store.index < g.steps.count {
                    let step = g.steps[store.index]
                    GuideOverlay(step: step, position: store.index + 1, total: g.steps.count,
                                 hole: anchors[step.target].map { geo[$0] } ?? rects[step.target], size: geo.size,
                                 last: store.index == g.steps.count - 1 && !store.hasNext,
                                 onNext: { store.next() }, onStop: { store.stop() }, onMore: { store.stop(); moreHelp = true })
                }
            }
            .ignoresSafeArea()
        }
        .sheet(isPresented: $moreHelp) { HelpSheet(topicKey: key) }
    }
}

private struct GuideOverlay: View {
    let step: GuideStep
    let position: Int
    let total: Int
    /// nil = ese elemento no está en pantalla ahora: la tarjeta sale centrada, sin foco.
    let hole: CGRect?
    let size: CGSize
    /// No viene nada detrás: en vez de «Salir» se ofrece la ayuda escrita, que es donde se sugiere algo o se avisa de un fallo.
    let last: Bool
    let onNext: () -> Void
    let onStop: () -> Void
    let onMore: () -> Void

    /// Alto que ocupa la barra de pestañas de abajo: la tarjeta nunca se pinta por debajo (si no, tapa SIGUIENTE).
    private let bottomReserve: CGFloat = 112

    /// El elemento solo cuenta si se ve de verdad: con el mapa abierto, por ejemplo, la nota queda más abajo de la
    /// pantalla y la tarjeta salía pegada al borde, bajo la barra, sin dejar pulsar SIGUIENTE (Álvaro, 2026-10-18).
    private var visibleHole: CGRect? {
        guard let hole else { return nil }
        let visible = CGRect(x: 0, y: 0, width: size.width, height: size.height - bottomReserve)
        return hole.intersects(visible) && hole.midY < visible.maxY - 24 ? hole : nil
    }

    var body: some View {
        ZStack {
            dim
            card
        }
        .transition(.opacity)
    }

    /// Pantalla atenuada con un hueco redondeado sobre el elemento (relleno par-impar).
    private var dim: some View {
        let focus = visibleHole.map { $0.insetBy(dx: -6, dy: -6) }
        return ZStack {
            Path { p in
                p.addRect(CGRect(origin: .zero, size: size))
                if let focus { p.addRoundedRect(in: focus, cornerSize: CGSize(width: 12, height: 12)) }
            }
            .fill(Color.black.opacity(0.62), style: FillStyle(eoFill: true))
            if let focus {
                RoundedRectangle(cornerRadius: 12).stroke(Cumbre.terra, lineWidth: 2)
                    .frame(width: focus.width, height: focus.height)
                    .position(x: focus.midX, y: focus.midY)
            }
        }
        // Tocar fuera de la tarjeta NO cierra ni avanza: solo los botones (así no se salta una guía sin querer).
        .contentShape(Rectangle())
        .onTapGesture {}
    }

    private var card: some View {
        let cardBody = VStack(alignment: .leading, spacing: 8) {
            if total > 1 { Text("\(position)/\(total)").font(Cumbre.mono(12, .bold)).foregroundStyle(Cumbre.terra) }
            Text(step.title).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
            Text(step.body).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
            HStack {
                Button(action: last ? onMore : onStop) {
                    Text(L(last ? "guide_more" : "guide_exit")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        .frame(minHeight: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                Spacer()
                Button(action: onNext) {
                    Text(L(last ? "guide_done" : "guide_next")).font(.system(size: 15, weight: .semibold)).foregroundStyle(.white)
                        .padding(.horizontal, 18).frame(minHeight: 40).background(Cumbre.terraFill, in: Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(.top, 4)
        }
        .padding(16).frame(maxWidth: .infinity, alignment: .leading)
        .background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .padding(.horizontal, 20)

        return Group {
            if let hole = visibleHole {
                // Debajo del elemento si está en la mitad de arriba; encima si está abajo.
                if hole.midY < size.height * 0.55 {
                    VStack(spacing: 0) {
                        Spacer().frame(height: min(hole.maxY + 18, size.height * 0.62))
                        cardBody
                        Spacer(minLength: 0)
                    }
                } else {
                    VStack(spacing: 0) {
                        Spacer(minLength: 0)
                        cardBody
                        Spacer().frame(height: max(size.height - hole.minY + 18, bottomReserve))
                    }
                }
            } else {
                // Sin elemento a la vista: centrada en la parte libre (sobre la barra de pestañas).
                VStack(spacing: 0) {
                    Spacer(minLength: 0)
                    cardBody
                    Spacer(minLength: 0)
                    Color.clear.frame(height: bottomReserve)
                }
            }
        }
    }
}

// MARK: - El "?" que abre la guía (y parpadea las primeras veces)

/// Anillo que se expande y se desvanece sobre el botón. Solo las primeras 3 visitas a la pantalla y mientras nadie
/// haya abierto su guía: llama la atención sin molestar a quien ya la conoce.
struct GuidePulse: ViewModifier {
    let key: String
    @ObservedObject private var store = GuideStore.shared
    @State private var pulsing = false
    @State private var enabled = false
    private static let maxVisits = 3

    func body(content: Content) -> some View {
        content
            .background(
                Capsule().stroke(Cumbre.terra, lineWidth: 2)
                    .scaleEffect(pulsing ? 1.5 : 0.95)
                    .opacity(enabled ? (pulsing ? 0 : 0.9) : 0)
            )
            .onAppear {
                let d = UserDefaults.standard
                let visits = d.integer(forKey: "guide_visits_\(key)") + 1
                d.set(visits, forKey: "guide_visits_\(key)")
                enabled = GuideStore.enabled && !d.bool(forKey: GuideStore.usedKey(key)) && visits <= Self.maxVisits
                guard enabled else { return }
                withAnimation(.easeOut(duration: 1.3).repeatForever(autoreverses: false)) { pulsing = true }
            }
            // Pulsado el "?" (o apagadas las guías), deja de parpadear en el acto.
            .onChange(of: store.usedVersion) { _, _ in
                guard enabled, UserDefaults.standard.bool(forKey: GuideStore.usedKey(key)) else { return }
                enabled = false
                withTransaction(Transaction(animation: nil)) { pulsing = false }
            }
    }
}

extension View {
    func guidePulse(_ key: String) -> some View { modifier(GuidePulse(key: key)) }
}

/// "?" de una pantalla: abre su guía y, si esa pantalla aún no tiene, su ayuda de texto de siempre.
struct GuideHelpButton: View {
    let topicKey: String
    @State private var showText = false

    var body: some View {
        Button(action: open) { Image(systemName: "questionmark.circle").guidePulse(topicKey) }.accessibilityLabel(L("fl_help"))
        .sheet(isPresented: $showText) { HelpSheet(topicKey: topicKey) }
    }

    private func open() {
        if !GuideStore.shared.start(topicKey) { showText = true }
    }
}

/// "Explicarme cada pantalla": interruptor general de las guías. Se ofrece en la bienvenida y se puede cambiar en Ajustes.
/// Apagado, ningún "?" parpadea y la guía de Escuelas no sale sola (los "?" siguen funcionando si se pulsan).
struct GuidesToggleRow: View {
    @AppStorage("guides_enabled") private var enabled = true
    var body: some View { SwitchRow(L("guides_toggle_title"), L("guides_toggle_hint"), enabled) { enabled = $0 } }
}
