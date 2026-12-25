import CoreLocation
import Foundation
import Shared

/// Lo que se puede dejar en la lista con las pastillas.
enum AdminProposalFilter: String, CaseIterable {
    case all = "Todas", stones = "Piedras", changes = "Cambios", moves = "Mover", sectors = "Sectores", parkings = "Parkings", schools = "Escuelas"
}

/// Algo que manda la gente: una escuela nueva o un cambio en una que ya está.
struct AdminProposal: Identifiable {
    enum Source { case school(Submission), change(Contribution) }
    let source: Source
    /// Qué es: «Piedra nueva», «Corrige una línea»…
    let kind: String
    let icon: String
    let filter: AdminProposalFilter
    /// Lo que cambia, en una línea.
    let summary: String

    var id: String {
        switch source {
        case .school(let s): return "school-\(s.id)"
        case .change(let c): return "change-\(c.id)"
        }
    }
    var change: Contribution? { if case .change(let c) = source { return c } else { return nil } }
    var newSchool: Submission? { if case .school(let s) = source { return s } else { return nil } }

    var name: String { newSchool?.proposedName ?? change?.name?.nilIfBlank ?? change?.schoolName ?? "" }
    /// nil = es la escuela lo que se propone.
    var schoolName: String? { change?.schoolName }
    var authorUid: String? { newSchool?.submittedByUid ?? change?.submittedByUid }
    var authorName: String? { newSchool?.submittedByName ?? change?.submittedByName }
    var authorPhoto: String? { newSchool?.submittedByPhotoPath ?? change?.submittedByPhotoPath }
    var reviewer: String? { newSchool?.reviewedByName ?? change?.reviewedByName }
    var status: String { newSchool?.status ?? change?.status ?? "" }
    var rejected: Bool { status == "REJECTED" }
    var pending: Bool { status == "PENDING" }
    var reason: String? { (newSchool?.reviewReason ?? change?.reviewReason)?.nilIfBlank }
    var createdAt: String? { newSchool?.createdAt ?? change?.createdAt }
    var reviewedAt: String? { newSchool?.reviewedAt ?? change?.reviewedAt }
    var note: String? { (newSchool?.notes ?? change?.notes)?.nilIfBlank }
    var place: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: newSchool?.proposedLat ?? change?.lat ?? 0, longitude: newSchool?.proposedLon ?? change?.lon ?? 0)
    }

    /// A qué se puede ir a cambiarlo después de revisado; nil si no llegó a existir.
    enum Target { case school(String), block(String) }
    var target: Target? {
        if let s = newSchool { return s.createdSchoolId.map { .school($0) } }
        guard let c = change else { return nil }
        if c.type == "SCHOOL_NAME_CORRECTION" || c.type == "SCHOOL_STYLE_CORRECTION" { return .school(c.schoolId) }
        return (c.createdBlockId ?? c.targetBlockId).map { .block($0) }
    }
}

extension AdminProposal {
    init(_ s: Submission) {
        self.init(source: .school(s), kind: "Escuela nueva", icon: "map", filter: .schools,
                  summary: adminJoin(s.proposedRegion, s.proposedRockType, s.proposedStyle))
    }

    init(_ c: Contribution) {
        let what = AdminProposal.describe(c)
        self.init(source: .change(c), kind: what.kind, icon: what.icon, filter: what.filter, summary: what.summary)
    }

    private struct What { let kind: String; let icon: String; let filter: AdminProposalFilter; let summary: String }

    private static func describe(_ c: Contribution) -> What {
        switch c.type.uppercased() {
        case "PARKING": return What(kind: "Parking nuevo", icon: "parkingsign", filter: .parkings, summary: c.description_?.nilIfBlank ?? "Se añade al mapa")
        case "SECTOR": return What(kind: "Sector nuevo", icon: "square.dashed", filter: .sectors, summary: c.description_?.nilIfBlank ?? "Se añade al mapa")
        case "ASSIGN_SECTOR": return What(kind: "Asigna un sector", icon: "square.dashed", filter: .sectors, summary: "Pasa a otro sector")
        case "POSITION_CORRECTION":
            return What(kind: c.targetBlockId == nil ? "Mueve la escuela" : "Mueve una piedra", icon: "arrow.up.and.down.and.arrow.left.and.right",
                        filter: .moves, summary: distance(c).map { "\($0) más allá" } ?? "Cambia de sitio")
        case "BLOCK_NAME_CORRECTION", "SCHOOL_NAME_CORRECTION":
            return What(kind: "Corrige un nombre", icon: "textformat", filter: .changes, summary: "Pasa a llamarse «\(c.name ?? "")»")
        case "SCHOOL_STYLE_CORRECTION": return What(kind: "Corrige el estilo", icon: "textformat", filter: .changes, summary: "Cambia qué se escala")
        case "BOULDER": return stone(c)
        default: return What(kind: "Propuesta", icon: "pencil", filter: .changes, summary: c.notes ?? "")
        }
    }

