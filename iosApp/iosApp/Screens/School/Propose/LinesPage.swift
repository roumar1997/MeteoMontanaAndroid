import SwiftUI

private let ink = Color(hex: 0xF5F3EE)
private let soft = Color(hex: 0xB8B3A5)
private let pill = Color(hex: 0x2B2921)

/// Las líneas de una piedra sobre sus fotos: arriba las fotos, abajo las líneas. Gemela de `LinesPage.kt`.
struct LinesPage: View {
    @ObservedObject var editor: StoneEditor
    let title: String
    @State private var adding = false
    @State private var unreadable = false

    var body: some View {
        let face = editor.faces[editor.face]
        LinesBoard(face: face, first: face.lineToDraw(editor.target), number: { editor.number($0) }, title: title, done: L("pr_review"),
                   onBack: { editor.review() }, onChange: { editor.faces[editor.face].blocks = $0 },
                   onAdd: { editor.addLine() }, onData: { editor.openLine = $0 }, onPhoto: { adding = true }) { strip }
            // Al añadir o quitar una línea se empieza otra hoja: el deshacer de antes ya no cuadraría con las que hay.
            .id(([face.id, editor.target] + face.blocks.map(\.id)).map { $0?.uuidString ?? "" }.joined())
            .stonePhoto(isPresented: $adding, unreadable: $unreadable) { editor.addPhoto($0, aspect: $1) }
            .sheet(isPresented: $unreadable) { FloatingSheet(title: L("pr_photo_bad")) { SheetNote(L("pr_photo_unreadable")) } }
    }

    /// Las fotos de la piedra, cada una con cuántas líneas tiene.
    private var strip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Array(editor.faces.enumerated()), id: \.element.id) { i, f in
                    FaceThumb(face: f, label: "\(f.blocks.filter { !$0.isBlank }.count)", index: i, on: i == editor.face, size: CGSize(width: 50, height: 56), ring: ink) {
                        editor.open(face: i)
                        editor.askFirst()
                    }
                }
                Button { adding = true } label: {
                    Image(systemName: "camera").font(.system(size: 18)).foregroundStyle(ink).frame(width: 50, height: 56)
                        .background(pill, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain).accessibilityLabel(L("pr_add_photo"))
            }
            .padding(.horizontal, Floating.side).padding(.vertical, 4)
        }
    }
}

extension BoulderFaceForm {
    /// La pedida o, si no, la primera que falta por dibujar.
    func lineToDraw(_ id: UUID?) -> Int { blocks.firstIndex { $0.id == id } ?? blocks.firstIndex { $0.line.count < 2 } ?? 0 }
}

/// La foto entera sobre negro, en los dos temas: lo que se mira es ella. Cada trazo se guarda al soltar, así que volver no pierde
/// nada; para arrepentirse está «deshacer». `number` = número de la línea en la ficha.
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
    let strip: Strip
    @StateObject private var drawing: TopoDrawing

    init(face: BoulderFaceForm, first: Int, number: @escaping (Int) -> Int, title: String, done: String, onBack: @escaping () -> Void,
         onChange: @escaping ([BoulderBlockForm]) -> Void, onAdd: (() -> Void)? = nil, onData: ((UUID) -> Void)? = nil, onPhoto: (() -> Void)? = nil,
         @ViewBuilder strip: () -> Strip) {
        self.face = face
        self.number = number
        self.title = title
        self.done = done
        self.onBack = onBack
        self.onChange = onChange
        self.onAdd = onAdd
        self.onData = onData
        self.onPhoto = onPhoto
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
                FloatingHeaderIcon(icon: "arrow.uturn.backward", label: L("pr_undo"), tint: ink) { drawing.undo(); keep() }
                    .frame(width: 44).opacity(drawing.canUndo ? 1 : 0.35).disabled(!drawing.canUndo)
                FloatingTextButton(done, action: onBack)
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
        .background(Color.black.ignoresSafeArea())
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
                                .foregroundStyle(on ? .black : ink)
                            if on, onData != nil { Image(systemName: "pencil").font(.system(size: 13, weight: .semibold)).foregroundStyle(.black).accessibilityLabel(L("pr_edit_line")) }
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
            // Con los datos de todas ya puestos, se dibujan seguidas. Está desde el principio: si saliera al dibujar, encogería la foto.
            if let next = drawing.next, next != drawing.selected {
                WideButton(L("pr_draw_next", number(next)), enabled: drawing.drawn, icon: "pencil") { drawing.selected = next }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    if drawing.hasOthers { tool("pr_join", on: drawing.joins) { drawing.joins.toggle() }.accessibilityAddTraits(drawing.joins ? .isSelected : []) }
                    if face.blocks.count > 1 {
                        tool("pr_only_this", on: drawing.onlySelected) { drawing.onlySelected.toggle() }.accessibilityAddTraits(drawing.onlySelected ? .isSelected : [])
                    }
                    tool("pr_clear_line", on: false) { drawing.clear(); keep() }.opacity(drawing.current.isEmpty ? 0.4 : 1).disabled(drawing.current.isEmpty)
                }
            }
            Text(help).font(.system(size: 13)).foregroundStyle(soft)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(Floating.side)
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
        let points = handles(on: size)
        return TopoScene(vias: vias, dots: points.map(\.at), joined: Set(points.indices.filter { points[$0].joined }),
                         liveIndex: shown.firstIndex(of: drawing.selected), style: { z in TopoStyle.editor(lineWidth: 5 * z) })
    }

    /// Los puntos que se pueden agarrar. Las líneas antiguas traen cientos: pintados todos, tapan la línea.
    private func handles(on size: CGSize) -> [(at: CGPoint, joined: Bool)] {
        let joined = drawing.joined
        var out: [(at: CGPoint, joined: Bool)] = []
        var last: CGPoint?
        let ends = drawing.current.count > 1 ? [0, drawing.current.count - 1] : []
        for (i, p) in drawing.current.enumerated() {
            // El principio y el final ya llevan su marca, que se arrastra igual.
            if ends.contains(i) { last = p; continue }
            if !joined.contains(i), let last, hypot((p.x - last.x) * size.width, (p.y - last.y) * size.height) < 18 { continue }
            last = p
            out.append((p, joined.contains(i)))
        }
        return out
    }
}
