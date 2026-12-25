import SwiftUI
import AuthenticationServices

/// Qué es Cumbre, entrar y lo legal. La marca se desplaza si no cabe; los botones están siempre a la vista. Al entrar, la raíz
/// detecta la sesión y enseña la app. Gemela de `LoginScreen.kt`, con «Continuar con Apple» además (lo pide la App Store).
struct LoginView: View {
    /// Cada botón enseña su propia espera.
    private enum Loading { case none, google, apple }
    @State private var loading: Loading = .none
    @State private var errorText: String?

    private var working: Bool { loading != .none }

    private let authBridge = AppDependencies.shared.authBridge

    var body: some View {
        VStack(spacing: 14) {
            GeometryReader { geo in
                ScrollView {
                    VStack(spacing: 6) {
                        Image("logo_cumbre").resizable().scaledToFit().frame(width: 112, height: 112).clipShape(Circle()).padding(.bottom, 12)
                        Text("Cumbre").font(Cumbre.serif(38, .bold)).foregroundStyle(Cumbre.ink)
                        Text(L("login_subtitle")).font(.system(size: 17)).foregroundStyle(Cumbre.ink)
                        Text(L("login_tagline")).font(.system(size: 15)).foregroundStyle(Cumbre.ink2)
                    }
                    .multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: geo.size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            if let errorText { Text(errorText).font(.system(size: 15)).foregroundStyle(Cumbre.bad).multilineTextAlignment(.center) }
            VStack(spacing: 10) {
                entry(L("login_google"), fill: Cumbre.inkButton, busy: loading == .google, action: signIn) {
                    Text("G").font(.system(size: 18, weight: .bold)).foregroundStyle(Color(hex: 0x8AB4F8))
                }
                entry(NSLocalizedString("login_apple", comment: ""), fill: .black, busy: loading == .apple, action: signInApple) {
                    Image(systemName: "applelogo").font(.system(size: 17, weight: .medium))
                }
            }
            VStack(spacing: 0) {
                Text(L("login_screen_v2_al_continuar_aceptas_los_terminos")).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
                HStack(spacing: 0) {
                    legal("login_terms", "https://climbingteams.com/terms.html")
                    legal("login_privacy", "https://climbingteams.com/privacy.html")
                }
            }
        }
        .padding(.horizontal, 20).padding(.vertical, 16)
        .background(Cumbre.bg.ignoresSafeArea())
    }

    private func legal(_ key: String, _ url: String) -> some View {
        Link(L(key), destination: URL(string: url)!).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
            .padding(.horizontal, 14).padding(.vertical, 12)
    }

    private func entry<Mark: View>(_ label: String, fill: Color, busy: Bool, action: @escaping () async -> Void, @ViewBuilder mark: () -> Mark) -> some View {
        let mark = mark()
        return Button { Task { await action() } } label: {
            HStack(spacing: 10) {
                if busy { ProgressView().tint(.white) } else { mark }
                Text(label).font(.system(size: 16, weight: .semibold)).multilineTextAlignment(.center)
            }
            .foregroundStyle(.white).padding(.horizontal, 18).padding(.vertical, 12).frame(maxWidth: .infinity, minHeight: 52)
            .background(fill, in: Capsule()).overlay(Capsule().stroke(Cumbre.rule, lineWidth: 1))
        }
        .buttonStyle(.plain).disabled(working)
    }

    private func signIn() async {
        loading = .google; errorText = nil
        do { try await authBridge.signInWithGoogle() }
        catch {
            // Cancelar el selector de Google (GIDSignIn, código -5) no es un error; el resto, texto propio (el del SDK sale en inglés).
            let ns = error as NSError
            if !(ns.domain == "com.google.GIDSignIn" && ns.code == -5) { errorText = NSLocalizedString("login_error_generic", comment: "") }
        }
        loading = .none
    }

    private func signInApple() async {
        loading = .apple; errorText = nil
        do { try await authBridge.signInWithApple() }
        catch {
            // El usuario cancelando (código 1001) no es un error que mostrar.
            let ns = error as NSError
            if !(ns.domain == ASAuthorizationError.errorDomain && ns.code == ASAuthorizationError.canceled.rawValue) {
                errorText = NSLocalizedString("login_error_generic", comment: "")
            }
        }
        loading = .none
    }
}
