import SwiftUI
import Shared

// La burbuja flotante del asistente y las piezas pequeñas del chat (avatar, puntos de escribir, pulso).

/// Burbuja flotante del asistente: un círculo con la mascota que abre el chat. Se puede arrastrar y recuerda su sitio
/// (`BubbleDock`). La coloca MainTabView por encima de la barra.
struct AssistantBubble: View {
    /// Lo que tapan el aviso de arriba y la cápsula de pestañas, y cuánto pide la pantalla que se aparte.
    let top: CGFloat
    let bottom: CGFloat
    let lift: CGFloat
    /// La conversación es de toda la app (la crea MeteoMontanaApp): cerrar el chat, abrir una
    /// piedra y volver a abrir el círculo no la pierde.
    @EnvironmentObject private var assistant: AssistantViewModel
    @State private var open = false
    /// Dónde la dejaste; vacío = su esquina.
    @AppStorage("assistant_bubble_spot") private var saved = ""
    /// Cuánto la lleva movida el dedo; nil si no se está arrastrando.
    @State private var drag: CGSize?
    @State private var hold: Task<Void, Never>?
    /// El dedo sigue puesto pero ya no cuenta: se abrió el chat al mantener.
    @State private var spent = false
    @GestureState private var touching = false
    /// Quedada que el asistente dejó preparada: se abre "Nueva quedada" ya rellena al cerrarse el chat.
    @State private var meetupPrefill: AssistantViewModel.MeetupRequest?
    @State private var showMeetup = false
    /// El servidor puede apagar el asistente para todos (interruptor «assistant»).
    @ObservedObject private var featureFlags = FeatureFlagsModel.shared

    /// La burbuja solo existe para quien tiene el asistente (admin, abierto a todos o activado a mano por un admin)
    /// y mientras el servidor no lo tenga en pausa.
    var body: some View {
        Group {
            if assistant.hasAccess && featureFlags.isEnabled(FeatureKey.shared.ASSISTANT) {
                GeometryReader { geo in floating(BubbleArea(width: Double(geo.size.width), height: Double(geo.size.height), top: Double(top), bottom: Double(bottom))) }
            }
        }
    }

    private func floating(_ area: BubbleArea) -> some View {
        let home = BubbleDock.shared.place(spot: BubbleDock.shared.decode(text: saved), area: area, lift: Double(lift))
        let at = drag.map { BubbleDock.shared.drag(x: home.x + Double($0.width), y: home.y + Double($0.height), area: area) } ?? home
        return bubble
            .offset(x: at.x, y: at.y)
            .gesture(touch(home, area))
            .animation(drag == nil ? .easeOut(duration: 0.22) : nil, value: [at.x, at.y])
            // Si el sistema corta el gesto (una llamada, un gesto de borde) no llega el final: se suelta igual.
            .onChange(of: touching) { _, on in if !on { release() } }
    }

    /// Un solo gesto para las tres cosas: tocar abre el chat, mantener lo abre YA escuchando y mover la cambia de sitio. Con
    /// tres gestos sueltos se peleaban: mover despacio abría el chat.
    private func touch(_ home: BubblePoint, _ area: BubbleArea) -> some Gesture {
        DragGesture(minimumDistance: 0, coordinateSpace: .global)
            .updating($touching) { _, state, _ in state = true }
            .onChanged { value in
                if spent { return }
                if drag != nil || hypot(value.translation.width, value.translation.height) > 8 {
                    hold?.cancel()
                    drag = value.translation
                } else if hold == nil {
                    hold = Task { @MainActor in
                        try? await Task.sleep(nanoseconds: 450_000_000)
                        if !Task.isCancelled { spent = true; talk() }
                    }
                }
            }
            .onEnded { value in
                if drag != nil {
                    let spot = BubbleDock.shared.drop(x: home.x + Double(value.translation.width), y: home.y + Double(value.translation.height), area: area, lift: Double(lift))
                    saved = BubbleDock.shared.encode(spot: spot)
                } else if !spent { open = true }
                release()
            }
    }

    private func release() {
        hold?.cancel()
        hold = nil
        drag = nil
        spent = false
    }

