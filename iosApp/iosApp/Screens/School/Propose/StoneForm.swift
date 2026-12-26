import CoreLocation
import Foundation
import Shared
import UIKit

// Lo que se rellena de una piedra: sus fotos, cada una con sus líneas. Lo comparten proponerla, editarla y el panel de administración.

/// Grados que se pueden poner, de fácil a difícil.
let BOULDER_GRADES = ["3", "4", "5", "5+",
                      "6a", "6a+", "6b", "6b+", "6c", "6c+",
                      "7a", "7a+", "7b", "7b+", "7c", "7c+",
                      "8a", "8a+", "8b", "8b+", "8c", "8c+",
                      "9a", "PROY"]

/// Siglas de inicio que viajan al proponer.
let START_TYPES = ["PIE", "SIT", "SEMI", "LANCE", "TRAV"]

/// El inicio como lo guarda el servidor (STAND, JUMP) en las siglas que se mandan.
func startTypeForUi(_ t: String?) -> String? {
    switch t?.uppercased() {
    case "STAND", "PIE": return "PIE"
    case "SIT": return "SIT"
    case "SEMI": return "SEMI"
    case "JUMP", "LANCE": return "LANCE"
    case "TRAV": return "TRAV"
    default: return nil
    }
}

/// Una línea de la piedra que se rellena.
struct BoulderBlockForm: Identifiable, Equatable {
    let id = UUID()
    var name = ""
    var grade: String?
    var startType: String?
    /// Puntos de 0 a 1 sobre su foto.
    var line: [CGPoint] = []
    /// La línea publicada a la que corresponde; nil = nueva. Con él, el servidor la corrige en vez de añadir otra.
    var existingLineId: String?
    /// Dirección de su foto: sin ella, el servidor la pondría en la portada.
    var facePhoto: String?
    var descriptionText = ""
    var variant = ""

    /// Aún no se ha puesto nada en ella.
    var isBlank: Bool {
        existingLineId == nil && grade == nil && startType == nil && line.isEmpty
            && [name, descriptionText, variant].allSatisfy { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    }
}

/// Una foto de la piedra y las líneas dibujadas sobre ella.
struct BoulderFaceForm: Identifiable, Equatable {
    let id = UUID()
    /// Elegida ahora y sin subir.
    var photo: UIImage?
    /// La que ya tiene en el servidor.
    var existingPhoto: String?
    var blocks: [BoulderBlockForm] = [BoulderBlockForm()]
    /// Hacia dónde mira esta foto.
    var orientation: String?

    var hasPhoto: Bool { photo != nil || existingPhoto != nil }
    /// Es otra foto que la que tenía: puede que haya que volver a dibujar.
    var replaced: Bool { photo != nil && existingPhoto != nil }
}

/// Las líneas como las espera el servidor. `linePath` es un texto JSON dentro del JSON. `sent` = cómo venían en la propuesta: un texto
/// que se ha vaciado va como «», que es borrarlo, y uno que no venía sigue sin tocarse.
func buildBloquesJson(_ blocks: [BoulderBlockForm], sent: String?) -> String {
    let before = ((sent?.data(using: .utf8)).flatMap { (try? JSONSerialization.jsonObject(with: $0)) as? [[String: Any]] } ?? [])
        .reduce(into: [String: [String: Any]]()) { all, line in if let id = line["targetLineId"] as? String { all[id] = line } }
    func text(_ now: String, _ key: String, of b: BoulderBlockForm) -> Any {
        if !now.isEmpty { return now }
        guard let id = b.existingLineId, before[id]?[key] is String else { return NSNull() }
        return ""
    }
    return json(blocks.enumerated().map { idx, b -> [String: Any] in
        ["idx": idx, "name": text(b.name, "name", of: b), "grade": orNull(b.grade), "startType": orNull(b.startType),
         "linePath": json(b.line.map { ["x": Double($0.x), "y": Double($0.y)] }),
         "targetLineId": orNull(b.existingLineId), "photoUrl": orNull(b.facePhoto),
         "description": text(b.descriptionText, "description", of: b), "variant": text(b.variant, "variant", of: b)]
    })
}

/// Un cambio a medias puesto al día con la piedra de ahora: lo que se tocó aquí manda, y lo que otros añadieron o corrigieron mientras no
/// se pierde. `base` = las líneas que tenía al empezar. Lo decide `StoneEditMerge`, común con Android.
func mergeEdit(_ draft: [BoulderFaceForm], base: [BoulderBlockForm]?, current: [BoulderFaceForm]) -> [BoulderFaceForm] {
    func plain(_ f: BoulderFaceForm, photo: String?) -> [String: Any] {
        var out: [String: Any] = ["vias": f.blocks.map(\.stored)]
        out["existingPhotoPath"] = f.existingPhoto
        out["localPhotoPath"] = photo
        return out
    }
    // La foto nueva no se toca: basta con saber de cuál de las del borrador es.
    let merged = StoneEditMerge.shared.mergeJson(
        draft: json(draft.enumerated().map { i, f in plain(f, photo: f.photo == nil ? nil : String(i)) }),
        base: base.map { json($0.map(\.stored)) }, current: json(current.map { plain($0, photo: nil) }))
    guard let data = merged.data(using: .utf8), let faces = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]] else { return draft }
    return faces.map { f in
        let from = (f["localPhotoPath"] as? String).flatMap { Int($0) }.map { draft[$0] }
        return BoulderFaceForm(photo: from?.photo, existingPhoto: f["existingPhotoPath"] as? String,
                               blocks: (f["vias"] as? [[String: Any]] ?? []).map { BoulderBlockForm(stored: $0) }, orientation: from?.orientation)
    }
}

extension BoulderBlockForm {
    /// Como se guarda en el móvil: borradores y envíos que esperan cobertura.
    var stored: [String: Any] {
        ["name": name, "grade": orNull(grade), "startType": orNull(startType), "points": line.map { [Double($0.x), Double($0.y)] },
         "targetLineId": orNull(existingLineId), "description": descriptionText, "variant": variant]
    }

    /// Lee también lo guardado por versiones anteriores, que usaban otros nombres para los puntos y la descripción.
    init(stored v: [String: Any]) {
        name = v["name"] as? String ?? ""
        grade = v["grade"] as? String
        startType = v["startType"] as? String
        descriptionText = (v["description"] ?? v["descriptionText"]) as? String ?? ""
        variant = v["variant"] as? String ?? ""
        existingLineId = v["targetLineId"] as? String
        line = ((v["points"] ?? v["line"]) as? [[Double]] ?? []).filter { $0.count >= 2 }.map { CGPoint(x: $0[0], y: $0[1]) }
    }
}

/// El trazado de un muro, «[[lat,lon],…]».
func parseWallPath(_ json: String?) -> [CLLocationCoordinate2D] {
    guard let data = json?.data(using: .utf8), let arr = try? JSONSerialization.jsonObject(with: data) as? [[Double]] else { return [] }
    return arr.compactMap { $0.count >= 2 ? CLLocationCoordinate2D(latitude: $0[0], longitude: $0[1]) : nil }
}

func buildPathJson(_ pts: [CLLocationCoordinate2D]) -> String { json(pts.map { [$0.latitude, $0.longitude] }) }

private func orNull(_ s: String?) -> Any { s ?? NSNull() }

private func json(_ value: Any) -> String {
    (try? JSONSerialization.data(withJSONObject: value)).map { String(decoding: $0, as: UTF8.self) } ?? "[]"
}
