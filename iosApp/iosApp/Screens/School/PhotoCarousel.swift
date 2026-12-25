import Shared
import SwiftUI

/// Una foto del carrusel y los números de línea que lleva dibujados.
struct CarouselPhoto: Equatable {
    let url: String
    let firstNumber: Int
    let count: Int
    /// −1 cuando la piedra se numera de derecha a izquierda.
    var step = 1

    var numbers: String {
        let last = firstNumber + step * max(count - 1, 0)
        return count <= 1 ? "\(firstNumber)" : "\(min(firstNumber, last))–\(max(firstNumber, last))"
    }
}

/// Las fotos de una piedra, cada una a todo el ancho y con su propia proporción; una muy alta se queda en parte de la pantalla
/// (`PhotoFill.kt`). Con varias: se pasan con el dedo o con las miniaturas, que van encima: debajo de una foto alta no se verían.
/// Gemelo de `PhotoCarousel.kt`.
struct PhotoCarousel<Page: View>: View {
    let photos: [CarouselPhoto]
    @Binding var current: Int
    /// Ancho entre alto de cada foto, según se van cargando.
    let ratios: [Int: CGFloat]
    @ViewBuilder var page: (Int) -> Page

    private static var shape: RoundedRectangle { RoundedRectangle(cornerRadius: 16, style: .continuous) }
    @State private var width = UIScreen.main.bounds.width
    /// La forma del hueco de cada foto.
    private func ratio(_ i: Int) -> CGFloat {
        CGFloat(Shared.PhotoFill.shared.frameRatio(photoRatio: Double(max(ratios[i] ?? 0.75, 0.05)), width: Double(width), screenHeight: Double(UIScreen.main.bounds.height)))
    }

    var body: some View {
        shown.background {
            GeometryReader { geo in Color.clear.onChange(of: geo.size.width, initial: true) { _, now in if now > 1 { width = now } } }
        }
    }

    @ViewBuilder private var shown: some View {
        if photos.count == 1 {
            Color.clear.aspectRatio(ratio(0), contentMode: .fit).overlay { page(0) }.clipShape(Self.shape)
        } else if photos.count > 1 {
            VStack(spacing: 8) {
                thumbs
                pager
            }
        }
    }

    private var pager: some View {
        Color.clear.aspectRatio(ratio(current), contentMode: .fit)
            .overlay {
                GeometryReader { geo in
                    ScrollView(.horizontal, showsIndicators: false) {
                        LazyHStack(alignment: .top, spacing: 8) {
                            ForEach(photos.indices, id: \.self) { i in
                                page(i).frame(width: geo.size.width, height: geo.size.width / ratio(i)).clipShape(Self.shape)
                                    .frame(height: geo.size.height, alignment: .top)
                            }
                        }
                        .scrollTargetLayout()
                    }
                    .scrollTargetBehavior(.viewAligned)
                    .scrollPosition(id: Binding<Int?>(get: { current }, set: { if let next = $0 { current = next } }))
                }
            }
            .clipShape(Self.shape)
            .overlay(alignment: .topTrailing) {
                Text(L("fl_photo_n_of", current + 1, photos.count)).font(.system(size: 12, weight: .semibold)).foregroundStyle(.white)
                    .padding(.horizontal, 10).padding(.vertical, 4).background(.black.opacity(0.62), in: Capsule())
                    .padding(8).allowsHitTesting(false)
            }
            .animation(.easeInOut(duration: 0.2), value: current)
    }

    private var thumbs: some View {
        ViewThatFits(in: .horizontal) {
            thumbRow
            ScrollView(.horizontal, showsIndicators: false) { thumbRow }
        }
    }

    private var thumbRow: some View {
        HStack(spacing: 8) {
            ForEach(photos.indices, id: \.self) { i in
                let on = i == current
                Button { withAnimation { current = i } } label: {
                    PhotoFill(path: photos[i].url, maxPixel: 240).frame(width: 56, height: 46)
                        .overlay(alignment: .bottomTrailing) {
                            Text(photos[i].numbers).font(.system(size: 11, weight: .bold)).foregroundStyle(.white)
                                .padding(.horizontal, 6).padding(.vertical, 2).background(.black.opacity(0.62), in: Capsule()).padding(4)
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(on ? Cumbre.terra : .clear, lineWidth: 2))
                        .opacity(on ? 1 : 0.6)
                }
                .buttonStyle(.plain).accessibilityLabel(L("fl_photo_number", i + 1)).accessibilityAddTraits(on ? .isSelected : [])
            }
        }
    }
}

/// Una foto que llena su hueco, recortada.
struct PhotoFill: View {
    let path: String
    var maxPixel = ImageCache.displayMaxPixel
    @State private var image: UIImage?
    var body: some View {
        Cumbre.paper
            .overlay { if let image { Image(uiImage: image).resizable().scaledToFill() } }
            .clipped()
            .task(id: path) { image = await ImageCache.image(path, maxPixel: maxPixel) }
    }
}

/// Una foto con sus líneas pintadas encima. Dice su proporción al cargar para que el marco se ajuste a ella y los trazos
/// (0–1 sobre la foto) caigan en su sitio.
struct TopoFill: View {
    let photo: String
    let vias: [TopoVia]
    let onRatio: (CGFloat) -> Void
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            Cumbre.paper
            if let image {
                WholePhoto(image: image) {
                    Image(uiImage: image).resizable()
                        .overlay {
                            Canvas { ctx, size in
                                TopoPainter.paint(GraphicsContextTarget(ctx: ctx), vias: vias, size: size, style: .photo)
                            }
                        }
                }
            }
        }
        .task(id: photo) {
            let limit = ImageCache.displayMaxPixel
            let loaded = ImageCache.cached(photo, maxPixel: limit)
            let picture: UIImage?
            if let loaded { picture = loaded } else { picture = await ImageCache.image(photo, maxPixel: limit) }
            guard let picture, picture.size.height > 0 else { return }
            onRatio(picture.size.width / picture.size.height)
            image = picture
        }
    }
}

/// La foto entera dentro de su hueco. Si el hueco no tiene su forma, lo que sobra se llena con ella misma desenfocada: nunca con
/// franjas negras a los lados.
struct WholePhoto<Photo: View>: View {
    let image: UIImage
    @ViewBuilder let photo: () -> Photo

    var body: some View {
        GeometryReader { geo in
            let box = geo.size
            let ratio = image.size.width / max(image.size.height, 1)
            let same = abs(box.width / max(box.height, 1) - ratio) < 0.01 * ratio
            let width = same ? box.width : min(box.width, box.height * ratio)
            ZStack {
                if !same {
                    Image(uiImage: image).resizable().scaledToFill().frame(width: box.width, height: box.height)
                        .blur(radius: 22, opaque: true).overlay(Color(hex: 0x141412).opacity(0.4)).clipped().accessibilityHidden(true)
                }
                photo().frame(width: width, height: same ? box.height : width / max(ratio, 0.01))
            }
            .frame(width: box.width, height: box.height)
        }
    }
}
