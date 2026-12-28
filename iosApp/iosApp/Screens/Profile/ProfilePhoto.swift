import SwiftUI
import Shared

/// Foto elegida, pendiente de recortar.
struct AvatarCrop: Identifiable { let id = UUID(); let image: UIImage }

/// La foto del perfil. La mía se toca para cambiarla o verla; la de otra persona, para verla.
struct ProfilePhoto: View {
    let person: ProfilePerson
    var size: CGFloat = 58
    var animated = false
    /// Con «Cambiar foto» escrito debajo, para la página de editar.
    var asButton = false
    let onChanged: () -> Void
    @State private var menu = false
    @State private var zoom = false
    @State private var crop: AvatarCrop?
    @State private var uploading = false
    @State private var failed = false

    private var canChange: Bool { person.own && !person.offline }
    private var hasPhoto: Bool { person.photoUrl?.nilIfBlank != nil }

    var body: some View {
        VStack(spacing: 14) {
            avatar
            if asButton { WideButton(L(uploading ? "edit_profile_screen_v3_subiendo_foto" : "profile_photo_change"), look: .soft, enabled: !uploading, icon: "camera", action: pick) }
        }
        .sheet(isPresented: $menu) {
            FloatingSheet(title: L("profile_photo_title")) {
                SheetAction(icon: "photo", label: L("profile_photo_change")) { then(pick) }
                if hasPhoto { SheetAction(icon: "arrow.up.left.and.arrow.down.right", label: L("profile_photo_view")) { then { zoom = true } } }
            }
        }
        .fullScreenCover(isPresented: $zoom) { FullScreenPhotoView(photoUrl: person.photoUrl ?? "") { zoom = false } }
        .fullScreenCover(item: $crop) { c in
            ImageCropView(image: c.image, onCancel: { crop = nil }, onDone: { cropped in crop = nil; Task { await change(cropped) } })
        }
        .sheet(isPresented: $failed) { FloatingSheet(title: L("profile_photo_error_title")) { SheetNote(L("profile_photo_error_body")) } }
    }

    private var avatar: some View {
        Button { if canChange { menu = true } else { zoom = true } } label: {
            AvatarCircle(url: person.photoUrl, size: size, uid: person.uid, name: person.name, animated: animated)
                .overlay {
                    if uploading {
                        ZStack { Circle().fill(.black.opacity(0.35)); ProgressView().tint(.white) }.frame(width: size, height: size)
                    }
                }
                .overlay(alignment: .bottomTrailing) {
                    // Una cámara pequeña: que se vea que la foto se puede tocar.
                    if canChange {
                        Image(systemName: "camera.fill").font(.system(size: 9, weight: .bold)).foregroundStyle(.white)
                            .frame(width: 20, height: 20).background(Cumbre.terra, in: Circle())
                            .overlay(Circle().stroke(Cumbre.bg, lineWidth: 2)).accessibilityHidden(true)
                    }
                }
                .contentShape(Circle())
        }
        .buttonStyle(.plain).disabled(!canChange && !hasPhoto).accessibilityLabel(L("profile_photo_title"))
    }

    /// Una hoja no puede abrir otra cosa hasta que se ha ido.
    private func then(_ next: @escaping () -> Void) {
        menu = false
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: next)
    }

    private func pick() {
        presentPhotoPickerResult { result in
            guard let provider = result?.itemProvider, provider.canLoadObject(ofClass: UIImage.self) else { return }
            provider.loadObject(ofClass: UIImage.self) { image, _ in
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { if let image = image as? UIImage { crop = AvatarCrop(image: image) } else { failed = true } }
            }
        }
    }

    /// Se guarda SOLO la foto: el servidor deja igual lo que no se manda.
    private func change(_ image: UIImage) async {
        uploading = true
        defer { uploading = false }
        do {
            let url = try await StorageUploader.uploadProfilePhoto(image)
            _ = try await AppDependencies.shared.container.updateMyProfile.invoke(req: UpdateProfileRequest(
                username: nil, displayName: nil, bio: nil, topGrade: nil, isPublic: nil, photoUrl: url, gender: nil, gearJson: nil))
            onChanged()
        } catch { failed = true }
    }
}
