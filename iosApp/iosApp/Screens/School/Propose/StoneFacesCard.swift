import Shared
import SwiftUI

private let thumb = RoundedRectangle(cornerRadius: 12, style: .continuous)

/// Las fotos de la piedra: elegir una, añadir, ordenar y cambiarla; debajo, la elegida con sus líneas dibujadas.
struct StoneFacesCard: View {
    @ObservedObject var editor: StoneEditor
    let onDraw: () -> Void
    @State private var asking = false
    @State private var removing = false
    @State private var unreadable = false

    var body: some View {
        let face = editor.faces[editor.face]
        PageCard(L("pr_photos")) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Array(editor.faces.enumerated()), id: \.element.id) { i, f in FaceThumb(face: f, index: i, on: i == editor.face) { editor.open(face: i) } }
                    Button { editor.addFace() } label: {
                        Image(systemName: "plus").font(.system(size: 19, weight: .medium)).foregroundStyle(Cumbre.onSoftTerra)
                            .frame(width: 66, height: 56).background(Cumbre.softTerra, in: thumb)
                    }
                    .buttonStyle(.plain).accessibilityLabel(L("pr_add_photo"))
                }
            }
            if editor.faces.count > 1 { order }
            if face.hasPhoto {
                Button(action: onDraw) { FacePhoto(face: face) { editor.number($0) } }.buttonStyle(.plain).accessibilityLabel(L("pr_draw"))
                if face.replaced { SheetNote(L("pr_photo_replaced")) }
                WeightedRow(spacing: 8) {
                    WideButton(L("pr_change_photo"), look: .soft) { asking = true }.rowWeight(1)
                    if !face.blocks.isEmpty { WideButton(L("pr_draw"), action: onDraw).rowWeight(1.2) }
                }
            } else {
                Button { asking = true } label: {
                    VStack(spacing: 8) {
                        Image(systemName: "camera").font(.system(size: 25))
                        Text(L("pr_put_photo")).font(.system(size: 15, weight: .semibold))
                    }
                    .foregroundStyle(Cumbre.onSoftTerra).frame(maxWidth: .infinity).padding(28)
                    .background(Cumbre.softTerra, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
                .buttonStyle(.plain)
            }
            if unreadable { Text(L("pr_photo_unreadable")).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad) }
        }
        .photoSourceSheet(isPresented: $asking, onCamera: { shoot(face.id) }, onGallery: { pick(face.id) })
        .sheet(isPresented: $removing) {
            ConfirmSheet(title: L("pr_photo_remove"), text: L("pr_photo_remove_note"), confirm: L("pr_photo_remove")) { editor.removeFace() }
        }
    }

    private var order: some View {
        HStack(spacing: 0) {
            Text(L("pr_photo_of", editor.face + 1, editor.faces.count)).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
            if editor.face > 0 { icon("chevron.left", "pr_photo_earlier") { editor.moveFace(by: -1) } }
            if editor.face < editor.faces.count - 1 { icon("chevron.right", "pr_photo_later") { editor.moveFace(by: 1) } }
            icon("trash", "pr_photo_remove", tint: Cumbre.bad) { removing = true }
        }
    }

    private func icon(_ name: String, _ key: String, tint: Color = Cumbre.ink2, action: @escaping () -> Void) -> some View {
        FloatingHeaderIcon(icon: name, label: L(key), tint: tint, action: action).frame(width: 44)
    }

    // El editor es un objeto: escribir en él desde la cámara o la galería, que son UIKit, sí repinta la página.
    private func shoot(_ id: UUID) {
        unreadable = false
        CameraAccess.request { granted in
            guard granted else { return }
            presentSystemCamera(context: "piedra-\(id)") { image in editor.setPhoto(image, aspect: nil, on: id) }
        }
    }

    private func pick(_ id: UUID) {
        unreadable = false
        presentPhotoPickerResult { result in
            guard let result else { return }
            Task { @MainActor in
                // Solo la imagen: la piedra ya está colocada, y las fotos que pasa otra persona no dicen dónde se hicieron.
                guard let taken = await PhotoExifReader.readImagen(result) else { unreadable = true; return }
                editor.setPhoto(taken.image, aspect: PhotoPlacement.shared.aspectFromCameraDirection(cameraDegrees: taken.cameraDegrees.map { KotlinFloat(float: $0) }), on: id)
            }
        }
    }
}

private struct FaceThumb: View {
    let face: BoulderFaceForm
    let index: Int
    let on: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            ZStack {
                Cumbre.bg
                if let photo = face.photo { Image(uiImage: photo).resizable().scaledToFill() }
                else if let path = face.existingPhoto { PhotoFill(path: path, maxPixel: 220) }
                else { Image(systemName: "photo").font(.system(size: 17)).foregroundStyle(Cumbre.ink2) }
            }
            .frame(width: 66, height: 56).clipShape(thumb)
            .overlay(alignment: .bottomTrailing) {
                Text("\(index + 1)").font(.system(size: 11, weight: .bold)).foregroundStyle(.white).padding(.horizontal, 6).padding(.vertical, 1)
                    .background(Color.black.opacity(0.62), in: RoundedRectangle(cornerRadius: 8)).padding(4)
            }
            .overlay(thumb.strokeBorder(on ? Cumbre.terra : .clear, lineWidth: 2)).contentShape(thumb)
        }
        .buttonStyle(.plain).accessibilityLabel(L("fl_photo_number", index + 1)).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// La foto entera con sus líneas, sin gestos: tocarla lleva a dibujar.
private struct FacePhoto: View {
    let face: BoulderFaceForm
    let number: (Int) -> Int
    @State private var loaded: UIImage?

    var body: some View {
        let image = face.photo ?? loaded
        let size = image?.size ?? CGSize(width: 4, height: 3)
        TopoCanvas(image: image, scene: TopoScene(vias: face.blocks.enumerated().map { i, l in
            TopoVia(number: number(i), grade: l.grade, startType: l.startType, points: l.line)
        }))
        .allowsHitTesting(false).aspectRatio(size.width / max(size.height, 1), contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous)).contentShape(Rectangle())
        .overlay { if image == nil { ProgressView().tint(.white) } }
        .task(id: face.existingPhoto) {
            loaded = nil
            guard let path = face.existingPhoto else { return }
            loaded = await ImageCache.image(path, maxPixel: ImageCache.editorMaxPixel)
        }
    }
}
