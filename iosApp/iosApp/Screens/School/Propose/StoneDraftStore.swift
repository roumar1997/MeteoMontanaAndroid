import Foundation
import UIKit

/// Piedras a medias: lo que se llevaba escrito al dejarlas, con sus fotos. Se quedan en este móvil y no las ve nadie. Puede haber
/// varias nuevas a la vez, cada una con su id, y una edición por piedra. Gemelo de `StoneDraftStore.kt` y `EditBlockDraftStore.kt`.
enum StoneDraftStore {
    enum Key: Hashable {
        case new(id: String), edit(blockId: String)

        var id: String { switch self { case .new(let id): return id; case .edit(let id): return id } }
        var isEdit: Bool { if case .edit = self { return true } else { return false } }
        fileprivate var folder: String { isEdit ? "borradores-edicion-piedra" : "borradores-piedra" }
        /// Va en el nombre del fichero: una barra escribiría donde no toca.
        fileprivate var name: String { String(id.map { $0.isLetter || $0.isNumber || $0 == "-" ? $0 : "_" }) }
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
        /// De quién es, para enseñarla fuera de la escuela.
        var schoolId: String?
        var schoolName: String?
        /// Cómo se llama la piedra que se cambia.
        var blockName: String?
        /// Las líneas que tenía la piedra al empezar a cambiarla; nil en los de versiones anteriores.
        var base: [BoulderBlockForm]?
        /// Con qué se envía un cambio: dos envíos de lo mismo son una sola propuesta.
        var clientKey: String?
    }

    /// Lo justo para reconocerla en una lista, sin abrir sus fotos.
    struct Summary: Identifiable, Equatable {
        let key: Key
        let schoolId: String?
        let schoolName: String?
        let blockName: String?
        /// Su primera línea con nombre.
        let firstLine: String?
        let photos: Int
        let photoFile: URL?
        let savedAt: Date
        /// Con qué se envía; nil en cambios guardados por versiones anteriores.
        let clientKey: String?
        var id: String { (key.isEdit ? "edit:" : "new:") + key.id }
    }

    /// false si no ha quedado guardada entera: falta una foto o no se ha podido escribir. Lo que hubiera antes no se toca hasta
    /// tener lo nuevo escrito.
    @discardableResult
    static func save(_ d: Draft, _ key: Key, at date: Date = Date()) -> Bool {
        var files: Set<String> = []
        var complete = true
        let faces = d.faces.map { f -> [String: Any] in
            var out: [String: Any] = ["blocks": f.blocks.map(\.stored)]
            if let photo = f.photo {
                let file = "\(key.name)-foto-\(UUID().uuidString).jpg"
                if let data = photo.jpegData(compressionQuality: 0.85), (try? data.write(to: folder(key).appendingPathComponent(file), options: .atomic)) != nil {
                    out["photoFile"] = file
                    files.insert(file)
                } else { complete = false }
            }
            out["orientation"] = f.orientation
            out["existingPhoto"] = f.existingPhoto
            return out
        }
        var root: [String: Any] = ["id": key.id, "savedAt": date.timeIntervalSince1970, "lat": d.lat, "lon": d.lon, "path": d.path, "faces": faces]
        root["schoolId"] = d.schoolId
        root["schoolName"] = d.schoolName
        root["blockName"] = d.blockName
        root["base"] = d.base?.map(\.stored)
        root["clientKey"] = d.clientKey
        root["discipline"] = d.discipline
        root["photo"] = d.photo
        root["geometry"] = d.geometry
        root["direction"] = d.direction
        root["sectorId"] = d.sectorId
        root["orientation"] = d.orientation
        guard let data = try? JSONSerialization.data(withJSONObject: root), (try? data.write(to: file(key), options: .atomic)) != nil else {
            for f in files { try? FileManager.default.removeItem(at: folder(key).appendingPathComponent(f)) }
            return false
        }
        deletePhotos(key, except: files)
        return complete
    }

