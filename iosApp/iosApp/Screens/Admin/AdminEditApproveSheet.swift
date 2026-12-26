import SwiftUI
import Shared
import CoreLocation

// EDITAR Y APROBAR: el admin retoca la propuesta y aprueba con sus cambios.
// Reparto de AdminView.swift.

enum AdminEditApprove {
    /// Caras (fotos) editables de la propuesta, en orden de aparición.
    /// Vacía = no editable (sin vías o sin ninguna foto).
    static func editableFaces(of c: Contribution) -> [String] {
        guard let json = c.bloquesJson, !json.isEmpty,
              let data = json.data(using: .utf8),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              !arr.isEmpty else { return [] }
        var photos: [String] = []
        for o in arr {
            if let p = (o["photoUrl"] as? String), !p.isEmpty, !photos.contains(p) {
                photos.append(p)
            }
        }
        if photos.isEmpty, let cover = c.photoUrl, !cover.isEmpty { return [cover] }
        return photos
    }

    /// bloquesJson → formularios editables, conservando targetLineId y cara
    /// para que el round-trip sea fiel (espejo de parseBloquesForms de Android).
    static func parseForms(_ json: String?) -> [BoulderBlockForm] {
        guard let json, let data = json.data(using: .utf8),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]
        else { return [] }
        return arr.map { o in
            var f = BoulderBlockForm()
            f.name = (o["name"] as? String) ?? ""
            f.grade = (o["grade"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            f.startType = startTypeForUi(o["startType"] as? String)
            f.line = TopoParse.points(o["linePath"] as? String)
            f.existingLineId = (o["targetLineId"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            f.facePhoto = (o["photoUrl"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            f.descriptionText = (o["description"] as? String) ?? ""
            f.variant = (o["variant"] as? String) ?? ""
            return f
        }
    }
}

/// Retocar una propuesta (nombres, grados y líneas) y aprobarla con esos cambios.
struct AdminEditApproveSheet: View {
    let contribution: Contribution
    let onApprove: (String) -> Void
    @State private var blocks: [BoulderBlockForm] = []
    @State private var drawing = false
    @State private var faceIdx = 0

    private var faces: [String] { AdminEditApprove.editableFaces(of: contribution) }
    private var facePhoto: String? { faces.indices.contains(faceIdx) ? faces[faceIdx] : faces.first }
    /// Vías de la cara seleccionada, como binding que fusiona los cambios de
    /// vuelta en la lista completa (las demás caras no se tocan).
    private var faceBlocksBinding: Binding<[BoulderBlockForm]> {
        Binding(
            get: { blocks.filter { ($0.facePhoto ?? faces.first) == facePhoto } },
            set: { updated in
                let others = blocks.filter { ($0.facePhoto ?? faces.first) != facePhoto }
                blocks = others + updated
            }
        )
    }

    var body: some View {
        AdminScreen(title: "Editar y aprobar") {
            AdminLead("Cambia lo que haga falta. Sigue constando que la mandó quien la propuso.")
            if faces.count > 1 { AdminChips(options: faces.indices.map { (key: $0, label: "Foto \($0 + 1)") }, selected: faceIdx) { faceIdx = $0 } }
            if let photo = facePhoto {
                AdminZoomPhoto(photo: photo, lines: faceBlocksBinding.wrappedValue.enumerated().map { i, b in
                    TopoLineVM(id: "\(i)", name: b.name, grade: b.grade, startType: b.startType, points: b.line)
                })
                WideButton("Editar las líneas sobre la foto", look: .soft, icon: "scribble") { drawing = true }
            }
            ForEach(blocks.indices, id: \.self) { i in
                StoneLineForm(line: $blocks[i], onDelete: blocks.count > 1 ? { blocks.remove(at: i) } : nil, withName: true)
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            WideButton("Aprobar con mis cambios", enabled: !blocks.isEmpty) { onApprove(buildBloquesJson(blocks, sent: contribution.bloquesJson)) }
                .padding(.horizontal, Floating.side).padding(.vertical, 8)
        }
        .onAppear { if blocks.isEmpty { blocks = AdminEditApprove.parseForms(contribution.bloquesJson) } }
        .fullScreenCover(isPresented: $drawing) {
            let lines = faceBlocksBinding
            LinesBoard(face: BoulderFaceForm(existingPhoto: facePhoto, blocks: lines.wrappedValue), first: 0, number: { $0 + 1 }, title: L("pr_draw"), done: L("pr_done"),
                       onBack: { drawing = false }, onChange: { lines.wrappedValue = $0 }) { EmptyView() }
        }
    }
}
