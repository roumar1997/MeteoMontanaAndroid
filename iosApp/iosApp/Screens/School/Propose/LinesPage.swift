import SwiftUI

// Los colores del tema, como el resto de la app: la foto se ve igual sobre claro que sobre oscuro.
private let ink = Cumbre.ink
private let pill = Cumbre.cardBg

/// Las líneas de una foto, sobre ella. Gemela de `LinesPage.kt`.
struct LinesPage: View {
    @ObservedObject var editor: StoneEditor
    let title: String

    var body: some View {
        let face = editor.faces[editor.face]
        LinesBoard(face: face, first: face.lineToDraw(editor.target), number: { editor.number($0) }, title: title, done: L(editor.next.key),
                   onBack: { _ = editor.back() }, onChange: { editor.faces[editor.face].blocks = $0 },
                   onAdd: { editor.addLine() }, onData: { editor.show($0) }, onDone: { editor.advance() }) { EmptyView() }
            // Al añadir o quitar una línea se empieza otra hoja: el deshacer de antes ya no cuadraría con las que hay.
            .id(([face.id, editor.target] + face.blocks.map(\.id)).map { $0?.uuidString ?? "" }.joined())
    }
}

extension BoulderFaceForm {
    /// La pedida o, si no, la primera que falta por dibujar.
    func lineToDraw(_ id: UUID?) -> Int { blocks.firstIndex { $0.id == id } ?? blocks.firstIndex { $0.line.count < 2 } ?? 0 }
}

/// La foto entera, con lo de dibujar debajo. Cada trazo se guarda al soltar, así que volver no pierde
/// nada; para arrepentirse están «Deshacer» y «Borrar línea». `number` = número de la línea en la ficha.
struct LinesBoard<Strip: View>: View {
    let face: BoulderFaceForm
    let number: (Int) -> Int
    let title: String
    let done: String
    let onBack: () -> Void
    let onChange: ([BoulderBlockForm]) -> Void
    /// nil = aquí solo se dibuja.
    let onAdd: (() -> Void)?
    let onData: ((UUID) -> Void)?
    let onPhoto: (() -> Void)?
    /// El botón de arriba a la derecha; nil = hace lo mismo que la flecha.
    let onDone: (() -> Void)?
    let strip: Strip
    @StateObject private var drawing: TopoDrawing

    init(face: BoulderFaceForm, first: Int, number: @escaping (Int) -> Int, title: String, done: String, onBack: @escaping () -> Void,
         onChange: @escaping ([BoulderBlockForm]) -> Void, onAdd: (() -> Void)? = nil, onData: ((UUID) -> Void)? = nil, onPhoto: (() -> Void)? = nil,
         onDone: (() -> Void)? = nil, @ViewBuilder strip: () -> Strip) {
        self.face = face
        self.number = number
        self.title = title
        self.done = done
        self.onBack = onBack
        self.onChange = onChange
        self.onAdd = onAdd
        self.onData = onData
        self.onPhoto = onPhoto
        self.onDone = onDone
        self.strip = strip()
        _drawing = StateObject(wrappedValue: TopoDrawing(face.blocks.map(\.line), first: first))
    }

