import SwiftUI

private let ink = Color(hex: 0xF5F3EE)
private let soft = Color(hex: 0xB8B3A5)
private let pill = Color(hex: 0x2B2921)

/// Dibujar las líneas sobre su foto, entera y sin nada encima. Sobre negro en los dos temas: lo que se mira es la foto.
/// `number` = número de la línea en la ficha. Gemela de `TopoDrawingPage.kt`.
struct TopoDrawingPage: View {
    let face: BoulderFaceForm
    let number: (Int) -> Int
    let onSave: ([BoulderBlockForm]) -> Void
    @StateObject private var drawing: TopoDrawing
    @State private var leaving = false
    @Environment(\.dismiss) private var dismiss

    init(face: BoulderFaceForm, first: Int, number: @escaping (Int) -> Int, onSave: @escaping ([BoulderBlockForm]) -> Void) {
        self.face = face
        self.number = number
        self.onSave = onSave
        _drawing = StateObject(wrappedValue: TopoDrawing(face.blocks.map(\.line), first: first))
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                FloatingHeaderIcon(icon: "xmark", label: L("common_cancel"), tint: ink) {
                    if drawing.lines == face.blocks.map(\.line) { dismiss() } else { leaving = true }
                }
                .frame(width: 44)
                Text(L("pr_draw")).font(Cumbre.serif(20, .bold)).foregroundStyle(ink).lineLimit(1).minimumScaleFactor(0.6)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 4)
                FloatingHeaderIcon(icon: "arrow.uturn.backward", label: L("pr_undo"), tint: ink) { drawing.undo() }
                    .frame(width: 44).opacity(drawing.canUndo ? 1 : 0.35).disabled(!drawing.canUndo)
                FloatingTextButton(L("pr_done")) {
                    onSave(zip(face.blocks, drawing.lines).map { line, points in var l = line; l.line = points; return l })
                    dismiss()
                }
            }
            .frame(minHeight: 56).padding(.horizontal, Floating.side)
            if face.blocks.count > 1 { picker }
            DrawingPhoto(face: face, drawing: drawing, number: number).frame(maxWidth: .infinity, maxHeight: .infinity)
            tools
        }
        .background(Color.black.ignoresSafeArea())
        .preferredColorScheme(.dark)
        .sheet(isPresented: $leaving) {
            ConfirmSheet(title: L("pr_leave_drawing"), text: L("pr_leave_drawing_note"), confirm: L("pr_leave_drawing_yes")) { dismiss() }
        }
    }

    /// Qué línea se dibuja.
    private var picker: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Array(face.blocks.enumerated()), id: \.element.id) { i, line in
                    let on = i == drawing.selected
                    let name = line.name.trimmingCharacters(in: .whitespaces)
                    Button { drawing.selected = i } label: {
                        HStack(spacing: 8) {
                            LineNumber(number: number(i), grade: line.grade)
                            Text(name.isEmpty ? line.grade?.uppercased() ?? L("fl_unnamed") : name).font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(on ? .black : ink)
                        }
                        .padding(.leading, 8).padding(.trailing, 14).frame(minHeight: 40).background(on ? ink : pill, in: Capsule())
                    }
                    .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            .padding(.horizontal, Floating.side).padding(.vertical, 6)
        }
    }

    private var tools: some View {
        VStack(alignment: .leading, spacing: 8) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    tool("pr_join", on: drawing.magnet) { drawing.magnet.toggle() }.accessibilityAddTraits(drawing.magnet ? .isSelected : [])
                    tool("pr_only_this", on: drawing.onlySelected) { drawing.onlySelected.toggle() }.accessibilityAddTraits(drawing.onlySelected ? .isSelected : [])
                    tool("pr_clear_line", on: false) { drawing.clear() }.opacity(drawing.current.isEmpty ? 0.4 : 1).disabled(drawing.current.isEmpty)
                }
            }
            Text(L(drawing.magnet ? "pr_draw_help_join" : "pr_draw_help")).font(.system(size: 13)).foregroundStyle(soft)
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
    @State private var loaded: UIImage?

    var body: some View {
        let image = face.photo ?? loaded
        // La foto entera, con su forma: los puntos se guardan de 0 a 1 sobre ella.
        let size = image?.size ?? CGSize(width: 3, height: 4)
        GeometryReader { geo in
            TopoCanvas(image: image, scene: scene(on: geo.size), editable: image != nil,
                       onStrokeStart: { drawing.strokeStart($0, $1) }, onStrokePoint: { drawing.strokePoint($0, $1) },
                       onStrokeEnd: { drawing.strokeEnd() }, onStrokeCancel: { drawing.strokeCancel() },
                       onTap: { drawing.tap($0, $1) }, onZoomChange: { drawing.zoom = $0 })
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
        for (i, p) in drawing.current.enumerated() {
            if !joined.contains(i), let last, hypot((p.x - last.x) * size.width, (p.y - last.y) * size.height) < 18 { continue }
            last = p
            out.append((p, joined.contains(i)))
        }
        return out
    }
}
