import SwiftUI

/// Guía paso a paso al proponer: dice lo SIGUIENTE que hay que hacer según lo que ya está hecho. No se cierra:
/// avanza sola. Espejo de ProposeGuideCard.kt.
struct ProposeGuideCard: View {
    let hasPhoto: Bool
    let hasData: Bool
    let hasLines: Bool

    var body: some View {
        let steps: [(done: Bool, title: String, text: String)] = [
            (hasPhoto, L("LA FOTO"), L("Haz una foto de la piedra o elígela de la galería.")),
            (hasData, L("NOMBRE Y GRADO"), L("Abre tu ascenso y ponle nombre y grado. Con «Añadir» puedes meter más.")),
            (hasLines, L("DIBUJA LA LÍNEA"), L("Pulsa «Dibujar líneas», debajo de la lista, y marca por dónde va sobre la foto.")),
            (false, L("ENVIAR"), L("Ya está. Revísalo y pulsa Enviar, arriba. Un admin lo revisa antes de publicarlo."))
        ]
        let current = steps.firstIndex { !$0.done } ?? steps.count - 1
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 4) {
                ForEach(steps.indices, id: \.self) { i in
                    Capsule().fill(Cumbre.terra.opacity(i <= current ? 1 : 0.25)).frame(height: 4)
                }
            }
            Text(L("PASO %@ DE %@ · %@", current + 1, steps.count, steps[current].title))
                .font(Cumbre.mono(10, .bold)).tracking(1.2).foregroundStyle(Cumbre.terra)
            Text(steps[current].text).font(.system(size: 13)).foregroundStyle(Cumbre.ink)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 12).padding(.vertical, 8)
        .background(Cumbre.terra.opacity(0.10), in: RoundedRectangle(cornerRadius: 10))
        .padding(.horizontal, 16).padding(.vertical, 4)
        .background(Cumbre.bg)
    }
}

extension EditLinesSheet {
    /// Guía del siguiente paso: solo cuentan las vías NUEVAS de la foto que se ve.
    var guideCard: some View {
        let nuevas = faceBlocks.indices.contains(faceIdx) ? faceBlocks[faceIdx].filter { $0.existingLineId == nil } : []
        let photo = facePicked[faceIdx] != nil || !(currentPhoto ?? "").isEmpty
        return ProposeGuideCard(hasPhoto: photo,
                                hasData: nuevas.contains { !$0.name.isEmpty || $0.grade != nil },
                                hasLines: nuevas.contains { !$0.line.isEmpty })
    }
}
