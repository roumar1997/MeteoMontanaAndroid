import SwiftUI
import Shared
import CoreLocation

// Pestana GESTIONAR: escuelas -> piedras -> ficha de edicion. Reparto de AdminView.swift.

struct GestionarTab: View {
    @ObservedObject var vm: AdminViewModel
    @State private var query = ""
    @State private var selected: School?
    @State private var viewSchool: School?
    /// `SchoolBlocksManageSheet` (mapa con pines → editar bloque, con MODALIDAD
    /// bloque/vía) existía en el código pero no estaba enganchada a ningún
    /// botón — el admin no tenía forma de llegar a ella (Álvaro, 2026-09-08:
    /// "no aparece lo de modalidad desde admin"). Se abre desde un botón nuevo
    /// en la ficha de la escuela, sin tocar el flujo normal que ya usabas.
    @State private var manageBlocksSchool: School?
    /// Numerar piedras por sector + arreglar el orden a mano o por GPS
    /// (Álvaro, 2026-09-14). Mismo patrón que GESTIONAR BLOQUES: botón junto
    /// al de siempre, sin tocar el flujo normal.
    @State private var reorderSchool: School?
    /// "EDITAR DATOS": nombre/ubicación/región/estilo/roca de la escuela
    /// (Álvaro, 2026-09-30) — antes solo se podía mover el pin.
    @State private var editSchool: School?
    /// Restricciones de escalada de la escuela (cierres por nidificación…), 2026-10-18.
    @State private var restrictionsSchool: School?

    /// Cierra la hoja de acciones y, cuando ya se ha ido, abre lo elegido (SwiftUI ignora una presentación nueva
    /// lanzada mientras otra aún se está cerrando).
    private func then(_ open: @escaping () -> Void) {
        selected = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: open)
    }

    private var filtered: [School] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        if q.isEmpty { return Array(vm.allSchools.prefix(60)) }
        return vm.allSchools.filter {
            $0.name.lowercased().contains(q)
            || ($0.location?.lowercased().contains(q) ?? false)
            || ($0.region?.lowercased().contains(q) ?? false)
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            TextField("Buscar escuela (nombre, lugar, región)…", text: $query)
                .font(.system(size: 15)).padding(10)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1)).padding(16)
                .dismissKeyboardOnSubmit()
            if vm.allSchools.isEmpty {
                ProgressView().frame(maxWidth: .infinity).padding(.top, 30); Spacer()
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(filtered, id: \.id) { s in
                            Button { selected = s } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(s.name).font(Cumbre.serif(15, .semibold)).foregroundStyle(Cumbre.ink)
                                        let sub = [s.location, s.region].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")
                                        if !sub.isEmpty { Text(sub).font(Cumbre.mono(11)).foregroundStyle(Cumbre.ink3) }
                                    }
                                    Spacer()
                                    Text("▸").foregroundStyle(Cumbre.terra)
                                }
                                .padding(.horizontal, 16).padding(.vertical, 10).contentShape(Rectangle())
                            }.buttonStyle(.plain)
                            Divider().overlay(Cumbre.rule)
                        }
                    }
                }
            }
        }
        // Antes: la ficha con botones en la barra superior. Desde el rediseño del 14-oct esa barra está oculta y
        // los botones eran INVISIBLES (Álvaro, 2026-10-18: «me abre la Pedriza tal cual»). Ahora: una lista
        // vertical con lo que se puede hacer en la escuela.
        .sheet(item: $selected) { s in
            SchoolAdminActionsSheet(
                school: s,
                onView: { then { viewSchool = s } },
                onBlocks: { then { manageBlocksSchool = s } },
                onReorder: { then { reorderSchool = s } },
                onEdit: { then { editSchool = s } },
                onRestrictions: { then { restrictionsSchool = s } })
        }
        .fullScreenCover(item: $viewSchool) { s in
            NavigationStack { SchoolDetailView(school: s) }
        }
        .fullScreenCover(item: $manageBlocksSchool) { s in
            SchoolBlocksManageSheet(school: s)
        }
        .fullScreenCover(item: $reorderSchool) { s in
            SchoolSectorReorderSheet(school: s)
        }
        .sheet(item: $editSchool) { s in
            EditSchoolSheet(school: s) { Task { await vm.loadSchools() } }
        }
        .fullScreenCover(item: $restrictionsSchool) { s in
            AdminRestrictionsSheet(school: s)
        }
    }
}

