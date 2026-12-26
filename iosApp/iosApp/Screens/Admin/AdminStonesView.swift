import CoreLocation
import Shared
import SwiftUI

/// Lo que hay en una escuela (piedras, sectores y parkings): mover, editar y borrar, desde la lista o desde el mapa.
struct AdminStonesView: View {
    let school: School
    @ObservedObject var loader: AdminLoader<[Block]>
    @State private var query = ""
    @State private var editing: Block?
    @State private var deleting: Block?
    @State private var moving: Block?
    @State private var map = false

    var body: some View {
        AdminScreen(title: "Piedras", refresh: { await loader.load() }) {
            WideButton("Verlas en el mapa", look: .soft, icon: "map") { moving = nil; map = true }
            AdminSearch(hint: "Buscar piedra o línea", text: $query)
            AdminLoaded(loader, rows: 8) { all in
                let shown = matches(all)
                if shown.isEmpty { AdminEmpty(all.isEmpty ? "Todavía no hay ninguna" : "Ninguna se llama así") }
                ForEach(["BLOCK", "ZONE", "PARKING"], id: \.self) { type in
                    let group = shown.filter { $0.type.uppercased() == type }
                    if !group.isEmpty {
                        AdminHeading(type == "BLOCK" ? "Piedras" : (type == "ZONE" ? "Sectores" : "Parkings"))
                        AdminList(group, id: \.id) { row($0) }
                    }
                }
            }
        }
        .task { await loader.loadIfNeeded() }
        .navigationDestination(isPresented: $map) { AdminStonesMap(school: school, loader: loader, moving: moving) }
        .sheet(item: $editing) { b in BlockManageSheet(block: b, onMove: { move($0) }, onDone: { Task { await loader.load() } }) }
        .sheet(item: $deleting) { b in
            ConfirmSheet(title: "Borrar «\(b.placeName)»", text: "Se borra con sus líneas y no se puede deshacer.", confirm: "Borrar") {
                Task { if await adminDo({ _ = try await AppDependencies.shared.container.deleteBlock.invoke(blockId: b.id) }) { await loader.load() } }
            }
        }
    }

    /// Espera a que baje la hoja: con ella arriba, SwiftUI no abre otra pantalla.
    private func move(_ b: Block) {
        editing = nil
        moving = b
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { map = true }
    }

    private func matches(_ all: [Block]) -> [Block] {
        let q = query.trimmingCharacters(in: .whitespaces)
        let sorted = all.sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
        guard !q.isEmpty else { return sorted }
        return sorted.filter { b in b.placeName.localizedStandardContains(q) || b.lines.contains { $0.name.localizedStandardContains(q) } }
    }

    private func row(_ b: Block) -> some View {
        let drawn = b.lines.first { $0.linePath?.nilIfBlank != nil }
        return HStack(spacing: 4) {
            Button { editing = b } label: {
                AdminLine(title: b.placeName, detail: detail(b)) {
                    if b.type.uppercased() == "BLOCK" {
                        LineThumb(photoUrl: drawn?.photoPath ?? b.photoPath, linePath: drawn?.linePath, grade: drawn?.grade, side: 46)
                    } else {
                        Image(b.type.uppercased() == "ZONE" ? "ic_map_sector" : "ic_map_parking").resizable().scaledToFit().frame(width: 30, height: 30).frame(width: 46)
                    }
                } trail: { EmptyView() }
            }
            .buttonStyle(.plain)
            icon("arrow.up.and.down.and.arrow.left.and.right", "Mover", Cumbre.ink2) { moving = b; map = true }
            icon("trash", "Borrar", Cumbre.bad) { deleting = b }
        }
    }

    private func detail(_ b: Block) -> String {
        let sector = (loader.value ?? []).first { $0.id == b.sectorBlockId }?.name
        return adminJoin(b.type.uppercased() == "BLOCK" ? adminCount(b.lines.count, "línea", "líneas") : nil, sector)
    }

    private func icon(_ name: String, _ label: String, _ tint: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name).font(.system(size: 15)).foregroundStyle(tint).frame(width: 40, height: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
    }
}

