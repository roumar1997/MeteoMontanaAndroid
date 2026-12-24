import Foundation
import Shared
import UIKit

/// Cómo ha acabado un envío.
enum SendResult {
    case sent
    /// Guardado en el móvil: saldrá solo cuando haya cobertura.
    case queued
    case failed(String)
}

/// Manda una piedra nueva o editada, o la guarda si no hay cobertura.
@MainActor
struct StoneSender {
    let editor: StoneEditor
    private var container: IosDependencyContainer { AppDependencies.shared.container }

    func send() async -> SendResult {
        if container.networkMonitor.map({ !$0.isOnlineNow() }) ?? false { return await saveForLater() }
        var lines: [BoulderBlockForm] = []
        for (i, face) in editor.facesToSend.enumerated() {
            var photo = face.existingPhoto
            if let new = face.photo {
                // Sin su foto, las líneas acabarían dibujadas sobre otra: mejor no mandar nada.
                guard let url = try? await StorageUploader.uploadBoulderPhoto(new, schoolId: editor.schoolId, index: i) else {
                    return .failed(L("pr_photo_not_uploaded", i + 1))
                }
                photo = url
            }
            lines += face.blocks.map { var l = $0; l.facePhoto = photo; return l }
        }
        let new = editor.block == nil
        // Al editar va la piedra ENTERA, con todas sus líneas en orden: lo que falte, el servidor lo borra.
        let request = ContributionRequest(
            type: "BOULDER", name: nil, lat: editor.place.latitude, lon: editor.place.longitude, notes: nil, description: nil,
            proposedLat: nil, proposedLon: nil, correctionReason: nil, targetBlockId: editor.block?.id, targetLineId: nil,
            sectorBlockId: new ? editor.sectorId : nil, photoUrl: new ? lines.compactMap(\.facePhoto).first : nil,
            bloquesJson: buildBloquesJson(lines), topoLinesJson: nil, discipline: editor.discipline, geometry: editor.geometry,
            path: editor.wallJson, direction: editor.direction, orientationsJson: new ? editor.orientationsJson : nil)
        do {
            _ = try await container.submitContribution.invoke(schoolId: editor.schoolId, req: request)
            return .sent
        } catch { return .failed(L("pr_send_error")) }
    }

    /// Si una foto no se puede guardar no se guarda nada a medias: se perdería sin saberlo.
    func saveForLater() async -> SendResult {
        var faces: [[String: Any]] = []
        for face in editor.facesToSend {
            var out: [String: Any] = ["vias": face.blocks.map(\.stored)]
            if let photo = face.photo {
                guard let path = Self.keep(photo) else { return .failed(L("pr_photo_lost")) }
                out["localPhotoPath"] = path
            }
            out["existingPhotoPath"] = face.existingPhoto
            faces.append(out)
        }
        var body: [String: Any] = [
            "schoolId": editor.schoolId, "lat": editor.place.latitude, "lon": editor.place.longitude,
            "discipline": editor.discipline, "geometry": editor.geometry, "direction": editor.direction, "faces": faces
        ]
        body["pathJson"] = editor.wallJson
        body["targetBlockId"] = editor.block?.id
        if editor.block == nil {
            body["sectorBlockId"] = editor.sectorId
            body["orientationsJson"] = editor.orientationsJson
        }
        do {
            let json = String(decoding: try JSONSerialization.data(withJSONObject: body), as: UTF8.self)
            if editor.block == nil {
                try await container.enqueueBoulderContribution(schoolId: editor.schoolId, payloadJson: json)
            } else {
                try await container.enqueueBlockEditContribution(schoolId: editor.schoolId, payloadJson: json)
            }
            return .queued
        } catch { return .failed(L("pr_send_error")) }
    }

    private static func keep(_ photo: UIImage) -> String? {
        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("outbox-photos", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let file = dir.appendingPathComponent(UUID().uuidString + ".jpg")
        guard let data = photo.jpegData(compressionQuality: 0.85), (try? data.write(to: file)) != nil else { return nil }
        return file.path
    }
}
