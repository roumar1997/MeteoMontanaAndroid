import Shared
import SwiftUI
import UIKit

/// El sector en grande, la escuela y la roca debajo, el mapa y cómo llegar.
struct StonePlaceRow: View {
    let block: Block
    let school: String?
    let sector: String?
    let rock: String?
    let onSchool: () -> Void
    let onShowOnMap: (() -> Void)?

    var body: some View {
        // El sector es lo que hace falta para llegar: va grande. Sin él, manda la escuela.
        let rest = [sector != nil ? school : nil, rock.map(rockLabel)].compactMap { $0 }.filter { !$0.isEmpty }
        HStack(spacing: 0) {
            Button(action: onSchool) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(sector ?? school ?? "").font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
                    if !rest.isEmpty { Text(rest.joined(separator: " · ")).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2) }
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 6).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if let onShowOnMap { FloatingHeaderIcon(icon: "map", label: L("fl_see_on_map"), action: onShowOnMap).frame(width: 44) }
            FloatingHeaderIcon(icon: "arrow.triangle.turn.up.right.diamond", label: L("fl_menu_directions")) { openDirections(lat: block.lat, lon: block.lon) }.frame(width: 44)
        }
        .padding(.leading, 4)
    }
}

/// La descripción de la piedra, sus propios vídeos (si los tiene o no hay líneas que los lleven) y las coordenadas para copiar.
struct StoneAbout: View {
    let block: Block
    let videos: Int
    let onVideos: () -> Void

    var body: some View {
        // Punto decimal siempre: con coma no se pueden pegar en un mapa. Cinco decimales son un metro.
        let coordinates = String(format: "%.5f, %.5f", locale: Locale(identifier: "en_US_POSIX"), block.lat, block.lon)
        VStack(alignment: .leading, spacing: 0) {
            if let text = block.descriptionText, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Text(text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true).padding(.vertical, 10)
                Rectangle().fill(Cumbre.rule).frame(height: 1)
            }
            if videos > 0 || block.lines.isEmpty {
                SheetAction(icon: "play.circle", label: L("fl_stone_videos"), detail: videos > 0 ? "\(videos)" : nil, tint: Cumbre.ink2, action: onVideos)
            }
            Button {
                UIPasteboard.general.string = coordinates
                ErrorPresenter.shared.show(L("fl_copied"), error: false)
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: "mappin").font(.system(size: 18)).foregroundStyle(Cumbre.ink2).frame(width: 24)
                    Text(coordinates).font(Cumbre.mono(13)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: "doc.on.doc").font(.system(size: 15)).foregroundStyle(Cumbre.ink2)
                }
                .frame(minHeight: 46).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityHint(L("fl_copy"))
        }
        .padding(.horizontal, 14).padding(.vertical, 4).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }
}

/// La orientación de la piedra entera y, si tiene varias fotos, la de cada una; debajo, el sol de hoy.
struct StoneAspectCard: View {
    let photos: Int
    @ObservedObject var votes: CommunityVoteStore
    let onVote: (Int?) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            row(L("fl_whole_stone"), nil)
            if photos > 1 {
                ForEach(0..<photos, id: \.self) { i in
                    Rectangle().fill(Cumbre.rule).frame(height: 1)
                    row(L("fl_photo_number", i + 1), i)
                }
            }
            if let sun = votes.sunByPhoto[-1], !sun.hours.isEmpty { SunStripView(sun: sun).padding(.top, 6).padding(.bottom, 10) }
        }
        .padding(.horizontal, 14).padding(.vertical, 6).floatingCard()
    }

    private func row(_ what: String, _ photo: Int?) -> some View {
        let summary = votes.summaryFor(photo)
        let count = summary?.votes.values.reduce(0) { $0 + $1.intValue } ?? 0
        return Button { onVote(photo) } label: {
            HStack(spacing: 12) {
                Image(systemName: "safari").font(.system(size: 18)).foregroundStyle(Cumbre.ink2).frame(width: 24)
                VStack(alignment: .leading, spacing: 1) {
                    Text(summary?.consensus.map { L("fl_looks_to", aspectLabel($0)) } ?? L("fl_looks_unknown")).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    Text([what, count > 0 ? LP("fl_votes", count) : nil].compactMap { $0 }.joined(separator: " · ")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                Text(L("fl_vote_verb")).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.terra)
            }
            .padding(.vertical, 6).frame(minHeight: 46).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
