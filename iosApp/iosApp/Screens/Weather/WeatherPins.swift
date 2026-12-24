import UIKit
import Shared

/// De los datos de Tiempo y Radar a los puntos de su mapa. Gemelo de `WeatherPins.kt`.
enum WeatherPins {
    private static let stone = "stone", sep = "\u{2}", overStones = 2_000

    /// Las escuelas con su nota y, si hay una elegida, lo que tiene: de cerca sus piedras ocupan el sitio de su nota.
    static func weather(_ onMap: ScoredSchools, stones: [Block], selected: String?) -> [MapPin] {
        var pins = SchoolsPins.schools(onMap.schools, score: { onMap.scoreOf($0) }, isWet: { onMap.isWet(id: $0) }, selected: selected)
        if !stones.isEmpty, let i = pins.firstIndex(where: { $0.id == selected }) { pins[i].close = "" }
        return pins + stones.map(pin)
    }

    /// En el radar, de lejos basta un punto de color: 190 notas taparían la lluvia.
    static func radar(_ onMap: ScoredSchools) -> [MapPin] {
        onMap.schools.map { s in
            let score = onMap.scoreOf(s.id), wet = onMap.isWet(id: s.id)
            return MapPin(id: s.id, lat: s.lat, lon: s.lon, image: PinKey.dot(score, wet: wet), labelled: PinKey.school(score, wet: wet, selected: false, label: s.name), order: score ?? 0)
        }
    }

    private static func pin(_ b: Block) -> MapPin {
        let type = b.type.uppercased()
        let place = type == "PARKING" || type == "ZONE"
        let key = place ? type : [stone, b.discipline ?? "", b.name].joined(separator: sep)
        return MapPin(id: stone + sep + b.id, lat: b.lat, lon: b.lon, image: "", labelled: "", close: key, order: place ? overStones : 0)
    }

    /// El id de la piedra si el punto tocado es de una; nil si es una escuela.
    static func stoneId(_ pin: String) -> String? { pin.hasPrefix(stone + sep) ? String(pin.dropFirst(stone.count + sep.count)) : nil }

    static func paint(_ key: String) -> UIImage? {
        if key == "PARKING" || key == "ZONE" { return MarkerRenderer.image(for: marker(kind: markerKindFor(key), name: "", type: key)) }
        guard key.hasPrefix(stone + sep) else { return PinImages.paint(key) }
        let p = key.components(separatedBy: sep)
        return MarkerRenderer.image(for: marker(kind: .block, name: p.count > 2 ? p[2] : "", type: "BLOCK", discipline: p[1].isEmpty ? nil : p[1]))
    }

    private static func marker(kind: MarkerKind, name: String, type: String, discipline: String? = nil) -> CumbreMarker {
        CumbreMarker(id: name, coordinate: .init(), title: name, kind: kind, color: blockTypeColor(type), name: name, discipline: discipline)
    }
}
