import Shared

/// De datos a puntos del mapa, para las tres pestañas. La nota más alta se pinta encima; el elegido, sobre todos. Gemelo de `SchoolsPins.kt`.
enum SchoolsPins {
    private static let selectedOrder = 1_000

    static func schools(_ schools: [School], score: (String) -> Int?, isWet: (String) -> Bool, selected: String?) -> [MapPin] {
        schools.map { s in
            let value = score(s.id), wet = isWet(s.id), on = s.id == selected
            return MapPin(id: s.id, lat: s.lat, lon: s.lon, image: PinKey.school(value, wet: wet, selected: on),
                          labelled: PinKey.school(value, wet: wet, selected: on, label: s.name), order: on ? selectedOrder : value ?? 0)
        }
    }

    /// Un punto por escuela con cuántas líneas tiene; las que ya no están en el catálogo no tienen sitio.
    static func lines(_ groups: [ExploreGroup], catalog: [String: School], score: (String) -> Int?, selected: String?) -> [MapPin] {
        groups.compactMap { g in
            guard let s = catalog[g.schoolId] else { return nil }
            let value = score(g.schoolId), on = g.schoolId == selected
            return MapPin(id: g.schoolId, lat: s.lat, lon: s.lon, image: PinKey.lines(g.hits.count, score: value, selected: on), order: on ? selectedOrder : value ?? 0)
        }
    }

    static func gyms(_ items: [GymListItem], selected: String?) -> [MapPin] {
        items.map { i in
            let id = "\(i.gym.id)", on = id == selected
            return MapPin(id: id, lat: i.gym.lat, lon: i.gym.lon, image: PinKey.gym(i.gym.kind, selected: on),
                          labelled: PinKey.gym(i.gym.kind, selected: on, label: i.gym.name), order: on ? selectedOrder : 0)
        }
    }
}
