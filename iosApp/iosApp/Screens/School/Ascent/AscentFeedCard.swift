import SwiftUI
import UIKit

/// La foto, si se comparte en el feed y lo que se quiera contar.
struct AscentFeedCard: View {
    let photo: UIImage?
    @Binding var share: Bool
    @Binding var caption: String
    let canPublish: Bool
    let offMessage: String?
    /// De qué línea es la foto, para no enseñar nunca la de otra.
    let photoKey: String
    @State private var cameraDenied = false

    private static let maxCaption = 500

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if canPublish {
                photoRow
                Rectangle().fill(Cumbre.rule).frame(height: 1)
            }
            HStack(spacing: 12) {
                Image(systemName: "square.stack").font(.system(size: 18)).foregroundStyle(Cumbre.terra).frame(width: 24)
                Text(L("fl_share_feed")).font(.system(size: 15.5)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                CumbreSwitch(on: Binding(get: { share && canPublish }, set: { share = $0 })).disabled(!canPublish).accessibilityLabel(L("fl_share_feed"))
            }
            if !canPublish {
                FeatureOffNotice(message: offMessage)
            } else if share {
                SheetField(L("fl_caption_hint"), text: $caption, maxLines: 5)
                    .onChange(of: caption) { _, text in if text.count > Self.maxCaption { caption = String(text.prefix(Self.maxCaption)) } }
                MentionSuggestionsView(text: $caption)
            } else if photo != nil {
                MutedText(L("fl_photo_needs_feed"), lines: 3)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard()
        .guideTarget("ascent.share")
        .sheet(isPresented: $cameraDenied) { cameraSheet }
    }

    private var photoRow: some View {
        Menu {
            Button { takePhoto() } label: { Label(L("feed_take_photo"), systemImage: "camera") }
            Button { presentSystemPhotoPicker(context: photoKey) { _ in } } label: { Label(L("feed_pick_from_gallery"), systemImage: "photo.on.rectangle") }
            if photo != nil {
                Button(role: .destructive) { CapturedPhotoStore.forget() } label: { Label(L("fl_remove_photo"), systemImage: "trash") }
            }
        } label: {
            HStack(spacing: 12) {
                if let photo {
                    Image(uiImage: photo).resizable().scaledToFill().frame(width: 48, height: 48).clipShape(RoundedRectangle(cornerRadius: 12))
                } else {
                    Image(systemName: "camera").font(.system(size: 18)).foregroundStyle(Cumbre.terra).frame(width: 24)
                }
                Text(L(photo == nil ? "fl_add_photo" : "fl_photo_set")).font(.system(size: 15.5)).foregroundStyle(Cumbre.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            }
            .frame(minHeight: 40).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func takePhoto() {
        CameraAccess.request { granted in
            guard granted else { cameraDenied = true; return }
            presentSystemCamera(context: photoKey) { _ in }
        }
    }

    /// iOS no vuelve a preguntar: hay que ir a Ajustes.
    private var cameraSheet: some View {
        FloatingSheet(title: L("Cumbre necesita acceso a la cámara")) {
            SheetNote(L("Activa el permiso de cámara en Ajustes para añadir la foto de celebración."))
        } footer: {
            WideButton(L("pf_settings")) {
                cameraDenied = false
                if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
            }
        }
    }
}