    private func keep() { onChange(zip(face.blocks, drawing.lines).map { line, points in var l = line; l.line = points; return l }) }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                FloatingHeaderIcon(icon: "chevron.left", label: L("pr_back"), tint: ink, action: onBack).frame(width: 44)
                Text(title).font(Cumbre.serif(20, .bold)).foregroundStyle(ink).lineLimit(1).minimumScaleFactor(0.6)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 4)
                FloatingTextButton(done, action: onDone ?? onBack)
            }
            .frame(minHeight: 56).padding(.horizontal, Floating.side)
            strip
            if face.hasPhoto {
                DrawingPhoto(face: face, drawing: drawing, number: number, onChanged: keep).frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                WideButton(L("pr_put_photo"), icon: "camera") { onPhoto?() }.padding(24).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            if onAdd != nil || face.blocks.count > 1 { picker }
            if face.hasPhoto, !face.blocks.isEmpty { tools }
        }
        .background(Cumbre.bg.ignoresSafeArea())
    }

    /// Qué línea se dibuja. Tocar la que ya está elegida abre sus datos.
    private var picker: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if let onAdd {
                    Button(action: onAdd) {
                        Text(L("pr_add_line_short")).font(.system(size: 14, weight: .semibold)).foregroundStyle(.white)
                            .padding(.horizontal, 16).frame(minHeight: 40).background(Cumbre.terraFill, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
                ForEach(Array(face.blocks.enumerated()), id: \.element.id) { i, line in
                    let on = i == drawing.selected
                    let name = line.name.trimmingCharacters(in: .whitespaces)
                    Button { if on { onData?(line.id) } else { drawing.selected = i } } label: {
                        HStack(spacing: 8) {
                            LineNumber(number: number(i), grade: line.grade)
                            Text(name.isEmpty ? line.grade?.uppercased() ?? L("fl_unnamed") : name).font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(on ? Cumbre.bg : ink)
                            if on, onData != nil { Image(systemName: "pencil").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.bg).accessibilityLabel(L("pr_edit_line")) }
                        }
                        .padding(.leading, 8).padding(.trailing, 14).frame(minHeight: 40).background(on ? ink : pill, in: Capsule())
                    }
                    .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            .padding(.horizontal, Floating.side).padding(.vertical, 6)
        }
    }

    private var help: String {
        if drawing.hasOthers, drawing.joins { return L("pr_draw_help_join") }
        return drawing.drawn ? L("pr_draw_help") : L("pr_draw_now", number(drawing.selected))
    }

    private var tools: some View {
        VStack(alignment: .leading, spacing: 8) {
            // Siempre puestos, y apagados si no hay nada que quitar: si aparecieran a mitad de un trazo, encogerían la foto.
            HStack(spacing: 8) {
                erase("arrow.uturn.backward", "pr_undo", enabled: drawing.canUndo) { drawing.undo(); keep() }
                erase("trash", "pr_clear_line", enabled: !drawing.current.isEmpty) { drawing.clear(); keep() }
            }
            .fixedSize(horizontal: false, vertical: true)
            // Con los datos de todas ya puestos, se dibujan seguidas. Está desde el principio: si saliera al dibujar, encogería la foto.
            if let next = drawing.next, next != drawing.selected {
                WideButton(L("pr_draw_next", number(next)), enabled: drawing.drawn, icon: "pencil") { drawing.selected = next }
            }
            if face.blocks.count > 1 {
                FlowLayoutView(spacing: 8) {
                    if drawing.hasOthers { tool("pr_join", on: drawing.joins) { drawing.joins.toggle() }.accessibilityAddTraits(drawing.joins ? .isSelected : []) }
                    tool("pr_only_this", on: drawing.onlySelected) { drawing.onlySelected.toggle() }.accessibilityAddTraits(drawing.onlySelected ? .isSelected : [])
                }
            }
            // Las ayudas no miden lo mismo: se reserva el hueco de la más larga para que la foto no se mueva al empezar a dibujar.
            ZStack(alignment: .topLeading) {
                ForEach(["pr_draw_help_join", "pr_draw_help"], id: \.self) { Text(L($0)).hidden().accessibilityHidden(true) }
                Text(help).foregroundStyle(Cumbre.ink2)
            }
            .font(.system(size: 13)).fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(Floating.side)
    }

    /// A medias el ancho; con letra grande el texto baja de línea y las dos píldoras crecen a la vez.
    private func erase(_ icon: String, _ key: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon).font(.system(size: 15, weight: .semibold))
                Text(L(key)).font(.system(size: 14, weight: .semibold)).multilineTextAlignment(.center)
            }
            .foregroundStyle(ink).padding(.horizontal, 12).padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 44, maxHeight: .infinity).background(pill, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain).opacity(enabled ? 1 : 0.4).disabled(!enabled)
    }

    private func tool(_ key: String, on: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(L(key)).font(.system(size: 14, weight: .semibold)).foregroundStyle(on ? .white : ink)
                .padding(.horizontal, 16).frame(minHeight: 40).background(on ? Cumbre.terraFill : pill, in: Capsule())
        }
        .buttonStyle(.plain)
    }
}

private struct DrawingPhoto: View {
    let face: BoulderFaceForm
    @ObservedObject var drawing: TopoDrawing
    let number: (Int) -> Int
    let onChanged: () -> Void
    @State private var loaded: UIImage?

    var body: some View {
        let image = face.photo ?? loaded
        // La foto entera, con su forma: los puntos se guardan de 0 a 1 sobre ella.
        let size = image?.size ?? CGSize(width: 3, height: 4)
        GeometryReader { geo in
            TopoCanvas(image: image, scene: scene(on: geo.size), editable: image != nil,
                       onStrokeStart: { drawing.strokeStart($0, $1) }, onStrokePoint: { drawing.strokePoint($0, $1) },
                       onStrokeEnd: { drawing.strokeEnd(); onChanged() }, onStrokeCancel: { drawing.strokeCancel() },
                       onTap: { drawing.tap($0, $1); onChanged() }, onZoomChange: { drawing.zoomed($0) })
                .onChange(of: geo.size, initial: true) { _, size in drawing.sized(size) }
        }
        .aspectRatio(size.width / max(size.height, 1), contentMode: .fit)
        .overlay { if image == nil { ProgressView().tint(.white) } }
        .task {
            guard face.photo == nil, let url = face.existingPhoto else { return }
            loaded = await ImageCache.image(url, maxPixel: ImageCache.editorMaxPixel)
        }
    }

    private func scene(on size: CGSize) -> TopoScene {
        let shown = face.blocks.indices.filter { !drawing.onlySelected || $0 == drawing.selected }
        let vias = shown.map { i -> TopoVia in
            let line = face.blocks[i]
            let width: CGFloat = i == drawing.selected ? 8 : 5
            return TopoVia(number: number(i), grade: line.grade, startType: line.startType, points: drawing.lines[i], lineWidth: width)
        }
        let line = drawing.current
        let joints = drawing.joints.filter(line.indices.contains).map { i in TopoJoint(at: line[i], end: line.count > 1 && (i == 0 || i == line.count - 1)) }
        return TopoScene(vias: vias, dots: dots(on: size), joints: joints,
                         liveIndex: shown.firstIndex(of: drawing.selected), style: { z in TopoStyle.editor(lineWidth: 5 * z) })
    }

    /// Los puntos que se pueden agarrar. Las líneas antiguas traen cientos: pintados todos, tapan la línea.
    private func dots(on size: CGSize) -> [CGPoint] {
        let joints = drawing.joints
        var out: [CGPoint] = []
        var last: CGPoint?
        let ends = drawing.current.count > 1 ? [0, drawing.current.count - 1] : []
        for (i, p) in drawing.current.enumerated() {
            // El principio y el final ya llevan su marca, que se arrastra igual; donde se une a otra, uno grande.
            if ends.contains(i) || joints.contains(i) { last = p; continue }
            if let last, hypot((p.x - last.x) * size.width, (p.y - last.y) * size.height) < 18 { continue }
            last = p
            out.append(p)
        }
        return out
    }
}
