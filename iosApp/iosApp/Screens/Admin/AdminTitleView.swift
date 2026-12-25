import Shared
import SwiftUI

/// Título especial y efecto de una persona; `uid` nil = los míos.
struct AdminTitleView: View {
    let uid: String?
    var body: some View {
        AdminScreen(title: uid == nil ? "Mi título y efecto" : "Título especial") {
            if let who = uid ?? AuthBridge().currentUid() { SpecialTitleAdminCard(uid: who) } else { AdminEmpty("Inicia sesión para cambiarlo") }
        }
    }
}

/// Un título con el texto y el color que se quiera (brilla como «Señor de la Cumbre» y sustituye al de su nivel) y las figuras
/// que dan vueltas a su foto. Arriba, cómo queda.
struct SpecialTitleAdminCard: View {
    let uid: String
    @StateObject private var rewards: AdminLoader<UserRewards>
    @ObservedObject private var effects = TitleEffectsModel.shared
    @ObservedObject private var people = AdminPeople.shared
    @State private var text = ""
    @State private var color = Color(red: 0.72, green: 0.53, blue: 0.04)
    @State private var busy = false

    private static let longest = 24
    /// Colores rápidos; el selector del final deja elegir cualquier otro.
    private static let presets = ["#B8860B", "#FF4FA3", "#9B5DE5", "#2E86DE", "#00A5A5", "#2E9E5B", "#E67E22", "#D63031", "#6C7A89"]

    init(uid: String) {
        self.uid = uid
        _rewards = StateObject(wrappedValue: AdminLoader { try await AppDependencies.shared.container.getUserRewards.invoke(uid: uid) })
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            AdminLoaded(rewards, rows: 3) { r in
                preview
                editor(hasTitle: r.specialTitle?.nilIfBlank != nil)
                effectChoice(r.titleEffect ?? "")
            }
        }
        .task {
            await people.load()
            await rewards.loadIfNeeded()
            guard let r = rewards.value else { return }
            text = r.specialTitle ?? ""
            if let c = colorFromHex(r.specialColor) { color = c }
        }
    }

    private var clean: String { text.trimmingCharacters(in: .whitespaces) }

    private var preview: some View {
        VStack(spacing: 10) {
            AvatarCircle(url: people.photo(uid), size: 84, uid: uid).padding(.top, 14)
            Text(people.name(uid)).font(.system(size: 16, weight: .bold)).foregroundStyle(Cumbre.ink)
            if clean.isEmpty { Text("Sin título especial").font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2) } else {
                SpecialTitleView(text: clean, colorHex: hexFromColor(color))
            }
        }
        .frame(maxWidth: .infinity).padding(14).floatingCard()
    }

    private func editor(hasTitle: Bool) -> some View {
        PageCard {
            AdminLabeledField(label: "Título", hint: "Por ejemplo: Reina Hada", text: $text)
                .onChange(of: text) { _, v in if v.count > Self.longest { text = String(v.prefix(Self.longest)) } }
            VStack(alignment: .leading, spacing: 6) {
                Text("Color").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                FlowLayoutView(spacing: 6) {
                    ForEach(Self.presets, id: \.self) { hex in swatch(hex) }
                    ColorPicker("Otro color", selection: $color, supportsOpacity: false).labelsHidden().frame(width: 40, height: 40)
                }
            }
            WideButton("Guardar", enabled: !busy && !clean.isEmpty) { Task { await saveTitle(clean) } }
            if hasTitle { WideButton("Quitar el título", look: .danger, enabled: !busy) { Task { await saveTitle("") } } }
        }
    }

    private func swatch(_ hex: String) -> some View {
        let c = colorFromHex(hex) ?? .gray, on = hexFromColor(color) == hex
        return Button { color = c } label: {
            Circle().fill(c).frame(width: 30, height: 30).padding(3).overlay(Circle().stroke(on ? Cumbre.ink : .clear, lineWidth: 2)).padding(2)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel("Color \(hex)").accessibilityAddTraits(on ? .isSelected : [])
    }

    /// La lista llega del servidor: los efectos nuevos aparecen sin actualizar la app.
    private func effectChoice(_ current: String) -> some View {
        PageCard("Efecto en la foto") {
            FlowLayoutView(spacing: 6) {
                ChoicePill("Ninguno", current.isEmpty) { Task { await saveEffect("") } }
                ForEach(effects.catalog.effects, id: \.key) { e in ChoicePill(e.name, current == e.key) { Task { await saveEffect(e.key) } } }
            }
            .disabled(busy)
            Text("Dan vueltas en el perfil; en el feed y los chats se ven quietas.").font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
        }
    }

    private func saveTitle(_ title: String) async {
        let hex = hexFromColor(color)
        await save(title.isEmpty ? "Título quitado" : "Guardado") { try await AppDependencies.shared.container.setSpecialTitle.invoke(uid: uid, title: title, color: hex) }
        if title.isEmpty && rewards.value?.specialTitle?.nilIfBlank == nil { text = "" }
    }

    private func saveEffect(_ key: String) async {
        await save(key.isEmpty ? "Efecto quitado" : "Guardado") { try await AppDependencies.shared.container.setTitleEffect.invoke(uid: uid, effect: key) }
    }

    private func save(_ done: String, _ work: @escaping @MainActor () async throws -> UserRewards) async {
        busy = true
        defer { busy = false }
        guard let r = await adminTry(work) else { return }
        rewards.set(r)
        UserBadgeStore.shared.refresh(uid)
        ErrorPresenter.shared.show(done, error: false)
    }
}
