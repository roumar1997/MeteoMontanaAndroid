import Foundation
import Shared
import UIKit

/// Cómo ha acabado un envío.
enum SendResult {
    case sent
    /// Guardado en el móvil: saldrá solo cuando haya cobertura.
    case queued
    case failed(String)

    init(_ o: SendOutcome) {
        switch o.state {
        case .sent: self = .sent
        case .queued: self = .queued
        case .failed:
            if o.failure == .photoLost { self = .failed(L("pr_photo_lost")) }
            else if o.photo > 0 { self = .failed(L("pr_photo_not_uploaded", Int(o.photo))) }
            else if o.failure == .rejected { self = .failed(L("pp_rejected")) }
            else { self = .failed(L("pr_send_error")) }
        }
    }
}

/// Manda una piedra nueva o editada. Sin cobertura, o si se corta a mitad, se queda guardada y sale sola (`ContributionQueue`).
@MainActor
struct StoneSender {
    let editor: StoneEditor

    func send() async -> SendResult {
        let faces = editor.facesToSend
        let photos = faces.map(\.photo)
        // Reducir y escribir varias fotos tarda: fuera del hilo de la pantalla.
        let kept = await Task.detached(priority: .userInitiated) { photos.map { $0.flatMap(OutboxPhotos.keep) } }.value
        // Sin su foto, las líneas acabarían dibujadas sobre otra: mejor no mandar nada.
        guard faces.indices.allSatisfy({ faces[$0].photo == nil || kept[$0] != nil }) else { return drop(kept, .failed(L("pr_photo_lost"))) }
        guard let data = try? JSONSerialization.data(withJSONObject: payload(faces, kept)) else { return drop(kept, .failed(L("pr_send_error"))) }
        do {
            let result = SendResult(try await AppDependencies.shared.contributions.sendStoneJson(payloadJson: String(decoding: data, as: UTF8.self)))
            if case .queued = result { return result }
            return drop(kept, result)
        } catch { return drop(kept, .failed(L("pr_send_error"))) }
    }

    /// Las fotos que ya no espera nadie.
    private func drop(_ kept: [String?], _ result: SendResult) -> SendResult {
        for path in kept.compactMap({ $0 }) { try? FileManager.default.removeItem(at: OutboxPhotos.url(path)) }
        return result
    }

    /// Las claves son las de `QueuedStone`. Al editar va la piedra ENTERA, con todas sus líneas en orden: de las que tenía al empezar,
    /// el servidor borra las que falten.
    private func payload(_ faces: [BoulderFaceForm], _ kept: [String?]) -> [String: Any] {
        var body: [String: Any] = [
            "schoolId": editor.schoolId, "lat": editor.place.latitude, "lon": editor.place.longitude,
            "discipline": editor.discipline, "geometry": editor.geometry, "direction": editor.direction,
            "faces": faces.enumerated().map { i, face -> [String: Any] in
                var out: [String: Any] = ["vias": face.blocks.map(\.stored)]
                out["localPhotoPath"] = kept[i]
                out["existingPhotoPath"] = face.existingPhoto
                return out
            }
        ]
        // La misma en todos los intentos: aunque se envíe dos veces, es una sola propuesta.
        body["clientKey"] = editor.draftId
        body["schoolName"] = editor.schoolName
        body["pathJson"] = editor.wallJson
        if let block = editor.block {
            body["targetBlockId"] = block.id
            body["placeName"] = block.name
            body["baseLines"] = editor.baseLines.map(\.stored)
        } else {
            body["sectorBlockId"] = editor.sectorId
            body["orientationsJson"] = editor.orientationsJson
        }
        return body
    }
}
