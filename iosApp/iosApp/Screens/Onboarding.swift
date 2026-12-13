import SwiftUI

/// Estado vacío que ENSEÑA: icono en círculo + título + mensaje + acción opcional.
/// Espejo de EmptyState.kt de Android.
struct EmptyStateView: View {
    let icon: String          // SF Symbol
    let title: String
    let message: String
    var actionLabel: String? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 12) {
            ZStack {
                Circle().fill(Cumbre.terra.opacity(0.10)).frame(width: 72, height: 72)
                Image(systemName: icon).font(.system(size: 30)).foregroundStyle(Cumbre.terra)
            }
            Text(title).font(.system(size: 17, weight: .semibold))
                .foregroundStyle(Cumbre.ink).multilineTextAlignment(.center)
            Text(message).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                .multilineTextAlignment(.center)
            if let actionLabel, let action {
                Button(action: action) {
                    Text(actionLabel).font(Cumbre.mono(13, .bold)).tracking(0.8)
                        .foregroundStyle(.white)
                        .padding(.horizontal, 16).padding(.vertical, 10)
                        .background(Cumbre.terraFill, in: RoundedRectangle(cornerRadius: 2))
                }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 32).padding(.vertical, 48)
    }
}

/// Lo usa "Volver a ver las pistas" del perfil.
enum Hints {
    static func resetAll() {
        // El "?" vuelve a parpadear y la guía de Escuelas vuelve a salir sola una vez.
        GuideStore.resetAll()
    }
}
