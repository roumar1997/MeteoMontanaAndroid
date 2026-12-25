import SwiftUI

// Bienvenida de primera apertura: UNA sola pantalla (2026-10-14). Antes era un tour de 9 pantallas de texto que
// casi nadie leía; ahora solo queda lo imprescindible — qué es Cumbre en una línea, qué significa el índice y el
// permiso de ubicación, explicado ANTES de pedirlo. Lo demás se aprende en la propia app (guía corta de primera vez
// y ayuda opcional por pantalla). El flag se persiste con @AppStorage en RootView; el nombre de usuario
// obligatorio lo sigue pidiendo `UsernameGateView`, que es otra pantalla y otra condición (la del servidor).

struct OnboardingView: View {
    /// "Continuar": RootView pide SIEMPRE el permiso de ubicación del sistema y marca la bienvenida como vista.
    /// Apple (guideline 5.1.1(iv), rechazo del build 281, 2026-10-14) exige dos cosas: que el botón sea neutro
    /// ("Continuar", no "Permitir ubicación…") y que NO haya forma de saltarse el diálogo del sistema desde esta
    /// pantalla (antes había un "Ahora no"). Quien no quiera dar la ubicación lo dice en el diálogo de Apple.
    let onFinish: () -> Void

    var body: some View {
        VStack(spacing: 12) {
            GeometryReader { geo in
                ScrollView {
                    VStack(spacing: 12) {
                        Image("logo_cumbre").resizable().scaledToFit().frame(width: 84, height: 84).clipShape(Circle())
                        VStack(spacing: 2) {
                            Text(L("welcome_eyebrow")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
                            Text("Cumbre").font(Cumbre.serif(32, .bold)).foregroundStyle(Cumbre.ink)
                        }
                        Text(L("welcome_lead")).font(.system(size: 16)).foregroundStyle(Cumbre.ink)
                        // El índice 0–100, en una línea de leyenda por tramo.
                        VStack(alignment: .leading, spacing: 6) {
                            legend(80, "welcome_scale_good")
                            legend(58, "welcome_scale_fair")
                            legend(30, "welcome_scale_bad")
                        }
                        Text(L("welcome_location_note")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                    }
                    .multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: geo.size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            GuidesToggleRow().padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
            WideButton(L("onb_continue"), action: onFinish)
        }
        .padding(.horizontal, 20).padding(.vertical, 16)
        .background(Cumbre.bg.ignoresSafeArea())
    }

    private func legend(_ score: Int, _ key: String) -> some View {
        HStack(spacing: 8) {
            Circle().fill(Cumbre.score(score)).frame(width: 10, height: 10)
            Text(L(key)).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
        }
    }
}
