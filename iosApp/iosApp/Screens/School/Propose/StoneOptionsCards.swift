import Shared
import SwiftUI

/// Bloque o vía y, al crearla, en qué sector está.
struct StoneKindCard: View {
    @ObservedObject var editor: StoneEditor
    let sectors: [Block]

    var body: some View {
        PageCard(L("pr_kind")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("pr_style_boulder"), editor.discipline == "BOULDER") { editor.discipline = "BOULDER" }
                ChoicePill(L("pr_style_route"), editor.discipline == "ROUTE") { editor.discipline = "ROUTE" }
            }
        }
        if !sectors.isEmpty {
            PageCard(L("pr_which_sector")) {
                FlowLayoutView(spacing: 6) {
                    ChoicePill(L("pr_no_sector"), editor.sectorId == nil) { editor.pick(sector: nil) }
                    ForEach(sectors, id: \.id) { s in ChoicePill(s.placeName, editor.sectorId == s.id) { editor.pick(sector: s.id) } }
                }
                if editor.sectorGuessed { SheetNote(L("pr_sector_guessed")) }
            }
        }
    }
}

/// Piedra suelta o muro: el muro se dibuja como una línea en el mapa y sus líneas se numeran en un sentido.
struct StoneShapeCard: View {
    @ObservedObject var editor: StoneEditor
    let onTrace: () -> Void

    var body: some View {
        PageCard(L("pr_shape")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("pr_shape_stone"), !editor.isWall) { editor.geometry = "POINT" }
                ChoicePill(L("pr_shape_wall"), editor.isWall) { editor.geometry = "LINE" }
            }
            if editor.isWall {
                SheetNote(L("pr_wall_note"))
                FlowLayoutView(spacing: 6) {
                    ChoicePill(L("pr_ltr"), !editor.descending) { editor.direction = "LTR" }
                    ChoicePill(L("pr_rtl"), editor.descending) { editor.direction = "RTL" }
                }
                let points = editor.wallPoints
                if points >= 2 {
                    Text(editor.wall.isEmpty ? L("pr_wall_kept") : LP("pr_points", points)).font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                }
                WideButton(L(points >= 2 ? "pr_retrace" : "pr_trace"), look: .soft, action: onTrace)
            } else {
                SheetNote(L("pr_shape_note"))
            }
        }
    }
}

/// Hacia dónde mira la piedra y, si tiene varias fotos, la de la foto elegida. La brújula ayuda; lo elige la persona.
struct StoneAspectPicker: View {
    @ObservedObject var editor: StoneEditor
    @StateObject private var compass = HeadingProvider(stepDegrees: 2)

    var body: some View {
        PageCard(L("pr_aspect")) {
            if let heading = compass.heading {
                HStack(spacing: 12) {
                    CompassDial(headingDegrees: Double(heading)).frame(width: 60, height: 60)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("pr_looking_at", aspectLabel(Aspect.shared.fromDegrees(degrees: Float(heading))), Aspect.shared.degreesLabel(degrees: Float(heading))))
                            .font(.system(size: 14)).foregroundStyle(Cumbre.ink)
                        SheetNote(L("pr_looking_hint"))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            pills(editor.orientation) { editor.orientation = $0 }
            if editor.faces.count > 1 {
                SheetNote(L("pr_aspect_photo", editor.face + 1))
                pills(editor.faces[editor.face].orientation) { editor.faces[editor.face].orientation = $0 }
            }
        }
        // El sensor gasta batería: solo mientras se ve.
        .onAppear { compass.start() }
        .onDisappear { compass.stop() }
    }

    private func pills(_ selected: String?, onPick: @escaping (String?) -> Void) -> some View {
        FlowLayoutView(spacing: 6) {
            ForEach(Aspect.shared.ALL, id: \.self) { a in ChoicePill(aspectLabel(a), a == selected) { onPick(a == selected ? nil : a) } }
        }
    }
}
