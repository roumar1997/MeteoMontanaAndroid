import Photos
import SwiftUI

/// Tamaño de la imagen: historia (9:16) o publicación (4:5). Se dibuja en unidades de 360 de ancho y sale a 1080 px.
enum ShareFormat: CGFloat, Hashable {
    case story = 640, post = 450

    static let width: CGFloat = 360
    /// 3 da los 1080 px justos. No se sube: con una imagen más grande, WhatsApp e Instagram se cerraban sin compartir.
    static let scale: CGFloat = 3

    var height: CGFloat { rawValue }
}

/// Pantalla de compartir: la imagen tal como va a salir, lo que se puede cambiar y a dónde mandarla. Gemela de `SharePage.kt`.
struct SharePage<Card: View, Options: View>: View {
    let format: ShareFormat
    let content: ShareText
    var title = L("fl_share_title")
    let onClose: () -> Void
    @ViewBuilder var options: () -> Options
    @ViewBuilder var card: () -> Card
    @StateObject private var loads = ShareLoads()

    var body: some View {
        FullPage(title, onClose: onClose) {
            preview.padding(.top, 4)
            VStack(spacing: 8) { options() }.padding(.top, 6)
            targets.padding(.top, 10)
        }
    }

    /// La tarjeta a su tamaño real; encogida para enseñarla, lo que se ve es exactamente lo que se manda.
    private var picture: some View {
        ZStack(alignment: .topLeading) { card() }
            .frame(width: ShareFormat.width, height: format.height, alignment: .topLeading)
            .background(Color(hex: 0x26241D)).clipped()
            .environment(\.colorScheme, .light).environment(\.dynamicTypeSize, .large).environmentObject(loads)
    }

    private var preview: some View {
        GeometryReader { geo in
            let shown = min(geo.size.width, 340)
            picture.scaleEffect(shown / ShareFormat.width, anchor: .topLeading)
                .frame(width: shown, height: shown * format.height / ShareFormat.width, alignment: .topLeading)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous)).shadow(color: .black.opacity(0.25), radius: 8, y: 3)
        }
        .aspectRatio(ShareFormat.width / format.height, contentMode: .fit)
        .containerRelativeFrame(.horizontal) { width, _ in min(width * (format == .story ? 0.72 : 0.8), 340) }
        .accessibilityElement(children: .ignore).accessibilityLabel(title)
    }

    // Instagram y WhatsApp salen en el menú del iPhone: abrirlas directamente perdía el texto con el enlace.
    private var targets: some View {
        VStack(spacing: 8) {
            WideButton(L("fl_share_title"), enabled: loads.ready, icon: "square.and.arrow.up") { if let image { shareItems([image, content.text]) } }
            WeightedRow(spacing: 8) {
                WideButton(L("fl_copy_link"), look: .soft, icon: "link") {
                    UIPasteboard.general.string = content.link
                    ErrorPresenter.shared.show(L("fl_copied"), error: false)
                }
                .rowWeight(1)
                WideButton(L("fl_share_save"), look: .soft, enabled: loads.ready, icon: "arrow.down.circle") { Task { await save() } }.rowWeight(1)
            }
        }
    }

    @MainActor private var image: UIImage? {
        let renderer = ImageRenderer(content: picture)
        renderer.scale = ShareFormat.scale
        renderer.isOpaque = true
        return renderer.uiImage
    }

    @MainActor private func save() async {
        guard let image else { return }
        let access = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard access == .authorized || access == .limited else {
            ErrorPresenter.shared.show(L("Cumbre no puede guardar fotos. Dale permiso en los Ajustes del iPhone."))
            return
        }
        let done: Void? = try? await PHPhotoLibrary.shared().performChanges { PHAssetChangeRequest.creationRequestForAsset(from: image) }
        ErrorPresenter.shared.show(L(done == nil ? "error_unknown" : "fl_share_saved"), error: done == nil)
    }
}

/// Una fila de opciones centrada; baja de línea si no cabe.
struct ShareChoices<T: Hashable>: View {
    let options: [(T, String)]
    let selected: T
    var icon: ((T) -> String)?
    let onPick: (T) -> Void

    var body: some View {
        FlowLayoutView(spacing: 6) {
            ForEach(options, id: \.0) { value, label in ShareChip(label: label, on: value == selected, icon: icon?(value)) { onPick(value) } }
        }
    }
}

struct ShareChip: View {
    let label: String
    let on: Bool
    var icon: String?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let icon { Image(systemName: icon).font(.system(size: 14, weight: .medium)) }
                Text(label).font(.system(size: 13, weight: .semibold))
            }
            .foregroundStyle(on ? Color.white : Cumbre.ink2).padding(.horizontal, 14).frame(minHeight: 38)
            .background(on ? Cumbre.terraFill : Cumbre.cardBg, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Historia o publicación.
struct ShareFormatChoices: View {
    @Binding var format: ShareFormat
    var body: some View {
        ShareChoices(options: [(.story, L("fl_share_story")), (.post, L("fl_share_post"))], selected: format) { format = $0 }
    }
}
