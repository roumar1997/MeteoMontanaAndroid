import SwiftUI
import Shared
import CoreLocation

// El mapa de una propuesta: marcadores, encuadre, mapa pequeño y a pantalla completa.

func adminTypeLabel(_ t: String) -> String {
    switch t.uppercased() {
    case "PARKING": return "Parking"
    case "BOULDER": return "Piedra"
    case "SECTOR": return "Sector"
    case "POSITION_CORRECTION": return "Cambio de sitio"
    case "ASSIGN_SECTOR": return "Cambio de sector"
    case "BLOCK_NAME_CORRECTION": return "Cambio de nombre"
    default: return "Propuesta"
    }
}

/// Color por tipo de bloque (parking azul, zona verde, piedra terra).
func blockTypeColor(_ t: String) -> UIColor {
    switch t.uppercased() {
    case "PARKING": return UIColor(red: 0.20, green: 0.45, blue: 0.85, alpha: 1)
    case "ZONE":    return UIColor(red: 0.29, green: 0.49, blue: 0.35, alpha: 1)
    default:        return UIColor(red: 0.78, green: 0.40, blue: 0.13, alpha: 1)
    }
}
func markerKindFor(_ t: String) -> MarkerKind {
    switch t.uppercased() { case "PARKING": return .parking; case "ZONE": return .zone; default: return .block }
}

/// Bloques existentes de la escuela como CONTEXTO (atenuados), para que el admin
/// vea dónde cae la propuesta y si pisa algo. Excluye la piedra/sector implicados
/// (van resaltados en `contributionMarkers`).
func contextMarkers(_ c: Contribution, blocks: [Block]) -> [CumbreMarker] {
    blocks.filter { $0.id != c.targetBlockId && $0.id != c.sectorBlockId }.map { b in
        CumbreMarker(id: "ctx-\(b.id)",
            coordinate: CLLocationCoordinate2D(latitude: b.lat, longitude: b.lon),
            title: b.name.isEmpty ? b.type : b.name, kind: markerKindFor(b.type),
            color: blockTypeColor(b.type).withAlphaComponent(0.5), name: b.name)
    }
}

/// Marcadores RESALTADOS de la propuesta (lo que cambia):
/// CORREGIR = ✕ viejo gris + ★ nuevo ámbar; ASIGNAR SECTOR = piedra ★ ámbar +
/// sector viejo ✕ gris + sector nuevo ★ verde; resto = ★ ámbar en la propuesta.
func contributionMarkers(_ c: Contribution, blocks: [Block] = []) -> [CumbreMarker] {
    let amber = UIColor(hex: 0xF59E0B)
    let gray = UIColor(white: 0.55, alpha: 1)
    let green = UIColor(red: 0.20, green: 0.55, blue: 0.30, alpha: 1)
    switch c.type.uppercased() {
    case "POSITION_CORRECTION":
        var ms = [CumbreMarker(id: "old", coordinate: CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon),
                               title: "Actual", kind: .block, color: gray, name: "✕")]
        if let la = c.proposedLat?.doubleValue, let lo = c.proposedLon?.doubleValue {
            ms.append(CumbreMarker(id: "new", coordinate: CLLocationCoordinate2D(latitude: la, longitude: lo),
                                   title: "Nueva", kind: .block, color: amber, name: "★"))
        }
        return ms
    case "ASSIGN_SECTOR":
        let stone = blocks.first { $0.id == c.targetBlockId }
        let stoneCoord = stone.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
            ?? CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon)
        var ms = [CumbreMarker(id: "stone", coordinate: stoneCoord, title: "Piedra", kind: .block,
                               color: amber, name: stone.flatMap { $0.name.isEmpty ? nil : $0.name } ?? "Piedra")]
        if let oldId = stone?.sectorBlockId, let oldSec = blocks.first(where: { $0.id == oldId }) {
            ms.append(CumbreMarker(id: "oldsec",
                coordinate: CLLocationCoordinate2D(latitude: oldSec.lat, longitude: oldSec.lon),
                title: "Sector actual", kind: .zone, color: gray, name: "✕ \(oldSec.name)"))
        }
        if let newSec = blocks.first(where: { $0.id == c.sectorBlockId }) {
            ms.append(CumbreMarker(id: "newsec",
                coordinate: CLLocationCoordinate2D(latitude: newSec.lat, longitude: newSec.lon),
                title: "Sector nuevo", kind: .zone, color: green, name: "★ \(newSec.name)"))
        }
        return ms
    default:
        return [CumbreMarker(id: "p", coordinate: CLLocationCoordinate2D(latitude: c.lat, longitude: c.lon),
                             title: c.name ?? adminTypeLabel(c.type), kind: markerKindFor(c.type),
                             color: amber, name: c.name.flatMap { $0.isEmpty ? nil : $0 } ?? "★")]
    }
}