/// Qué se puede hacer con una escuela desde el panel de admin: una lista vertical, sin barras ocultas.
struct SchoolAdminActionsSheet: View {
    let school: School
    let onView: () -> Void
    let onBlocks: () -> Void
    let onReorder: () -> Void
    let onEdit: () -> Void
    let onRestrictions: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(school.name).font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.ink)
                .padding(.horizontal, 16).padding(.top, 22).padding(.bottom, 10)
            row("Ver la ficha", "Como la ve cualquier usuario", "eye", onView)
            row("Restricciones", "Cierres por nidificación, avisos de acceso", "exclamationmark.circle", onRestrictions)
            row("Gestionar bloques", "Mapa con todas las piedras: editar, mover, borrar", "wrench.and.screwdriver", onBlocks)
            row("Ordenar piedras", "Numerar por sector, a mano o por GPS", "arrow.up.arrow.down", onReorder)
            row("Editar datos", "Nombre, ubicación, región, estilo, roca", "pencil", onEdit)
            Spacer()
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .presentationDetents([.medium])
    }

    private func row(_ title: String, _ hint: String, _ icon: String, _ action: @escaping () -> Void) -> some View {
        VStack(spacing: 0) {
            Button(action: action) {
                HStack(spacing: 12) {
                    Image(systemName: icon).font(.system(size: 16)).foregroundStyle(Cumbre.terra).frame(width: 24)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        Text(hint).font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                }
                .padding(.horizontal, 16).padding(.vertical, 12).contentShape(Rectangle())
            }.buttonStyle(.plain)
            Divider().overlay(Cumbre.rule).padding(.leading, 52)
        }
    }
}

/// Mapa a pantalla completa con todos los bloques de una escuela; tocar uno abre
/// la gestión (editar/borrar). Espejo del FullScreenMapDialog admin.
struct SchoolBlocksManageSheet: View {
    let school: School
    @Environment(\.dismiss) private var dismiss
    @State private var blocks: [Block] = []
    @State private var style: MapStyleKind = .topo
    @State private var manage: Block?
    @State private var moving: Block?   // bloque en modo "mover pulsando en el mapa"

    var body: some View {
        NavigationStack {
            ZStack(alignment: .topLeading) {
                MapLibreView(
                    center: CLLocationCoordinate2D(latitude: school.lat, longitude: school.lon),
                    zoom: 15, markers: markers, style: style,
                    // En modo mover, el tap del mapa fija la nueva posición; si no,
                    // tocar un marcador abre su gestión.
                    onTapMarker: { id in if moving == nil { manage = blocks.first { $0.id == id } } },
                    onMapTap: moving == nil ? nil : { coord in Task { await move(to: coord) } })
                MapStyleChips(selection: $style)
            }
            .overlay(alignment: .top) { if let m = moving { moveBanner(m) } }
            .ignoresSafeArea(edges: .bottom)
            .navigationTitle(school.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarLeading) {
                Button(NSLocalizedString("common_close", comment: "")) { dismiss() }.foregroundStyle(Cumbre.terra) } }
        }
        .task { await reload() }
        .sheet(item: $manage) { b in
            BlockManageSheet(block: b,
                             onMove: { moved in moving = moved; manage = nil },
                             onDone: { Task { await reload() }; manage = nil })
        }
    }

    private func moveBanner(_ b: Block) -> some View {
        HStack(spacing: 10) {
            Text("PULSA LA NUEVA POSICIÓN DE «\((b.name.isEmpty ? blockTypeLabel(b.type) : b.name).uppercased())»")
                .font(.system(size: 13, weight: .semibold)).foregroundStyle(.white)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button { moving = nil } label: {
                Text("Cancelar").font(.system(size: 13.5, weight: .semibold)).foregroundStyle(.white)
            }.buttonStyle(.plain)
        }
        .padding(.horizontal, 12).padding(.vertical, 10)
        .frame(maxWidth: .infinity).background(Cumbre.terraFill)
    }

    /// Mueve el bloque a la coord pulsada, preservando type/foto/sector y las VÍAS
    /// (mismo cuidado que BlockManageSheet.save: si no se mandan, se borrarían).
    private func move(to coord: CLLocationCoordinate2D) async {
        guard let b = moving else { return }
        await reporting(L("error_unknown")) { _ = try await AppDependencies.shared.container.updateBlock.invoke(blockId: b.id, req: blockMoveRequest(b, to: coord)) }
        moving = nil
        await reload()
    }

    private func reload() async {
        blocks = (await reporting(L("error_unknown")) { try await AppDependencies.shared.container.getBlocks.invoke(schoolId: school.id) }) ?? []
    }

    private var markers: [CumbreMarker] {
        blocks.map { b in
            CumbreMarker(id: b.id, coordinate: CLLocationCoordinate2D(latitude: b.lat, longitude: b.lon),
                         title: b.name.isEmpty ? b.type : b.name, kind: kind(b.type),
                         color: color(b.type), name: b.name)
        }
    }
    private func kind(_ t: String) -> MarkerKind {
        switch t.uppercased() { case "PARKING": return .parking; case "ZONE": return .zone; default: return .block }
    }
    private func color(_ t: String) -> UIColor {
        switch t.uppercased() {
        case "PARKING": return UIColor(red: 0.20, green: 0.45, blue: 0.85, alpha: 1)
        case "ZONE": return UIColor(red: 0.29, green: 0.49, blue: 0.35, alpha: 1)
        default: return UIColor(red: 0.78, green: 0.40, blue: 0.13, alpha: 1)
        }
    }
}

