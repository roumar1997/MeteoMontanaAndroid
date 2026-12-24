import SwiftUI
import Shared

/// Pestaña «Rocódromos»: su lista por cercanía. Gemelo de `GymsTab.kt`.
struct GymsRows: View {
    @ObservedObject var vm: GymsViewModel
    @ObservedObject var tray: MapTrayState
    let needsLocation: Bool
    let onRequestLocation: () -> Void
    let onOpen: (Int64) -> Void
    let onAddWall: () -> Void

    var body: some View {
        if needsLocation { LocationCard(onRequest: onRequestLocation) }
        if vm.loading && vm.all.isEmpty {
            TraySkeletonCards()
        } else if vm.loadFailed && vm.all.isEmpty {
            MessageCard(title: L("gym_load_error"), action: L("gym_retry")) { Task { await vm.refresh() } }.trayCard()
        } else if vm.items.isEmpty {
            MessageCard(title: L("gym_empty"), action: L("fl_filters_clear"), onAction: vm.clearFilters).trayCard()
        } else {
            ForEach(vm.items.prefix(tray.visibleRows), id: \.gym.id) { item in
                GymCard(item: item, isFavorite: vm.favorites.contains(item.gym.id), onOpen: { onOpen(item.gym.id) }) { vm.toggleFavorite(item.gym.id) }
                    .trayAnchor("\(item.gym.id)").trayCard()
            }
        }
        Button(action: onAddWall) {
            Text(L("gym_add_missing")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
                .padding(.horizontal, 16).padding(.vertical, 13).frame(maxWidth: .infinity).contentShape(Capsule())
        }
        .buttonStyle(.plain).floatingBar().trayCard()
    }
}

/// Tarjeta de un rocódromo: icono del tipo, nombre, ciudad y distancia, etiquetas y estrella.
struct GymCard: View {
    let item: GymListItem
    let isFavorite: Bool
    let onOpen: () -> Void
    let onToggleFavorite: () -> Void

    var body: some View {
        let gym = item.gym
        HStack(alignment: .top, spacing: 0) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    Image(GymTone.glyph(gym.kind)).renderingMode(.template).resizable().scaledToFit()
                        .foregroundStyle(GymTone.colors(gym.kind).text).frame(width: 22, height: 22)
                    Text(gym.name).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                }
                let place = [gym.city, GymPresentation.distanceText(item.distanceKm?.doubleValue) ?? ""].filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
                if !place.isEmpty { MutedText(place.joined(separator: " · "), lines: 2) }
                GymTags(gym: gym, status: gym.openStatusNow(), showKind: false)
            }
            .padding(.top, 6).frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
            .onTapGesture(perform: onOpen).accessibilityAddTraits(.isButton)
            GymFavoriteStar(isFavorite: isFavorite, action: onToggleFavorite)
        }
        .padding(.leading, 12).padding(.trailing, 4).padding(.top, 10).padding(.bottom, 12)
        .floatingCard()
    }
}