/// Coordenadas para encuadrar el mapa de una propuesta: si es MURO, incluye el
/// TRAZADO (a zoom fijo un muro de metros queda sub-píxel bajo el marcador y
/// parece "solo el punto"). Espejo del fix de ContributionCard.kt (Android).
/// Vacío si hay menos de 2 puntos (MapLibreView solo encuadra con ≥2).
func contributionFitCoords(_ c: Contribution, _ proposed: [CumbreMarker]) -> [CLLocationCoordinate2D] {
    let wall = (c.geometry ?? "").uppercased() == "LINE" ? parseWallPath(c.path) : []
    let all = wall + proposed.map { $0.coordinate }
    return all.count >= 2 ? all : []
}

/// Polilíneas de una propuesta: el TRAZADO del muro (LINE) o un cambio de sector.
func contributionPolylines(_ c: Contribution, blocks: [Block]) -> [CumbrePolyline] {
    // Muro (geometry LINE): trazado viejo (gris, si corrige) + nuevo (terra). Antes
    // NO se dibujaba en la revisión de admin en iOS — solo se veía el punto.
    if (c.geometry ?? "").uppercased() == "LINE" {
        var wallLines: [CumbrePolyline] = []
        if let tb = c.targetBlockId.flatMap({ id in blocks.first(where: { $0.id == id }) }) {
            let old = parseWallPath(tb.path)
            if old.count >= 2 {
                wallLines.append(CumbrePolyline(id: "wallOld", coordinates: old,
                    color: UIColor(white: 0.54, alpha: 1), width: 5, alpha: 0.6))
            }
        }
        let new = parseWallPath(c.path)
        if new.count >= 2 {
            wallLines.append(CumbrePolyline(id: "wallNew", coordinates: new,
                color: UIColor(Cumbre.terra), width: 5, alpha: 1))
        }
        return wallLines
    }
    guard c.type.uppercased() == "ASSIGN_SECTOR",
          let stone = blocks.first(where: { $0.id == c.targetBlockId }) else { return [] }
    let stoneCoord = CLLocationCoordinate2D(latitude: stone.lat, longitude: stone.lon)
    var lines: [CumbrePolyline] = []
    if let oldId = stone.sectorBlockId, let oldSec = blocks.first(where: { $0.id == oldId }) {
        lines.append(CumbrePolyline(id: "old",
            coordinates: [stoneCoord, CLLocationCoordinate2D(latitude: oldSec.lat, longitude: oldSec.lon)],
            color: UIColor(white: 0.55, alpha: 1), width: 3, alpha: 0.9))
    }
    if let newSec = blocks.first(where: { $0.id == c.sectorBlockId }) {
        lines.append(CumbrePolyline(id: "new",
            coordinates: [stoneCoord, CLLocationCoordinate2D(latitude: newSec.lat, longitude: newSec.lon)],
            color: UIColor(red: 0.20, green: 0.55, blue: 0.30, alpha: 1), width: 4, alpha: 1))
    }
    return lines
}

/// Mapa pequeño de una propuesta: lo que ya hay y lo que cambia. No se mueve; tocarlo abre el grande. El tamaño lo pone quien lo usa.
struct ContributionMiniMap: View {
    let contribution: Contribution
    let blocks: [Block]
    @State private var style: MapStyleKind = .satellite
    private var proposed: [CumbreMarker] { contributionMarkers(contribution, blocks: blocks) }
    var body: some View {
        MapLibreView(
            center: CLLocationCoordinate2D(latitude: contribution.lat, longitude: contribution.lon),
            zoom: 16, markers: contextMarkers(contribution, blocks: blocks) + proposed, style: style,
            fitToCoordinatesOnLoad: contributionFitCoords(contribution, proposed),
            polylines: contributionPolylines(contribution, blocks: blocks))
        .allowsHitTesting(false)
    }
}

/// Mapa a pantalla completa de una propuesta (espejo de FullScreenMapDialog).
/// Carga los bloques de la escuela: pinta los existentes de CONTEXTO (atenuados)
/// y resalta lo que cambia (✕ viejo / ★ nuevo, o piedra + sector viejo/nuevo).
struct ContributionMapSheet: View {
    let contribution: Contribution
    @State private var style: MapStyleKind = .satellite
    @State private var blocks: [Block] = []
    @State private var loaded = false

    private var proposed: [CumbreMarker] { contributionMarkers(contribution, blocks: blocks) }

    var body: some View {
        NavigationStack {
            ZStack(alignment: .topLeading) {
                if loaded {
                    MapLibreView(
                        center: CLLocationCoordinate2D(latitude: contribution.lat, longitude: contribution.lon),
                        zoom: 16, markers: contextMarkers(contribution, blocks: blocks) + proposed, style: style,
                        // Encuadra lo clave de la propuesta (✕/★, piedra+sectores, o el
                        // TRAZADO del muro) para que todo entre en pantalla.
                        fitToCoordinatesOnLoad: contributionFitCoords(contribution, proposed),
                        polylines: contributionPolylines(contribution, blocks: blocks))
                    MapStyleChips(selection: $style)
                } else {
                    ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .ignoresSafeArea(edges: .bottom)
            .adminPage(adminTypeLabel(contribution.type))
        }
        .task {
            // Sin lo que ya hay alrededor se ve igual la propuesta, pero se avisa de que falta.
            blocks = await reporting(L("error_unknown")) { try await AppDependencies.shared.container.getBlocks.invoke(schoolId: contribution.schoolId) } ?? []
            loaded = true
        }
    }
}