/// Petición para MOVER un bloque a otra coordenada sin perder nada: tipo, foto, sector y sus VÍAS (si no se
/// mandan, el servidor las borraría). La usan Gestionar bloques (admin) y «Mover» de la ficha de sector/parking.
func blockMoveRequest(_ b: Block, to coord: CLLocationCoordinate2D) -> CreateBlockRequest {
    let lines = b.lines.map {
        // Se manda el id de la via existente: sin el, el servidor tiene que
        // adivinar cual era cual y puede mover el ✓ del diario de alguien.
        CreateBlockLineRequest(id: $0.id, name: $0.name, grade: $0.grade, startType: $0.startType, linePath: $0.linePath, photoPath: $0.photoPath, faceOrder: $0.faceOrder, description: $0.lineDescription, variant: $0.variant)
    }
    return CreateBlockRequest(type: b.type, name: b.name,
                              lat: coord.latitude, lon: coord.longitude,
                              photoPath: b.photoPath, description: b.descriptionText,
                              lines: lines, sectorBlockId: b.sectorBlockId,
                              discipline: b.discipline,
                              geometry: b.geometry, path: b.path, direction: b.direction)
}

/// Etiqueta corta del tipo de un bloque (PARKING / ZONA / PIEDRA).
func blockTypeLabel(_ t: String) -> String {
    switch t.uppercased() { case "PARKING": return "PARKING"; case "ZONE": return "ZONA"; default: return "PIEDRA" }
}

/// Gestión de un bloque (admin): editar nombre + descripción + coordenadas
/// (preservando las vías) o borrarlo. Espejo de EditBlockDialog/BlockDetailDialog.
struct BlockManageSheet: View {
    let block: Block
    let onMove: (Block) -> Void
    let onDone: () -> Void
    /// false cuando se abre sin el mapa alrededor (p.ej. desde el Historial de
    /// admin): "mover pulsando en el mapa" no tiene dónde pulsar ahí
    /// (Álvaro, 2026-09-30).
    var showMoveOnMap: Bool = true
    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var desc: String
    @State private var latText: String
    @State private var lonText: String
    @State private var discipline: String
    @State private var busy = false
    @State private var confirmDelete = false
    /// "EDITAR VÍAS": nombre/grado/foto de las vías de esta piedra (Álvaro,
    /// 2026-09-30). Va por el mismo circuito de propuesta+aprobación de
    /// siempre — como admin la apruebas tú mismo, así que es casi instantáneo.
    @State private var editingLines = false