    /// nil ante cualquier problema: un borrador roto no puede impedir proponer.
    static func load(_ key: Key) -> Draft? {
        guard let o = json(file(key)) else { return nil }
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
                     orientation: o["orientation"] as? String, path: o["path"] as? [[Double]] ?? [], faces: faces, photo: o["photo"] as? Int,
                     schoolId: o["schoolId"] as? String, schoolName: o["schoolName"] as? String, blockName: o["blockName"] as? String,
                     base: (o["base"] as? [[String: Any]])?.map { BoulderBlockForm(stored: $0) }, clientKey: o["clientKey"] as? String)
    }

    /// Todas, de la última a la primera.
    static func all() -> [Summary] {
        migrate()
        return (summaries(edits: false) + summaries(edits: true)).sorted { $0.savedAt > $1.savedAt }
    }

    static func clear(_ key: Key) {
        try? FileManager.default.removeItem(at: file(key))
        deletePhotos(key, except: [])
    }

    /// Borra el cambio a medias que se envió con esa clave.
    static func clearEdit(sentAs clientKey: String) {
        for d in summaries(edits: true) where d.clientKey == clientKey { clear(d.key) }
    }

    private static func summaries(edits: Bool) -> [Summary] {
        files(edits: edits).compactMap { url in
            guard let o = json(url) else { return nil }
            let id = o["id"] as? String ?? url.deletingPathExtension().lastPathComponent
            let faces = o["faces"] as? [[String: Any]] ?? []
            let old = o["faces"] as? [[[String: Any]]] ?? []
            let lines = faces.flatMap { $0["blocks"] as? [[String: Any]] ?? [] } + old.flatMap { $0 }
            let oldFiles = o["fotos"] as? [String: String] ?? [:]
            let photos = faces.compactMap { $0["photoFile"] as? String } + oldFiles.sorted { $0.key < $1.key }.map(\.value)
            let name = lines.lazy.compactMap { ($0["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) }.first { !$0.isEmpty }
            return Summary(key: edits ? .edit(blockId: id) : .new(id: id), schoolId: o["schoolId"] as? String, schoolName: o["schoolName"] as? String,
                           blockName: o["blockName"] as? String, firstLine: name, photos: photos.count,
                           photoFile: photos.first.map { url.deletingLastPathComponent().appendingPathComponent($0) },
                           savedAt: savedAt(o, url), clientKey: edits ? o["clientKey"] as? String : id)
        }
    }

    /// Hasta la 2.29 había una por escuela, y el fichero se llamaba como ella. Con id propio caben varias, y es el que la identifica
    /// al enviarla.
    static func migrate() {
        for url in files(edits: false) {
            guard let o = json(url), o["id"] == nil else { continue }
            let school = url.deletingPathExtension().lastPathComponent
            guard var draft = load(.new(id: school)) else { continue }
            draft.schoolId = draft.schoolId ?? school
            if save(draft, .new(id: UUID().uuidString.lowercased()), at: savedAt(o, url)) { clear(.new(id: school)) }
        }
    }

    private static func savedAt(_ o: [String: Any], _ url: URL) -> Date {
        if let at = o["savedAt"] as? Double { return Date(timeIntervalSince1970: at) }
        return (try? url.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate ?? Date()
    }

    private static func files(edits: Bool) -> [URL] {
        let dir = folder(edits ? .edit(blockId: "") : .new(id: ""))
        return ((try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.contentModificationDateKey])) ?? []).filter { $0.pathExtension == "json" }
    }

    private static func json(_ url: URL) -> [String: Any]? {
        (try? Data(contentsOf: url)).flatMap { (try? JSONSerialization.jsonObject(with: $0)) as? [String: Any] }
    }

    /// «cara» es como las llamaban las versiones anteriores.
    private static func deletePhotos(_ key: Key, except kept: Set<String>) {
        let files = (try? FileManager.default.contentsOfDirectory(atPath: folder(key).path)) ?? []
        for f in files where !kept.contains(f) && (f.hasPrefix(key.name + "-foto-") || f.hasPrefix(key.name + "-cara")) {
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
