import SwiftUI
import Shared

/// Gate de username obligatorio — espejo de UsernameGate.kt de Android.
/// Se muestra tras el tutorial SOLO si el perfil no tiene username (dato del
/// servidor: reinstalar la app no lo re-muestra). Pantalla completa, sin
/// forma de saltarla: elegir username es el último paso del primer arranque.
struct UsernameGateView: View {
    /// Se llama al guardar con éxito (RootView pasa a MainTabView).
    let onDone: () -> Void

    @State private var username = ""
    @State private var saving = false
    @State private var error: String? = nil

    /// Mismas reglas que el backend: 3-20, minúsculas/dígitos/guión bajo.
    private var valid: Bool {
        username.range(of: "^[a-z0-9_]{3,20}$", options: .regularExpression) != nil
    }

    var body: some View {
        VStack(spacing: 12) {
            GeometryReader { geo in
                ScrollView {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(L("username_gate_title")).font(Cumbre.serif(26, .bold)).foregroundStyle(Cumbre.ink)
                        SheetNote(L("username_gate_body")).padding(.bottom, 10)
                        SheetField(text: $username, hint: L("username_gate_hint")) { Text("@").font(.system(size: 16)).foregroundStyle(Cumbre.ink2) } trailing: { EmptyView() }
                            .textInputAutocapitalization(.never).autocorrectionDisabled()
                            .onChange(of: username) { _, new in username = String(new.lowercased().replacingOccurrences(of: " ", with: "_").prefix(20)) }
                        Text(error ?? L("username_gate_rules")).font(.system(size: 13)).foregroundStyle(error == nil ? Cumbre.ink2 : Cumbre.bad)
                    }
                    .frame(maxWidth: .infinity, minHeight: geo.size.height, alignment: .leading)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            WideButton(L("common_save"), enabled: valid && !saving) { save() }
        }
        .padding(.horizontal, 20).padding(.vertical, 16)
        .background(Cumbre.bg.ignoresSafeArea())
    }

    private func save() {
        guard valid, !saving else { return }
        saving = true
        error = nil
        Task {
            defer { saving = false }
            let req = UpdateProfileRequest(
                username: username,
                displayName: nil, bio: nil, topGrade: nil,
                isPublic: nil, photoUrl: nil, gender: nil, gearJson: nil)
            do {
                _ = try await AppDependencies.shared.container.updateMyProfile.invoke(req: req)
                onDone()
            } catch {
                // 409 = ya cogido; el resto, mensaje genérico.
                let desc = String(describing: error)
                self.error = desc.contains("409") || desc.lowercased().contains("conflict")
                    ? L("username_gate_taken")
                    : L("username_gate_error")
            }
        }
    }
}