    init(block: Block, onMove: @escaping (Block) -> Void, onDone: @escaping () -> Void, showMoveOnMap: Bool = true) {
        self.block = block; self.onMove = onMove; self.onDone = onDone; self.showMoveOnMap = showMoveOnMap
        _name = State(initialValue: block.name)
        // `descriptionText` (alias Kotlin) evita el choque con NSObject.description.
        _desc = State(initialValue: block.descriptionText ?? "")
        _latText = State(initialValue: String(format: "%.6f", block.lat))
        _lonText = State(initialValue: String(format: "%.6f", block.lon))
        _discipline = State(initialValue: block.discipline)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text(typeLabel).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.terra)
                    field("Nombre", $name, "Nombre")
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Descripción").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        TextField("Descripción (opcional)", text: $desc, axis: .vertical)
                            .lineLimit(2...5).font(.system(size: 15)).foregroundStyle(Cumbre.ink)
                            .padding(10).overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
                    }
                    if block.type == "BLOCK" {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Modalidad").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                            DisciplineSelector(selected: $discipline)
                        }
                    }
                    field("Latitud", $latText, "lat")
                    field("Longitud", $lonText, "lon")
                    Button { Task { await save() } } label: {
                        HStack { if busy { ProgressView().tint(.white) }
                            Text("Guardar cambios").font(.system(size: 14.5, weight: .semibold)) }
                        .foregroundStyle(.white).frame(maxWidth: .infinity).padding(.vertical, 13).background(Cumbre.terraFill)
                    }.buttonStyle(.plain).disabled(busy)
                    if showMoveOnMap {
                        Button { onMove(block) } label: {
                            Text("📍 Mover pulsando en el mapa").font(.system(size: 14.5, weight: .semibold))
                                .foregroundStyle(Cumbre.ink)
                                .frame(maxWidth: .infinity).padding(.vertical, 13)
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
                        }.buttonStyle(.plain).disabled(busy)
                    }
                    if block.type == "BLOCK" {
                        Button { editingLines = true } label: {
                            Text("Editar vías (nombre / grado / foto)").font(.system(size: 14.5, weight: .semibold))
                                .foregroundStyle(Cumbre.ink)
                                .frame(maxWidth: .infinity).padding(.vertical, 13)
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
                        }.buttonStyle(.plain).disabled(busy)
                    }
                    Button { confirmDelete = true } label: {
                        Text("Borrar bloque").font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.bad)
                            .frame(maxWidth: .infinity).padding(.vertical, 13)
                            .overlay(Rectangle().stroke(Cumbre.bad, lineWidth: 1))
                    }.buttonStyle(.plain).disabled(busy)
                }.padding(16)
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .navigationTitle(block.name.isEmpty ? typeLabel : block.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarLeading) {
                Button(NSLocalizedString("common_close", comment: "")) { dismiss() }.foregroundStyle(Cumbre.ink3) } }
            .alert("¿Borrar este bloque?", isPresented: $confirmDelete) {
                Button(NSLocalizedString("common_cancel", comment: ""), role: .cancel) {}
                Button(NSLocalizedString("common_delete", comment: ""), role: .destructive) { Task { await remove() } }
            } message: { Text("Se borrará «\(block.name)» y sus vías. No se puede deshacer.") }
            .fullScreenCover(isPresented: $editingLines) {
                EditStonePage(block: block, line: nil, onClose: { editingLines = false }) { _ in editingLines = false; onDone() }
            }
        }
    }

    private var typeLabel: String { blockTypeLabel(block.type) }

    private func save() async {
        busy = true
        let lat = Double(latText) ?? block.lat
        let lon = Double(lonText) ?? block.lon
        // Preservamos type/foto/sector y las VÍAS (si no, se borrarían).
        let lines = block.lines.map {
            // Se manda el id de la via existente: sin el, el servidor tiene que
            // adivinar cual era cual y puede mover el ✓ del diario de alguien.
            CreateBlockLineRequest(id: $0.id, name: $0.name, grade: $0.grade, startType: $0.startType, linePath: $0.linePath, photoPath: $0.photoPath, faceOrder: $0.faceOrder, description: $0.lineDescription, variant: $0.variant)
        }
        let trimmed = desc.trimmingCharacters(in: .whitespacesAndNewlines)
        let req = CreateBlockRequest(type: block.type, name: name, lat: lat, lon: lon,
                                     photoPath: block.photoPath,
                                     description: trimmed.isEmpty ? nil : trimmed,
                                     lines: lines, sectorBlockId: block.sectorBlockId,
                                     discipline: block.type == "BLOCK" ? discipline : nil,
                                     geometry: block.geometry, path: block.path, direction: block.direction)
        let done = await reporting(L("error_unknown")) { _ = try await AppDependencies.shared.container.updateBlock.invoke(blockId: block.id, req: req) } != nil
        busy = false
        if done { dismiss(); onDone() }
    }

    private func remove() async {
        busy = true
        let done = await reporting(L("error_unknown")) { _ = try await AppDependencies.shared.container.deleteBlock.invoke(blockId: block.id) } != nil
        busy = false
        if done { dismiss(); onDone() }
    }

    private func field(_ label: String, _ text: Binding<String>, _ ph: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            TextField(ph, text: text).font(.system(size: 15)).foregroundStyle(Cumbre.ink)
                .padding(10).overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
        }
    }
}
