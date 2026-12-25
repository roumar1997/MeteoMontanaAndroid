import Foundation
import UIKit

/// Piedras a medias: lo que se llevaba escrito al cerrar sin enviar, con sus fotos. Se queda en este móvil y no lo ve nadie.
/// Una piedra nueva por escuela y una edición por piedra.
enum StoneDraftStore {
    enum Key {
        case new(schoolId: String), edit(blockId: String)

        fileprivate var folder: String { if case .new = self { return "borradores-piedra" } else { return "borradores-edicion-piedra" } }
        fileprivate var name: String {
            let id: String
            switch self { case .new(let s): id = s; case .edit(let b): id = b }
            // Va en el nombre del fichero: una barra escribiría donde no toca.
            return String(id.map { $0.isLetter || $0.isNumber || $0 == "-" ? $0 : "_" })
        }
    }

    struct Draft {
        var lat: Double
        var lon: Double
        /// nil en los guardados por versiones anteriores.
        var discipline: String?
        var geometry: String?
        var direction: String?
        var sectorId: String?
        var orientation: String?
        var path: [[Double]]
        var faces: [BoulderFaceForm]
        /// La foto por la que se iba; nil = ya se estaba repasando, o es de antes de guardarlo.
        var photo: Int?
    }

    static func save(_ d: Draft, _ key: Key) {
        clear(key)
        let faces = d.faces.enumerated().map { i, f -> [String: Any] in
            var out: [String: Any] = ["blocks": f.blocks.map(\.stored)]
            if let data = f.photo?.jpegData(compressionQuality: 0.85) {
                let file = "\(key.name)-cara\(i).jpg"
                try? data.write(to: folder(key).appendingPathComponent(file))
                out["photoFile"] = file
            }
            out["orientation"] = f.orientation
            out["existingPhoto"] = f.existingPhoto
            return out
        }
        var root: [String: Any] = ["lat": d.lat, "lon": d.lon, "path": d.path, "faces": faces]
        root["discipline"] = d.discipline
        root["photo"] = d.photo
        root["geometry"] = d.geometry
        root["direction"] = d.direction
        root["sectorId"] = d.sectorId
        root["orientation"] = d.orientation
        guard let data = try? JSONSerialization.data(withJSONObject: root) else { return }
        try? data.write(to: file(key))
    }

    /// nil ante cualquier problema: un borrador roto no puede impedir proponer.
    static func load(_ key: Key) -> Draft? {
        guard let data = try? Data(contentsOf: file(key)), let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return nil }
        let photo = { (name: String?) in name.flatMap { try? Data(contentsOf: folder(key).appendingPathComponent($0)) }.flatMap { UIImage(data: $0) } }
        let faces: [BoulderFaceForm]
        if let old = o["faces"] as? [[[String: Any]]] {
            // Ediciones guardadas por versiones anteriores: solo las líneas y, aparte, las fotos nuevas.
            let files = o["fotos"] as? [String: String] ?? [:]
            faces = old.enumerated().map { i, lines in BoulderFaceForm(photo: photo(files[String(i)]), blocks: lines.map { BoulderBlockForm(stored: $0) }) }
        } else {
            faces = (o["faces"] as? [[String: Any]] ?? []).map { f in
                BoulderFaceForm(photo: photo(f["photoFile"] as? String), existingPhoto: f["existingPhoto"] as? String,
                                blocks: (f["blocks"] as? [[String: Any]] ?? []).map { BoulderBlockForm(stored: $0) }, orientation: f["orientation"] as? String)
            }
        }
        return Draft(lat: o["lat"] as? Double ?? 0, lon: o["lon"] as? Double ?? 0, discipline: o["discipline"] as? String,
                     geometry: o["geometry"] as? String, direction: o["direction"] as? String, sectorId: o["sectorId"] as? String,
                     orientation: o["orientation"] as? String, path: o["path"] as? [[Double]] ?? [], faces: faces, photo: o["photo"] as? Int)
    }

    static func clear(_ key: Key) {
        let files = (try? FileManager.default.contentsOfDirectory(atPath: folder(key).path)) ?? []
        for f in files where f == key.name + ".json" || f.hasPrefix(key.name + "-cara") {
            try? FileManager.default.removeItem(at: folder(key).appendingPathComponent(f))
        }
    }

    private static func folder(_ key: Key) -> URL {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent(key.folder, isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    private static func file(_ key: Key) -> URL { folder(key).appendingPathComponent(key.name + ".json") }
}
