import SwiftUI
import Shared

/// El mando del radar: entero (día, hora, barra y leyenda) o solo la barra con la hora. Gemelo de `RadarPlayer.kt`.
struct RadarPlayer: View {
    @ObservedObject var vm: RadarModel
    @Binding var expanded: Bool

    var body: some View {
        VStack(spacing: 8) {
            if expanded {
                HStack(spacing: 6) {
                    ChoicePill(L("fl_today"), vm.day == .today) { vm.choose(.today) }
                    ChoicePill(L("rt_yesterday"), vm.day == .yesterday) { vm.choose(.yesterday) }
                    Spacer(minLength: 0)
                    moment
                    StageArrow(icon: "chevron.down", label: L("rt_player_less")) { set(false) }
                }
            }
            if vm.frames.isEmpty { nothing } else {
                HStack(spacing: 10) {
                    play
                    Slider(value: Binding(get: { Double(vm.position) }, set: { vm.seek(Int($0.rounded())) }), in: 0...Double(max(vm.last, 1)))
                        .tint(Cumbre.terraFill).disabled(!vm.ready).accessibilityLabel(L("rt_moment")).accessibilityValue(vm.current?.timeLabel ?? "")
                    if !expanded { moment; grow }
                }
            }
            if !expanded && vm.frames.isEmpty { grow }
            if expanded { legend }
        }
        .padding(10).floatingCard()
    }

    private var grow: some View { StageArrow(icon: "chevron.up", label: L("rt_player_more")) { set(true) } }

    private func set(_ on: Bool) { withAnimation(.easeInOut(duration: 0.2)) { expanded = on } }

    /// «14:00 Ahora».
    @ViewBuilder private var moment: some View {
        if let frame = vm.current {
            HStack(spacing: 5) {
                Text(frame.timeLabel).font(Cumbre.serif(21, .bold)).foregroundStyle(Cumbre.ink)
                if vm.upToDate && vm.position == vm.last { Text(L("rt_now")).font(.system(size: 12, weight: .bold)).foregroundStyle(Cumbre.terra) }
            }
            .lineLimit(1).fixedSize()
        }
    }

    private var play: some View {
        Button { vm.toggle() } label: {
            Group {
                // Mientras bajan las imágenes no se puede reproducir: se ve que está en ello.
                if vm.framesLoading { ProgressView().tint(.white) } else { Image(systemName: vm.playing ? "pause.fill" : "play.fill").font(.system(size: 17)).foregroundStyle(.white) }
            }
            .frame(width: 42, height: 42).background(Cumbre.terraFill, in: Circle())
        }
        .buttonStyle(.plain).disabled(!vm.ready || vm.frames.count < 2).accessibilityLabel(L(vm.playing ? "w_pause" : "w_play"))
    }

    private var nothing: some View {
        HStack(spacing: 10) {
            if vm.loading { ProgressView() }
            Text(vm.loading ? L("rt_loading_radar") : (vm.error ?? L(vm.day == .today ? "rt_no_images_today" : "rt_no_images_yesterday")))
                .font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .leading)
            if vm.error != nil { FloatingPill(L("common_retry"), active: true) { vm.retry() } }
        }
        .padding(4)
    }

    private var legend: some View {
        HStack(spacing: 10) {
            ForEach([(0x5C8FD6, "radar_screen_debil"), (0x3D6FBF, "radar_screen_v2_media"), (0x274F98, "radar_screen_v2_fuerte")] as [(UInt32, String)], id: \.1) { item in
                HStack(spacing: 5) {
                    RoundedRectangle(cornerRadius: 2).fill(Color(uiColor: UIColor(rgb: item.0))).frame(width: 8, height: 8)
                    Text(L(item.1))
                }
            }
            Spacer(minLength: 0)
            Text(L("radar_screen_v2_aemet"))
        }
        .font(.system(size: 12)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.7).padding(.horizontal, 4)
    }
}