    private func talk() {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        assistant.listenOnOpen = true
        open = true
    }

    /// La insignia del dibujo dice «IA» en español y «AI» en inglés (dos imágenes).
    fileprivate static var imageName: String {
        LanguageManager.shared.effectiveCode == "en" ? "assistant_bubble_en" : "assistant_bubble"
    }

    private var bubble: some View {
        Image(AssistantBubble.imageName)
            .resizable().scaledToFit()
            .frame(width: 48, height: 48)
            .shadow(color: .black.opacity(0.28), radius: 3, x: 0, y: 2)
            .contentShape(Circle())
            .accessibilityElement()
            .accessibilityLabel(L("Asistente de Cumbre"))
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { open = true }
            .accessibilityAction(named: Text(L("Hablar"))) { talk() }
        // Al tocar un resultado el chat se cierra y, cuando ya se ha cerrado del todo, se abre
        // el destino (una hoja no puede presentarse mientras otra se está retirando).
        .onChange(of: assistant.openRequest) { _, request in
            if request != nil { open = false }
        }
        .onChange(of: assistant.meetupRequest) { _, request in
            if request != nil { open = false }
        }
        .background(
            EmptyView().sheet(isPresented: $showMeetup) {
                MeetupCreation(prefill: meetupPrefill).risen()
            }
        )
        .sheet(isPresented: $open, onDismiss: openPendingTarget) {
            AssistantChatView()
                .presentationDragIndicator(.visible)
        }
    }
}

extension AssistantBubble {
    private func openPendingTarget() {
        if let meetup = assistant.meetupRequest {
            assistant.meetupRequest = nil
            meetupPrefill = meetup
            showMeetup = true
            return
        }
        guard let request = assistant.openRequest else { return }
        assistant.openRequest = nil
        Task { await ShareLinkRouter.shared.openSchoolInTabs(id: request.schoolId, viaId: request.viaId) }
    }
}

/// Cumbri en círculo: cabecera del chat y al lado de cada respuesta.
struct AssistantAvatar: View {
    let size: CGFloat
    var body: some View {
        Image(AssistantBubble.imageName)
            .resizable().scaledToFit()
            .frame(width: size, height: size)
            .clipShape(Circle())
            .accessibilityHidden(true)
    }
}

/// Tres puntos que laten mientras el asistente piensa. Con "Reducir movimiento" se quedan quietos.
struct TypingDots: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var animating = false

    var body: some View {
        HStack(spacing: 5) {
            ForEach(0..<3, id: \.self) { i in
                Circle()
                    .fill(Cumbre.ink3)
                    .frame(width: 7, height: 7)
                    .opacity(reduceMotion ? 0.7 : (animating ? 1 : 0.25))
                    .animation(reduceMotion ? nil
                               : .easeInOut(duration: 0.55).repeatForever().delay(Double(i) * 0.18),
                               value: animating)
            }
        }
        .onAppear { animating = true }
        .accessibilityElement()
        .accessibilityLabel(L("Pensando…"))
    }
}

/// Anillo que se expande alrededor del micrófono mientras escucha. Con "Reducir movimiento", fijo.
struct PulseRing: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var expanded = false

    var body: some View {
        Circle()
            .stroke(Cumbre.terra, lineWidth: 2)
            .frame(width: 42, height: 42)
            .scaleEffect(reduceMotion ? 1.15 : (expanded ? 1.45 : 1))
            .opacity(reduceMotion ? 0.5 : (expanded ? 0 : 0.7))
            .animation(reduceMotion ? nil : .easeOut(duration: 1.1).repeatForever(autoreverses: false), value: expanded)
            .onAppear { expanded = true }
            .accessibilityHidden(true)
    }
}

/// La burbuja sobre una escuela abierta desde un enlace: sin cápsula de pestañas debajo, y se aparta de lo que pida la escuela.
struct LinkedSchoolBubble: View {
    @ObservedObject private var chrome = AppChrome.shared
    var body: some View {
        if !chrome.hideAssistant { AssistantBubble(top: 0, bottom: 0, lift: chrome.bubbleLift) }
    }
}
