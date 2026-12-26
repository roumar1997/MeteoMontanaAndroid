import Shared
import SwiftUI

private let thumb = RoundedRectangle(cornerRadius: 12, style: .continuous)

/// Las fotos de la piedra: elegir una, añadir, ordenar y cambiarla; debajo, la elegida con sus líneas dibujadas.
struct StoneFacesCard: View {
    @ObservedObject var editor: StoneEditor
    @State private var asking = false
    @State private var adding = false
    @State private var removing = false
    @State private var unreadable = false
    @State private var cameraDenied = false

    var body: some View {
        let face = editor.faces[editor.face]
        PageCard(L("pr_photos")) {
            FaceStrip(faces: editor.faces, selected: editor.face, onSelect: { editor.open(face: $0) }) {
                Button { adding = true } label: {
                    Image(systemName: "plus").font(.system(size: 19, weight: .medium)).foregroundStyle(Cumbre.onSoftTerra)
                        .frame(width: 66, height: 56).background(Cumbre.softTerra, in: thumb)
                }
                .buttonStyle(.plain).accessibilityLabel(L("pr_add_photo"))
            }
            if editor.faces.count > 1 { order }
            if face.hasPhoto {
                Button { editor.draw(nil) } label: { FacePhoto(face: face) { editor.number($0) } }.buttonStyle(.plain).accessibilityLabel(L("pr_draw"))
                    .frame(maxWidth: .infinity)
                if face.replaced { SheetNote(L("pr_photo_replaced")) }
                WeightedRow(spacing: 8) {
                    WideButton(L("pr_change_photo"), look: .soft) { asking = true }.rowWeight(1)
                    if !face.blocks.isEmpty { WideButton(L("pr_draw")) { editor.draw(nil) }.rowWeight(1.2) }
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
        .stonePhoto(isPresented: $asking, unreadable: $unreadable, denied: $cameraDenied) { image, aspect in
            let first = !face.hasPhoto
            editor.setPhoto(image, aspect: aspect, on: face.id)
            // La primera foto de una piedra que no tenía: a sus líneas.
            if first { editor.showFirst() }
        }
        .stonePhoto(isPresented: $adding, unreadable: $unreadable, denied: $cameraDenied) { editor.addPhoto($0, aspect: $1) }
        .cameraDeniedSheet($cameraDenied)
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

}

extension View {
    /// Cámara o galería para una foto de la piedra. Quien la recibe escribe en el editor, que es un objeto: la cámara y la galería
    /// son UIKit, y desde ahí un `@State` a veces no repinta.
    func stonePhoto(isPresented: Binding<Bool>, unreadable: Binding<Bool>, denied: Binding<Bool>, onPhoto: @escaping (UIImage, String?) -> Void) -> some View {
        photoSourceSheet(isPresented: isPresented, onCamera: {
            unreadable.wrappedValue = false
            CameraAccess.request { granted in
                guard granted else { denied.wrappedValue = true; return }
                presentSystemCamera(context: "piedra") { image in onPhoto(image, nil) }
            }
        }, onGallery: {
            unreadable.wrappedValue = false
            presentPhotoPickerResult { result in
                guard let result else { return }
                Task { @MainActor in
                    // Solo la imagen: la piedra ya está colocada, y las fotos que pasa otra persona no dicen dónde se hicieron.
                    guard let taken = await PhotoExifReader.readImagen(result) else { unreadable.wrappedValue = true; return }
                    onPhoto(taken.image, PhotoPlacement.shared.aspectFromCameraDirection(cameraDegrees: taken.cameraDegrees.map { KotlinFloat(float: $0) }))
                }
            }
        })
    }
}

/// Las fotos en fila, para pasar de una a otra; `more` = lo que va detrás de la última.
struct FaceStrip<More: View>: View {
    let faces: [BoulderFaceForm]
    let selected: Int
    let onSelect: (Int) -> Void
    @ViewBuilder let more: () -> More

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Array(faces.enumerated()), id: \.element.id) { i, f in FaceThumb(face: f, index: i, on: i == selected) { onSelect(i) } }
                more()
            }
        }
    }
}

/// Una foto de la piedra en pequeño, con un ✓ cuando ya está dibujada entera: de un vistazo se ve cuál falta.
private struct FaceThumb: View {
    let face: BoulderFaceForm
    let index: Int
    let on: Bool
    let action: () -> Void

    private var drawn: Bool { face.hasPhoto && !face.blocks.isEmpty && !face.undrawn }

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
                Text(drawn ? "\(index + 1) ✓" : "\(index + 1)").font(.system(size: 11, weight: .bold)).foregroundStyle(.white).padding(.horizontal, 6).padding(.vertical, 1)
                    .background(Color.black.opacity(0.62), in: RoundedRectangle(cornerRadius: 8)).padding(4)
            }
            .overlay(thumb.strokeBorder(on ? Cumbre.terra : .clear, lineWidth: 2)).contentShape(thumb)
        }
        .buttonStyle(.plain).accessibilityLabel(L("fl_photo_number", index + 1)).accessibilityValue(L(drawn ? "pr_drawn" : "pr_not_drawn")).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// La foto entera con sus líneas, sin gestos y sin pasar de media pantalla: debajo tienen que verse las líneas. Tocarla lleva a dibujar.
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
        .allowsHitTesting(false).aspectRatio(size.width / max(size.height, 1), contentMode: .fit).frame(maxWidth: 250 * size.width / max(size.height, 1))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous)).contentShape(Rectangle())
        .overlay { if image == nil { ProgressView().tint(.white) } }
        .task(id: face.existingPhoto) {
            loaded = nil
            guard let path = face.existingPhoto else { return }
            loaded = await ImageCache.image(path, maxPixel: ImageCache.editorMaxPixel)
        }
    }
}
