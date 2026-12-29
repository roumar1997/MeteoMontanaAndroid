import CoreLocation
import Shared
import SwiftUI

/// Dónde cae una escuela propuesta: los pueblos, las escuelas que ya hay alrededor y si puede ser una de ellas.
struct AdminNewSchoolPlace: View {
    let proposal: AdminProposal
    @ObservedObject private var catalog = AdminSchools.shared.loader
    @State private var big = false

    var body: some View {
        let others = known, at = proposal.place
        let near = SchoolNeighbours.shared.around(name: proposal.name, lat: at.latitude, lon: at.longitude, schools: others, limit: 4)
        VStack(alignment: .leading, spacing: 10) {
            AdminSchoolMap(proposal: proposal, others: others, near: near)
                .aspectRatio(1.1, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
                .overlay(alignment: .bottomTrailing) {
                    Button { big = true } label: { AdminZoomIcon().contentShape(Rectangle()) }.buttonStyle(.plain).accessibilityLabel("Ver el mapa grande")
                }
            AdminHeading("Escuelas cerca")
            // Sin el catálogo no se sabe si está repetida: se dice, en vez de parecer que no hay ninguna.
            AdminLoaded(catalog, rows: 3) { _ in rows(near) }
        }
        // Siempre de nuevo: se puede acabar de aprobar la de al lado.
        .task { await AdminSchools.shared.load(force: true) }
        .fullScreenCover(isPresented: $big) { AdminSchoolMapPage(proposal: proposal, others: others, near: near) }
    }

    /// Una vez aprobada, ella misma ya está en el catálogo.
    private var known: [School] {
        let all = catalog.value ?? [], at = proposal.place
        guard !proposal.pending else { return all }
        return all.filter { $0.name != proposal.name || Geo.shared.haversineKm(lat1: at.latitude, lon1: at.longitude, lat2: $0.lat, lon2: $0.lon) > 0.1 }
    }

    @ViewBuilder private func rows(_ list: [SchoolNeighbour]) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(list.enumerated()), id: \.element.school.id) { i, n in
                if i > 0 { RowRule() }
                NavigationLink { SchoolDetailLoaderView(schoolId: n.school.id) } label: {
                    HStack(spacing: 10) {
                        TwoLines(n.school.name, adminJoin("a \(n.distance(lang: LanguageManager.shared.effectiveCode))", n.school.location))
                        if n.repeated { AdminTag("¿Repetida?", .warn) }
                        AdminChevron()
                    }
                    .frame(minHeight: 52).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
    }
}

/// La escuela propuesta con el mismo punto que tendrá en Escuelas, entre las que ya hay.
private struct AdminSchoolMap: View {
    let proposal: AdminProposal
    let others: [School]
    let near: [SchoolNeighbour]
    @StateObject private var map = PinMapState()
    var controls = false

    var body: some View {
        let at = proposal.place
        PinMap(pins: pins, paint: PinImages.paint, state: map, frame: SchoolNeighbours.shared.frame(lat: at.latitude, lon: at.longitude, near: near),
               frameKey: "\(at.latitude),\(at.longitude),\(others.count)", names: true, onSelect: { _ in })
            .overlay(alignment: .topTrailing) {
                if controls {
                    FloatingMapControls(controls: [
                        MapControl(icon: "square.3.layers.3d", label: L("fl_map_layers")) { map.satellite.toggle() },
                        MapControl(icon: "viewfinder", label: "Volver a la propuesta") { map.home() }
                    ]).padding(10)
                }
            }
    }

    private var pins: [MapPin] {
        let at = proposal.place
        return others.map { s in
            MapPin(id: s.id, lat: s.lat, lon: s.lon, image: PinKey.dot(nil, wet: false), labelled: PinKey.school(nil, wet: false, selected: false, label: s.name))
        } + [MapPin(id: "new", lat: at.latitude, lon: at.longitude, image: PinKey.proposed(label: nil),
                    labelled: PinKey.proposed(label: proposal.name), order: 1)]
    }
}

private struct AdminSchoolMapPage: View {
    let proposal: AdminProposal
    let others: [School]
    let near: [SchoolNeighbour]
    var body: some View {
        NavigationStack {
            AdminSchoolMap(proposal: proposal, others: others, near: near, controls: true).ignoresSafeArea(edges: .bottom).adminPage(proposal.name)
        }
    }
}
