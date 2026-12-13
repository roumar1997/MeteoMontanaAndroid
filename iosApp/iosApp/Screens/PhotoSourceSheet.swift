import SwiftUI

/// Hoja inferior de Cumbre con un título y tarjetas de opción (espejo de `OptionsSheet` en Android).
struct OptionsSheet<Content: View>: View {
    let title: String
    @ViewBuilder var options: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title).font(Cumbre.mono(11, .bold)).tracking(1.2).foregroundStyle(Cumbre.terra)
            options()
            Spacer(minLength: 0)
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Cumbre.bg.ignoresSafeArea())
    }
}

/// Opción como tarjeta redondeada: icono en círculo, título, explicación y flecha.
struct OptionCard: View {
    let icon: String
    let title: String
    var detail: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.system(size: 18))
                    .foregroundStyle(Cumbre.terra)
                    .frame(width: 44, height: 44)
                    .background(Cumbre.terraBg, in: Circle())
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    if let detail {
                        Text(detail).font(.system(size: 13)).foregroundStyle(Cumbre.ink3)
                    }
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 8)
                Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Cumbre.ink3)
            }
            .padding(12)
            .background(Cumbre.dyn(0xFFFFFF, 0x211F19), in: RoundedRectangle(cornerRadius: 20))
        }
        .buttonStyle(.plain)
    }
}

/// «¿Cómo quieres la foto?»: cámara o galería, igual en los tres sitios donde se pide.
/// La acción elegida se lanza cuando la hoja YA se ha cerrado: con ella en pantalla, la cámara y el selector
/// del sistema no llegan a presentarse.
private struct PhotoSourceModifier: ViewModifier {
    @Binding var isPresented: Bool
    let onCamera: () -> Void
    let onGallery: () -> Void
    let onCancel: () -> Void

    @State private var chosen: (() -> Void)?

    func body(content: Content) -> some View {
        content.sheet(isPresented: $isPresented, onDismiss: {
            if let action = chosen { chosen = nil; action() } else { onCancel() }
        }) {
            OptionsSheet(title: L("¿CÓMO QUIERES LA FOTO?")) {
                OptionCard(icon: "camera", title: L("Hacer foto ahora")) {
                    chosen = onCamera
                    isPresented = false
                }
                OptionCard(icon: "photo.on.rectangle", title: L("Elegir de galería")) {
                    chosen = onGallery
                    isPresented = false
                }
            }
            .presentationDetents([.height(230)])
        }
    }
}

extension View {
    func photoSourceSheet(isPresented: Binding<Bool>, onCamera: @escaping () -> Void,
                          onGallery: @escaping () -> Void, onCancel: @escaping () -> Void = {}) -> some View {
        modifier(PhotoSourceModifier(isPresented: isPresented, onCamera: onCamera,
                                     onGallery: onGallery, onCancel: onCancel))
    }
}