/// El mapa de la escuela: tocar algo lo edita; con una elegida para mover, tocar el mapa la lleva ahí.
struct AdminStonesMap: View {
    let school: School
    @ObservedObject var loader: AdminLoader<[Block]>
    @State private var moving: Block?
    @State private var editing: Block?
    @State private var style: MapStyleKind = .satellite
    @State private var busy = false

    init(school: School, loader: AdminLoader<[Block]>, moving: Block?) {
        self.school = school; self.loader = loader
        _moving = State(initialValue: moving)
    }

    var body: some View {
        let blocks = loader.value ?? []
        ZStack(alignment: .topLeading) {
            MapLibreView(center: center, zoom: 15, markers: markers, style: style,
                         onTapMarker: { id in if moving == nil { editing = blocks.first { $0.id == id } } },
                         onMapTap: moving == nil || busy ? nil : { at in Task { await move(to: at) } })
            MapStyleChips(selection: $style)
        }
        .overlay(alignment: .bottom) {
            if let m = moving {
                HStack(spacing: 10) {
                    TwoLines("Mover «\(m.placeName)»", "Toca el sitio nuevo en el mapa.")
                    FloatingTextButton(L("common_cancel")) { moving = nil }
                }
                .padding(.leading, 16).padding(.trailing, 6).padding(.vertical, 6).floatingCard().padding(Floating.side)
            }
        }
        .adminPage(school.name)
        .task { await loader.loadIfNeeded() }
        .sheet(item: $editing) { b in
            BlockManageSheet(block: b, onMove: { moving = $0; editing = nil }, onDone: { editing = nil; Task { await loader.load() } })
        }
    }

    private var center: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: moving?.lat ?? school.lat, longitude: moving?.lon ?? school.lon)
    }

    /// Las que están en el mismo punto se pintan separadas, como en la escuela: si no, una taparía a la otra.
    private var markers: [CumbreMarker] {
        let blocks = loader.value ?? []
        let spread = StonePlace.shared.spread(blocks: blocks)
        return blocks.map { marker($0, at: spread[$0.id]) }
    }

    private func marker(_ b: Block, at: GeoPoint?) -> CumbreMarker {
        CumbreMarker(id: b.id, coordinate: CLLocationCoordinate2D(latitude: at?.lat ?? b.lat, longitude: at?.lon ?? b.lon), title: b.placeName, kind: markerKindFor(b.type),
                     color: blockTypeColor(b.type), name: b.name)
    }

    private func move(to at: CLLocationCoordinate2D) async {
        guard let b = moving, !busy else { return }
        busy = true
        defer { busy = false }
        guard await adminDo({ _ = try await AppDependencies.shared.container.updateBlock.invoke(blockId: b.id, req: blockMoveRequest(b, to: at)) }) else { return }
        moving = nil
        await loader.load()
    }
}

/// Las líneas de una piedra tal como están, con su id: sin él, el servidor tendría que adivinar cuál es cuál y podría mover el ✓
/// del diario de alguien; si no se mandan, las borra.
private func sameLines(_ b: Block) -> [CreateBlockLineRequest] {
    b.lines.map {
        CreateBlockLineRequest(id: $0.id, name: $0.name, grade: $0.grade, startType: $0.startType, linePath: $0.linePath, photoPath: $0.photoPath, faceOrder: $0.faceOrder,
                               description: $0.lineDescription, variant: $0.variant)
    }
}

/// Petición para mover algo a otro punto sin perder nada. La usan el panel y «Mover» de la ficha de sector y parking.
func blockMoveRequest(_ b: Block, to coord: CLLocationCoordinate2D) -> CreateBlockRequest {
    CreateBlockRequest(type: b.type, name: b.name, lat: coord.latitude, lon: coord.longitude, photoPath: b.photoPath, description: b.descriptionText,
                       lines: sameLines(b), sectorBlockId: b.sectorBlockId, discipline: b.discipline, geometry: b.geometry, path: b.path, direction: b.direction)
}

/// Editar una piedra, un sector o un parking: nombre, descripción, coordenadas y, en las piedras, si es bloque o vía y sus líneas.
struct BlockManageSheet: View {
    let block: Block
    let onMove: (Block) -> Void
    let onDone: () -> Void
    /// false cuando no hay un mapa detrás en el que tocar.
    var showMoveOnMap: Bool = true
    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var desc: String
    @State private var latText: String
    @State private var lonText: String
    @State private var discipline: String
    @State private var busy = false
    @State private var confirmDelete = false
    @State private var editingLines = false

