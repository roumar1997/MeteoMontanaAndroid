import SwiftUI
import Shared

/// Mi material y mi altura. Cada cambio se ve ya y se guarda al dejar de tocar.
@MainActor
final class MyGearModel: ObservableObject {
    /// nil = aún no ha llegado: no se enseñan ceros que se pudieran guardar encima de lo de verdad.
    @Published private(set) var gear: [String: Int]?
    @Published private(set) var height: HeightGroup?
    @Published private(set) var failed = false
    private var stored: [String: Int] = [:]
    private var pending: [String: Int]?
    private var saving: Task<Void, Never>?
    private let c = AppDependencies.shared.container

    func load() async {
        failed = false
        do {
            stored = parseGear(try await c.getMyProfile.invoke().gearJson)
            gear = stored
        } catch { failed = true }
        do { height = try await c.getMyHeight.invoke() } catch { failed = true }
    }

    func change(_ key: String, _ count: Int) {
        guard var next = gear else { return }
        next[key] = max(0, count)
        gear = next
        pending = next
        failed = false
        saving?.cancel()
        saving = Task {
            try? await Task.sleep(for: .milliseconds(600))
            guard !Task.isCancelled else { return }
            let ok = await Self.save(next)
            guard !Task.isCancelled else { return }
            pending = nil
            if ok { stored = next } else { gear = stored; failed = true }
        }
    }

    func setHeight(_ group: HeightGroup) {
        let before = height
        height = group
        failed = false
        Task { if (try? await c.setMyHeight.invoke(group: group)) == nil { height = before; failed = true } }
    }

    /// Salir justo después de tocar no pierde el cambio.
    func leave() {
        guard let gear = pending else { return }
        saving?.cancel()
        pending = nil
        Task { _ = await Self.save(gear) }
    }

    /// Solo el material: lo demás va a nil y el servidor conserva lo suyo.
    private static func save(_ gear: [String: Int]) async -> Bool {
        (try? await AppDependencies.shared.container.updateMyProfile.invoke(req: UpdateProfileRequest(
            username: nil, displayName: nil, bio: nil, topGrade: nil, isPublic: nil, photoUrl: nil, gender: nil, gearJson: buildGearJson(gear)))) != nil
    }
}

/// Mi material: lo que suelo llevar (de ahí sale el reparto de las quedadas) y mi altura.
struct MyGearPage: View {
    @StateObject private var vm = MyGearModel()
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        FullPage(L("pf_gear"), onClose: { dismiss() }) {
            if let gear = vm.gear {
                PageNote(L("pf_gear_note"))
                PageCard {
                    ForEach(Array(gearItemsForDiscipline(nil).enumerated()), id: \.element.key) { i, item in
                        if i > 0 { RowRule() }
                        row(item.key, item.label, gear[item.key] ?? 0)
                    }
                }
                PageCard(L("pf_height")) {
                    FlowLayoutView(spacing: 6) {
                        ForEach([(HeightGroup.tall, "pf_height_tall"), (.short, "pf_height_short"), (.unspecified, "pf_rather_not")], id: \.1) { h, label in
                            ChoicePill(L(label), vm.height == h) { vm.setHeight(h) }
                        }
                    }
                    SheetNote(L("pf_height_note"))
                }
                PageNote(L(vm.failed ? "pf_action_failed" : "pf_saves_itself"))
            } else {
                PageNote(L(vm.failed ? "pf_action_failed" : "pf_loading"))
                if vm.failed { WideButton(L("pf_retry")) { Task { await vm.load() } } }
            }
        }
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task { if vm.gear == nil { await vm.load() } }
        .onDisappear { vm.leave() }
    }

    private func row(_ key: String, _ label: String, _ count: Int) -> some View {
        HStack {
            Text(label).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
            if isBooleanGearKey(key) { CumbreSwitch(on: Binding(get: { count > 0 }, set: { vm.change(key, $0 ? 1 : 0) })).accessibilityLabel(label) } else {
                CountStepper(value: count, range: 0...99) { vm.change(key, $0) }
            }
        }
        .frame(minHeight: 50)
    }
}