    /// Las piedras: nuevas, con líneas de más o con líneas corregidas. En el servidor son todas del mismo tipo.
    private static func stone(_ c: Contribution) -> What {
        let vias = TopoParse.proposedVias(c.bloquesJson)
        let fixed = vias.filter { $0.targetLineId != nil }.count
        let added = vias.count - fixed
        let grades = vias.compactMap { $0.line.grade?.nilIfBlank }.prefix(4).joined(separator: ", ")
        if c.targetBlockId == nil {
            let wall = (c.geometry ?? "").uppercased() == "LINE"
            return What(kind: wall ? "Muro nuevo" : "Piedra nueva", icon: "mountain.2", filter: .stones,
                        summary: adminJoin(adminCount(vias.count, "línea", "líneas"), grades))
        }
        if fixed > 0 {
            return What(kind: fixed == 1 ? "Corrige una línea" : "Corrige \(fixed) líneas", icon: "pencil", filter: .changes,
                        summary: adminJoin(added > 0 ? "y añade \(added)" : nil, vias.first?.line.name, grades))
        }
        if added > 0 {
            return What(kind: added == 1 ? "Añade un bloque" : "Añade \(added) bloques", icon: "plus", filter: .changes,
                        summary: adminJoin(vias.first?.line.name, grades))
        }
        return What(kind: "Cambia una piedra", icon: "pencil", filter: .changes, summary: "El trazado o el orden")
    }

    /// Cuánto se mueve: «35 m».
    static func distance(_ c: Contribution) -> String? {
        guard let lat = c.proposedLat?.doubleValue, let lon = c.proposedLon?.doubleValue else { return nil }
        let meters = Geo.shared.haversineKm(lat1: c.lat, lon1: c.lon, lat2: lat, lon2: lon) * 1000
        return meters >= 1000 ? String(format: "%.1f km", meters / 1000).replacingOccurrences(of: ".", with: ",") : "\(Int(meters.rounded())) m"
    }

    struct Thumb { let photo: String; let line: String?; let grade: String? }

    /// La primera línea dibujada, para la miniatura.
    var thumb: Thumb? {
        guard let c = change else { return nil }
        let data = Data((c.bloquesJson ?? "").utf8)
        let rows = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        let drawn = rows.first { ($0["linePath"] as? String)?.nilIfBlank != nil }
        guard let photo = (drawn?["photoUrl"] as? String)?.nilIfBlank ?? c.photoUrl?.nilIfBlank else { return nil }
        return Thumb(photo: photo, line: drawn?["linePath"] as? String, grade: drawn?["grade"] as? String)
    }
}

/// Un dato que cambia: cómo estaba (nil = no estaba) y cómo queda.
struct AdminChange { let label: String; let old: String?; let new: String }

/// Una foto de la piedra: cómo está y cómo queda con la propuesta.
struct AdminFace {
    var oldPhoto: String?
    var oldLines: [TopoLineVM] = []
    var newPhoto: String?
    /// Las que no se tocan, las que se sustituyen y las que llegan.
    var kept: [TopoLineVM] = []
    var replaced: [TopoLineVM] = []
    var lines: [TopoLineVM] = []

    var photoChanged: Bool { oldPhoto != nil && newPhoto != nil && oldPhoto != newPhoto }
    /// Se puede comparar: había foto y cambia ella o lo dibujado.
    var comparable: Bool { oldPhoto != nil && (photoChanged || drawingChanged) }
    var drawingChanged: Bool {
        replaced.count != lines.count || zip(replaced, lines).contains { !TopoParse.pointsEqual($0.points, $1.points) }
    }

    /// Una por foto, en el orden de la propuesta. `target` nil = piedra nueva.
    static func all(vias: [TopoParse.ProposedVia], cover: String?, target: Block?) -> [AdminFace] {
        var order: [String] = []
        var groups: [String: [TopoParse.ProposedVia]] = [:]
        for v in vias {
            let key = v.photoUrl ?? ""
            if groups[key] == nil { order.append(key) }
            groups[key, default: []].append(v)
        }
        if order.isEmpty, let cover = cover?.nilIfBlank { return [AdminFace(newPhoto: cover)] }
        return order.map { face(photo: $0.nilIfBlank, vias: groups[$0] ?? [], cover: cover?.nilIfBlank, target: target) }
    }

    private static func face(photo: String?, vias: [TopoParse.ProposedVia], cover: String?, target: Block?) -> AdminFace {
        guard let target else { return AdminFace(newPhoto: photo ?? cover, lines: vias.map(\.line)) }
        let ids = Set(vias.compactMap(\.targetLineId))
        let faces = target.facesOrDerived()
        // La cara de las líneas que corrige; si solo añade, la de esa foto; sin foto propia, la primera. Una foto que no está = cara nueva.
        let old = faces.first { f in f.lines.contains { ids.contains($0.id) } }
            ?? faces.first { photo != nil && $0.photoPath == photo }
            ?? (photo == nil ? faces.first : nil)
        guard let old else { return AdminFace(newPhoto: photo ?? cover, lines: vias.map(\.line)) }
        let oldPhoto = old.photoPath ?? target.photoPath
        let replaced = vias.compactMap { v in old.lines.first { $0.id == v.targetLineId }.map { TopoLineVM($0) } }
        return AdminFace(oldPhoto: oldPhoto, oldLines: old.lines.map { TopoLineVM($0) }, newPhoto: photo ?? oldPhoto,
                         kept: old.lines.filter { !ids.contains($0.id) }.map { TopoLineVM($0) }, replaced: replaced, lines: vias.map(\.line))
    }
}