    init(block: Block, onMove: @escaping (Block) -> Void, onDone: @escaping () -> Void, showMoveOnMap: Bool = true) {
        self.block = block; self.onMove = onMove; self.onDone = onDone; self.showMoveOnMap = showMoveOnMap
        _name = State(initialValue: block.name)
        // `descriptionText` (alias de Kotlin) evita el choque con NSObject.description.
        _desc = State(initialValue: block.descriptionText ?? "")
        _latText = State(initialValue: String(format: "%.6f", block.lat))
        _lonText = State(initialValue: String(format: "%.6f", block.lon))
        _discipline = State(initialValue: block.discipline)
    }

    private var isStone: Bool { block.type.uppercased() == "BLOCK" }

    var body: some View {
        FloatingSheet(title: block.placeName, subtitle: isStone ? adminCount(block.lines.count, "línea", "líneas") : nil) {
            VStack(alignment: .leading, spacing: 14) {
                AdminLabeledField(label: "Nombre", text: $name)
                AdminLabeledField(label: "Descripción", hint: "Descripción (opcional)", text: $desc, maxLines: 5)
                if isStone { AdminChoice(label: "Se escala como", options: [(key: "BOULDER", label: L("Bloque")), (key: "ROUTE", label: L("Vía"))], selected: $discipline) }
                WeightedRow(spacing: 8) {
                    AdminLabeledField(label: "Latitud", text: $latText).keyboardType(.numbersAndPunctuation).rowWeight(1)
                    AdminLabeledField(label: "Longitud", text: $lonText).keyboardType(.numbersAndPunctuation).rowWeight(1)
                }
                VStack(spacing: 0) {
                    if showMoveOnMap { SheetAction(icon: "arrow.up.and.down.and.arrow.left.and.right", label: "Mover en el mapa", detail: nil) { onMove(block) } }
                    if isStone { SheetAction(icon: "pencil", label: "Editar sus líneas", detail: nil) { editingLines = true } }
                    SheetAction(icon: "trash", label: "Borrar", detail: nil, tint: Cumbre.bad) { confirmDelete = true }
                }
            }
            .padding(.top, 6)
        } footer: {
            WideButton(busy ? "Guardando…" : "Guardar", enabled: !busy && coordinate != nil) { Task { await save() } }
        }
        .sheet(isPresented: $confirmDelete) {
            ConfirmSheet(title: "Borrar «\(block.placeName)»", text: "Se borra con sus líneas y no se puede deshacer.", confirm: "Borrar") { Task { await remove() } }
        }
        .fullScreenCover(isPresented: $editingLines) {
            EditStonePage(block: block, line: nil, onClose: { editingLines = false }) { _ in editingLines = false; onDone() }
        }
    }

    /// nil si lo escrito no es un punto del mapa: antes se guardaba el de siempre sin decir nada.
    private var coordinate: CLLocationCoordinate2D? {
        guard let lat = Double(latText.replacingOccurrences(of: ",", with: ".")), let lon = Double(lonText.replacingOccurrences(of: ",", with: ".")),
              abs(lat) <= 90, abs(lon) <= 180 else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }

    private func save() async {
        guard let at = coordinate else { return }
        busy = true
        let request = CreateBlockRequest(type: block.type, name: name, lat: at.latitude, lon: at.longitude, photoPath: block.photoPath,
                                         description: desc.trimmingCharacters(in: .whitespacesAndNewlines).nilIfBlank, lines: sameLines(block),
                                         sectorBlockId: block.sectorBlockId, discipline: isStone ? discipline : nil,
                                         geometry: block.geometry, path: block.path, direction: block.direction)
        let done = await adminDo { _ = try await AppDependencies.shared.container.updateBlock.invoke(blockId: block.id, req: request) }
        busy = false
        if done { dismiss(); onDone() }
    }

    private func remove() async {
        busy = true
        let done = await adminDo { _ = try await AppDependencies.shared.container.deleteBlock.invoke(blockId: block.id) }
        busy = false
        if done { dismiss(); onDone() }
    }
}
