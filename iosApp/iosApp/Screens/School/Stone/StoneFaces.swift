import Shared
import SwiftUI

/// Una línea de la piedra: su número en toda la piedra y su posición dentro de su foto (la que usa el diario si no tiene nombre).
struct StoneLine: Identifiable {
    let line: BlockLine
    let number: Int
    let indexInFace: Int
    var id: String { line.id }
    /// Su nombre; sin él, «Vía N» con su posición en la foto, que es como sale en el diario.
    var title: String { line.name.trimmingCharacters(in: .whitespaces).isEmpty ? L("esc_line_n", indexInFace + 1) : line.name }
}

/// Una foto de la piedra (o las líneas que no tienen ninguna) con sus líneas ya numeradas.
struct StoneFace: Identifiable {
    let id: Int
    let photo: String?
    let lines: [StoneLine]
    let step: Int

    /// Las líneas como se pintan sobre la foto: la elegida va gruesa y las demás se apagan.
    func vias(selected: String?) -> [TopoVia] {
        let focused = lines.contains { $0.line.id == selected }
        return lines.map { l in
            TopoVia(number: l.number, grade: l.line.grade, startType: l.line.startType, points: TopoParse.points(l.line.linePath),
                    muted: focused && l.line.id != selected)
        }
    }
}

extension Block {
    /// Las fotos en el orden en que se pusieron; los números siguen de una a otra, igual que en la guía.
    var stoneFaces: [StoneFace] {
        let faces = facesOrDerived().sorted { $0.sortOrder < $1.sortOrder }
        let counts = faces.map { KotlinInt(int: Int32($0.lines.count)) }
        let descending = LineNumbering.shared.descends(block: self)
        let step = Int(LineNumbering.shared.step(descending: descending))
        return faces.enumerated().map { f, face in
            let lines = face.lines.enumerated().map { i, line in
                StoneLine(line: line, number: Int(LineNumbering.shared.number(counts: counts, face: Int32(f), index: Int32(i), descending: descending)), indexInFace: i)
            }
            let photo = (face.photoPath ?? "").isEmpty ? nil : face.photoPath
            return StoneFace(id: f, photo: photo, lines: lines, step: step)
        }
        .filter { $0.photo != nil || !$0.lines.isEmpty }
    }

    /// El nombre de una línea en la ficha; sin él, «Vía N».
    func lineTitle(_ line: BlockLine) -> String {
        let position = facesOrDerived().compactMap { f in f.lines.firstIndex { $0.id == line.id } }.first ?? 0
        return StoneLine(line: line, number: position + 1, indexInFace: position).title
    }

    /// Una línea por su id o, en enlaces antiguos, por su nombre.
    func lineId(matching key: String?) -> String? {
        guard let key = key?.trimmingCharacters(in: .whitespaces), !key.isEmpty else { return nil }
        return lines.first { $0.id == key }?.id
            ?? lines.first { $0.name.trimmingCharacters(in: .whitespaces).caseInsensitiveCompare(key) == .orderedSame }?.id
    }
}

extension Array where Element == StoneFace {
    var withPhoto: [StoneFace] { filter { $0.photo != nil } }
    /// En qué página del carrusel está esa línea; nil si su cara no tiene foto.
    func page(of lineId: String?) -> Int? { withPhoto.firstIndex { f in f.lines.contains { $0.line.id == lineId } } }
}

/// Las fotos de la piedra con sus líneas: se pasan con el dedo y se amplían con dos. Gemelo de `StonePhotos.kt`.
struct StonePhotos: View {
    let faces: [StoneFace]
    @Binding var page: Int
    let selected: String?
    @State private var ratios: [Int: CGFloat] = [:]

    var body: some View {
        let shown = faces.withPhoto
        if shown.isEmpty {
            VStack(spacing: 6) {
                Image(systemName: "mountain.2").font(.system(size: 28))
                Text(L("fl_stone_no_photo")).font(.system(size: 13.5)).multilineTextAlignment(.center)
            }
            .foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity).padding(24).floatingCard()
        } else {
            PhotoCarousel(photos: shown.map { CarouselPhoto(url: $0.photo ?? "", firstNumber: $0.lines.first?.number ?? 1, count: $0.lines.count, step: $0.step) },
                          current: $page, ratios: ratios) { i in
                TopoZoom(photo: shown[i].photo ?? "", vias: shown[i].vias(selected: selected)) { ratios[i] = $0 }
            }
        }
    }
}

/// Una foto con sus líneas que se amplía con dos dedos. Dice su proporción al cargar para que el marco se ajuste a ella.
struct TopoZoom: View {
    let photo: String
    let vias: [TopoVia]
    let onRatio: (CGFloat) -> Void
    @State private var image: UIImage?
    @State private var attempt = PhotoAttempt()

    var body: some View {
        ZStack {
            Cumbre.paper
            if let image { WholePhoto(image: image) { TopoCanvas(image: image, scene: TopoScene(vias: vias)) } }
            else if attempt.failed { PhotoRetry { attempt.again() } }
        }
        .task(id: attempt.key(photo)) {
            guard let picture = await ImageCache.image(photo, maxPixel: ImageCache.editorMaxPixel), picture.size.height > 0 else { return attempt.fail() }
            onRatio(picture.size.width / picture.size.height)
            image = picture
        }
    }
}

/// Cabecera de un grupo de líneas: la miniatura de su foto y cuántas hay. Tocarla lleva a esa foto.
struct FaceHeader: View {
    let face: StoneFace
    let number: Int
    let count: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if let photo = face.photo {
                    PhotoFill(path: photo, maxPixel: 140).frame(width: 32, height: 27).clipShape(RoundedRectangle(cornerRadius: 7))
                }
                Text(face.photo != nil ? L("fl_photo_number", number) : L("fl_no_photo")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
                Text(count).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14).padding(.top, 10).padding(.bottom, 4).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