/// Lo que cambia una propuesta, dato a dato, y lo que deja igual. El inicio se compara ya traducido: «STAND» y «PIE» son lo mismo.
struct AdminDiff {
    var changes: [AdminChange] = []
    var same: [String] = []

    init(_ p: AdminProposal, blocks: [Block]) {
        if let s = p.newSchool {
            changes = [("Zona", s.proposedRegion), ("Dónde", s.proposedLocation), ("Roca", s.proposedRockType), ("Estilo", s.proposedStyle), ("Fuente", s.proposedSource)]
                .compactMap { label, value in value?.nilIfBlank.map { AdminChange(label: label, old: nil, new: $0) } }
        } else if let c = p.change {
            let target = blocks.first { $0.id == c.targetBlockId }
            switch c.type.uppercased() {
            case "ASSIGN_SECTOR":
                let old = blocks.first { $0.id == target?.sectorBlockId }?.name
                changes = [AdminChange(label: "Sector", old: old, new: blocks.first { $0.id == c.sectorBlockId }?.name ?? "Sin nombre")]
                same = ["el sitio", "las líneas"]
            case "POSITION_CORRECTION":
                changes = [AdminChange(label: "Dónde está", old: nil, new: AdminProposal.distance(c).map { "A \($0) de donde estaba" } ?? "En otro sitio")]
                if let why = c.correctionReason?.nilIfBlank { changes.append(AdminChange(label: "Por qué", old: nil, new: why)) }
                same = ["el nombre", "las líneas"]
            case "BLOCK_NAME_CORRECTION": changes = [AdminChange(label: "Nombre", old: target?.placeName, new: c.name ?? "")]
            case "SCHOOL_NAME_CORRECTION": changes = [AdminChange(label: "Nombre", old: c.schoolName, new: c.name ?? "")]
            case "BOULDER": lines(TopoParse.proposedVias(c.bloquesJson), target: target)
            default: break
            }
            if let more = c.description_?.nilIfBlank { changes.append(AdminChange(label: "Descripción", old: target?.descriptionText?.nilIfBlank, new: more)) }
        }
    }

    private mutating func lines(_ vias: [TopoParse.ProposedVia], target: Block?) {
        guard let target else { return }
        var touched: Set<String> = []
        let fixed = vias.filter { $0.targetLineId != nil }
        for v in vias {
            guard let id = v.targetLineId, let old = target.lines.first(where: { $0.id == id }) else {
                changes.append(AdminChange(label: "Línea nueva", old: nil, new: adminJoin(v.line.name, v.line.grade, startTypeLabel(v.line.startType))))
                continue
            }
            let of = fixed.count > 1 ? " de «\(old.name)»" : ""
            func compare(_ label: String, _ before: String?, _ after: String?) {
                guard before?.nilIfBlank != after?.nilIfBlank else { return }
                touched.insert(label)
                changes.append(AdminChange(label: label + of, old: before?.nilIfBlank, new: after?.nilIfBlank ?? "Sin poner"))
            }
            compare("Nombre", old.name, v.line.name)
            compare("Grado", old.grade, v.line.grade)
            compare("Variante", old.variant, v.line.variant)
            compare("Inicio", startTypeLabel(old.startType), startTypeLabel(v.line.startType))
            compare("Descripción", old.lineDescription, v.line.desc)
            if !TopoParse.pointsEqual(v.line.points, TopoParse.points(old.linePath)) {
                touched.insert("Dibujo")
                changes.append(AdminChange(label: "Dibujo" + of, old: nil, new: "Trazado de nuevo"))
            }
        }
        if !fixed.isEmpty {
            same = [("Nombre", "el nombre"), ("Grado", "el grado"), ("Inicio", "el inicio"), ("Dibujo", "el dibujo")]
                .filter { !touched.contains($0.0) }.map(\.1)
        }
    }
}

/// Una línea tal como va a quedar en la piedra.
struct AdminResultLine: Identifiable {
    enum Mark { case none, new, changed }
    let id: String
    let line: TopoLineVM
    let mark: Mark

    static func all(_ c: Contribution, target: Block?) -> [AdminResultLine] {
        let vias = TopoParse.proposedVias(c.bloquesJson)
        let fixed = Dictionary(vias.compactMap { v in v.targetLineId.map { ($0, v.line) } }, uniquingKeysWith: { _, b in b })
        let current = (target?.lines ?? []).map { l in
            AdminResultLine(id: l.id, line: fixed[l.id] ?? TopoLineVM(l), mark: fixed[l.id] == nil ? .none : .changed)
        }
        let known = Set(current.map(\.id))
        let added = vias.enumerated().filter { $0.element.targetLineId.map { !known.contains($0) } ?? true }
        return current + added.map { AdminResultLine(id: "new-\($0.offset)", line: $0.element.line, mark: target == nil ? .none : .new) }
    }
}
