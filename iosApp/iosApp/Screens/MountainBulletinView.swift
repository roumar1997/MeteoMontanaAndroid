import SwiftUI
import Shared

/// Boletín de montaña de AEMET. Solo sale si la escuela cae en uno de los macizos con boletín; si se esperan tormentas, se
/// dice sin abrirlo. Gemelo de `MountainBulletinCard.kt`.
struct MountainBulletinSection: View {
    let lat: Double
    let lon: Double
    /// Fuera de España no hay boletín: ni se pide.
    var country: String?
    @State private var bulletin: MountainBulletin?
    @State private var open = false

    var body: some View {
        // Un contenedor de verdad y no un Group: sin boletín, un Group no tiene hijos y la tarea no arrancaría nunca.
        VStack(spacing: 0) { if let bulletin { card(bulletin) } }
            .task(id: "\(lat),\(lon)") {
                guard SpainOnlyFeatures.shared.showsMountainBulletin(countryCode: country) else { return }
                // Es un añadido: si no llega, la pestaña sigue entera sin él.
                bulletin = try? await AppDependencies.shared.container.getMountainBulletin.invoke(lat: lat, lon: lon, day: 0)
            }
    }

    private func card(_ b: MountainBulletin) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Button { withAnimation(.easeInOut(duration: 0.2)) { open.toggle() } } label: {
                HStack(spacing: 12) {
                    Image(systemName: "mountain.2").font(.system(size: 20)).foregroundStyle(Cumbre.terra)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(L("mb_title")).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
                        Text(b.areaName).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                        if let storms = b.stormWarning {
                            Text(L("mb_storms_expected", storms)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.bad)
                        }
                    }
                    .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: open ? "chevron.up" : "chevron.down").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                }
                .padding(.horizontal, 14).padding(.vertical, 10).frame(minHeight: 60).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityHint(L(open ? "mb_close" : "mb_open"))
            if open { detail(b) }
        }
        .floatingCard()
    }

    private func detail(_ b: MountainBulletin) -> some View {
        let heights = [b.texts["isocero"].map { L("mb_iso", $0) }, b.texts["v1500"].map { L("mb_height", "1500", $0) },
                       b.texts["v3000"].map { L("mb_height", "3000", $0) }].compactMap { $0 }
        return VStack(alignment: .leading, spacing: 10) {
            Rectangle().fill(Cumbre.rule).frame(height: 1)
            part("mb_sky", b.texts["nubosidad"])
            part("mb_rain", b.texts["pcp"])
            part("mb_storms", b.texts["tormentas"])
            part("mb_temps", b.texts["temperatura"])
            part("mb_wind", b.texts["viento"])
            if !heights.isEmpty {
                VStack(alignment: .leading, spacing: 1) { ForEach(heights, id: \.self) { Text($0).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) } }
            }
            if !b.spots.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text(L("mb_spots")).font(.system(size: 13, weight: .semibold))
                    ForEach(b.spots, id: \.nombre) { s in
                        HStack(alignment: .top, spacing: 10) {
                            Text("\(s.nombre) · \(s.altitud)").frame(maxWidth: .infinity, alignment: .leading)
                            Text("\(s.minima)° / \(s.maxima)°").fontWeight(.semibold)
                        }
                        .font(.system(size: 13))
                    }
                }
                .foregroundStyle(Cumbre.ink)
            }
            SheetNote(L("mb_source"))
        }
        .padding(.horizontal, 14).padding(.bottom, 14)
    }

    @ViewBuilder private func part(_ key: String, _ text: String?) -> some View {
        if let text, !text.trimmingCharacters(in: .whitespaces).isEmpty {
            VStack(alignment: .leading, spacing: 1) {
                Text(L(key)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                Text(text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}
