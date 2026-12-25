import Shared
import SwiftUI

/// Quién la ha hecho, si se quiere poner.
struct SharePerson: Equatable {
    let name: String
    let photo: String?
    let uid: String
}

/// Todo lo que sale en la imagen de una piedra. Sin `line`, la piedra entera; sin `face`, todas sus fotos.
struct StoneCardData {
    let block: Block
    let faces: [StoneFace]
    let school: String
    let sector: String?
    let score: Int?
    let line: StoneLine?
    let face: Int?
    let person: SharePerson?

    private static let maxPhotos = 6

    /// Las fotos que salen: la de la línea, la elegida o todas (hasta seis).
    var shown: [StoneFace] {
        let photos = faces.filter { $0.photo?.nilIfBlank != nil }
        if let line { return photos.filter { f in f.lines.contains { $0.line.id == line.line.id } } }
        if let face { return photos.indices.contains(face) ? [photos[face]] : [] }
        return Array(photos.prefix(Self.maxPhotos))
    }

    var list: [StoneLine] {
        if line != nil { return [] }
        return (face != nil && !shown.isEmpty ? shown : faces).flatMap(\.lines)
    }
}

private let maxLines = 8
private let twoColumns = 4

/// Con mapa: la foto enmarcada sobre el satélite, y el punto donde está.
struct MapStoneCard: View {
    let shot: StoneCardData
    let format: ShareFormat
    @EnvironmentObject private var loads: ShareLoads

    var body: some View {
        if shot.shown.isEmpty { onlyMap } else { framed }
    }

    private var w: CGFloat { ShareFormat.width }

    @ViewBuilder private var onlyMap: some View {
        let h = format.height
        ShareMap(lat: shot.block.lat, lon: shot.block.lon, width: w, height: h, center: CGPoint(x: w / 2, y: h / 2))
        ShareShade(top: 0.75, middle: 0.1, bottom: 0.85)
        SharePin().position(x: w / 2, y: h / 2)
        ShotTitle(shot: shot, format: format).padding(.horizontal, 18).padding(.vertical, 22)
        ShotFoot(shot: shot, format: format)
        ShareMapCredit().shareCorner(.topTrailing, format)
    }

    @ViewBuilder private var framed: some View {
        let story = format == .story
        let h = format.height
        let shown = shot.shown
        let single = shown.count == 1
        let ratio = single ? min(max(shown.first?.photo.flatMap { loads.ratio($0) } ?? 0.75, 0.5), 2) : 1
        let top: CGFloat = story ? (shot.person != nil ? 164 : 128) : (shot.person != nil ? 100 : 62)
        let count = min(shot.list.count, maxLines)
        let rows = count > twoColumns ? (count + 1) / 2 : count
        let listHeight: CGFloat = rows == 0 ? 0 : CGFloat(rows * 24 + 14)
        let below: CGFloat = !story ? 72 : (single && ratio < 1 ? 140 : 170)
        let room = h - top - below - listHeight
        let widest: CGFloat = shot.list.isEmpty && ratio < 1 ? 300 : 324
        let photoWidth = min(widest, room * ratio)
        let photoHeight = single ? photoWidth / ratio : min(room, 300)
        let cardWidth = shot.list.isEmpty ? photoWidth : max(photoWidth, 300)
        let bottom = top + photoHeight + listHeight + 10
        let pin = story ? bottom + max(34, (560 - bottom) / 2) : top + photoHeight / 2

        ShareMap(lat: shot.block.lat, lon: shot.block.lon, width: w, height: h, center: CGPoint(x: w / 2, y: pin))
        ShareShade(top: 0.72, middle: 0.12, bottom: 0.8)
        if story { SharePin().position(x: w / 2, y: pin) }
        ShotTitle(shot: shot, format: format, compact: !story).padding(.horizontal, 18).padding(.top, story ? 22 : 12)
        VStack(spacing: 0) {
            ShotPhotos(shot: shot).frame(width: cardWidth, height: photoHeight).clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            ShotLines(shot: shot, dark: false, max: maxLines)
        }
        .padding(5).frame(width: cardWidth + 10).background(.white, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .offset(x: (w - cardWidth) / 2 - 5, y: top)
        ShotFoot(shot: shot, format: format)
        ShareMapCredit().shareCorner(.topTrailing, format)
    }
}

/// A toda foto: la foto ocupa la imagen entera y el mapa va en un círculo, en el lado que la línea deja libre.
struct PhotoStoneCard: View {
    let shot: StoneCardData
    let format: ShareFormat

    var body: some View {
        if shot.shown.isEmpty { MapStoneCard(shot: shot, format: format) } else { content }
    }

    @ViewBuilder private var content: some View {
        let story = format == .story
        let w = ShareFormat.width, h = format.height
        let whole = shot.line == nil
        let clear: CGFloat = story ? (whole ? 225 : 150) : 120
        if whole {
            ShareMap(lat: shot.block.lat, lon: shot.block.lon, width: w, height: h, center: CGPoint(x: w / 2, y: h - 90))
            Color(hex: 0x141412).opacity(0.65)
            ShotPhotos(shot: shot).frame(width: w, height: h - (story ? clear : 150))
        } else { ShotPhotos(shot: shot, clear: clear).frame(width: w, height: h) }
        ShareShade(top: 0.12, middle: 0, bottom: 0.92)
        if story, let line = shot.line {
            let tip = TopoParse.points(line.line.linePath).min { $0.y < $1.y }
            MapCircle(shot: shot).padding(.horizontal, 16).padding(.vertical, 24).shareCorner((tip?.x ?? 0) > 0.5 ? .topLeading : .topTrailing, format)
        }
        VStack(alignment: .leading, spacing: 0) {
            ShotTitle(shot: shot, format: format)
            ShotLines(shot: shot, dark: true, max: story ? maxLines : 4)
        }
        .padding(.horizontal, 18).padding(.bottom, 68).shareCorner(.bottomLeading, format)
        ShotFoot(shot: shot, format: format)
        if whole { ShareMapCredit().shareCorner(.bottomTrailing, format) }
    }
}

private struct MapCircle: View {
    let shot: StoneCardData
    var body: some View {
        ShareMap(lat: shot.block.lat, lon: shot.block.lon, width: 80, height: 80, center: CGPoint(x: 40, y: 40), zoom: 16)
            .overlay { SharePin(small: true) }.overlay(alignment: .bottom) { ShareMapCredit() }
            .clipShape(Circle()).padding(3).background(.white, in: Circle())
    }
}

/// La de siempre: la foto entera con sus números y salidas sobre ella misma desenfocada.
struct ClassicStoneCard: View {
    let shot: StoneCardData
    let format: ShareFormat

    var body: some View {
        let story = format == .story
        if let photo = shot.shown.first?.photo { BlurredPhoto(url: photo) }
        Color(hex: 0x141412).opacity(0.35)
        VStack(alignment: .leading, spacing: 12) {
            ShotTitle(shot: shot, format: format, withSector: true)
            if shot.shown.isEmpty { Spacer(minLength: 0) } else { ShotPhotos(shot: shot, whole: true).frame(maxWidth: .infinity, maxHeight: .infinity) }
            if story { ShotLines(shot: shot, dark: true, max: maxLines) }
            if story && shot.line != nil { place }
            ShareFooter(title: "Cumbre", detail: shot.line != nil ? L("fl_share_open_link") : "\(shot.school) · \(L("fl_share_open_link"))")
        }
        .padding(.horizontal, 22).padding(.top, story ? 34 : 18).padding(.bottom, 14).shareCorner(.topLeading, format)
    }

    private var place: some View {
        HStack(spacing: 12) {
            ShareMap(lat: shot.block.lat, lon: shot.block.lon, width: 104, height: 82, center: CGPoint(x: 52, y: 41), zoom: 16)
                .overlay { SharePin(small: true) }.overlay(alignment: .bottomTrailing) { ShareMapCredit() }
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous)).padding(2).background(.white, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            VStack(alignment: .leading, spacing: 3) {
                Text(shot.school).font(Cumbre.serif(19, .bold)).lineLimit(2)
                if let sector = shot.sector { Text(L("fl_share_sector", sector)).font(.system(size: 13)).lineLimit(1) }
                if let score = shot.score {
                    Text(L("fl_share_today_score", score)).font(.system(size: 13, weight: .bold)).padding(.horizontal, 9).padding(.vertical, 3)
                        .background(Cumbre.score(score), in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                }
            }
            .foregroundStyle(.white)
        }
    }
}

private struct ShotFoot: View {
    let shot: StoneCardData
    let format: ShareFormat
    var body: some View {
        ShareFooter(title: shot.school, detail: shot.sector.map { L("fl_share_sector", $0) } ?? "Cumbre", score: shot.score)
            .padding(.horizontal, 18).padding(.bottom, 14).shareCorner(.bottomLeading, format)
    }
}

/// El grado y el nombre de la línea (o el de la piedra), y debajo de qué piedra es.
private struct ShotTitle: View {
    let shot: StoneCardData
    let format: ShareFormat
    var compact = false
    var withSector = false

    var body: some View {
        let line = shot.line?.line
        let stone = stoneName(shot.block.name)
        let name = line.map { $0.name.nilIfBlank ?? L("fl_unnamed") } ?? stone
        let size: CGFloat = name.count > 22 ? 25 : name.count > 15 ? 30 : format == .post ? 32 : 38
        let detail = [line == nil ? lineCount(shot.list.count, shot.block.discipline) : stone, startTypeLabel(line?.startType)?.lowercased(), withSector ? shot.sector : nil]
            .compactMap { $0 }.joined(separator: " · ")
        VStack(alignment: .leading, spacing: 3) {
            if let person = shot.person { sender(person).padding(.bottom, 5) }
            HStack(spacing: 10) {
                ShareGrade(grade: line?.grade, size: 19)
                Text(name).font(Cumbre.serif(size, .bold)).lineLimit(2).minimumScaleFactor(0.7).fixedSize(horizontal: false, vertical: true)
            }
            if !compact { Text(detail).font(.system(size: 15)).opacity(0.92).lineLimit(2) }
        }
        .foregroundStyle(.white).frame(maxWidth: .infinity, alignment: .leading)
    }

    private func sender(_ p: SharePerson) -> some View {
        HStack(spacing: 8) {
            ShareFace(name: p.name, photo: p.photo, size: 30).padding(2).background(.white, in: Circle())
            (Text(p.name).bold() + Text(" " + L("fl_share_sent_it"))).font(.system(size: 14)).lineLimit(1)
        }
    }
}

/// La cara de alguien o, si no tiene foto, su inicial.
struct ShareFace: View {
    let name: String
    let photo: String?
    let size: CGFloat
    @EnvironmentObject private var loads: ShareLoads

    var body: some View {
        ZStack {
            Color(hex: 0xEBE7DD)
            Text(name.trimmingCharacters(in: CharacterSet(charactersIn: "@ ")).prefix(1).uppercased()).font(Cumbre.serif(size / 2, .bold)).foregroundStyle(Color(hex: 0xC2410C))
            if let photo = photo?.nilIfBlank {
                let ratio = loads.image(photo, side: 400).map { $0.size.width / max($0.size.height, 1) } ?? 1
                ShareImage(url: photo, side: 400).frame(width: max(size, size * ratio), height: max(size, size / ratio))
            }
        }
        .frame(width: size, height: size).clipShape(Circle())
    }
}

/// Una foto llena el hueco; varias se reparten de dos en dos, y si son impares la última va a lo ancho.
private struct ShotPhotos: View {
    let shot: StoneCardData
    var clear: CGFloat = 0
    var whole = false

    var body: some View {
        let shown = shot.shown
        VStack(spacing: 3) {
            ForEach(Array(stride(from: 0, to: shown.count, by: 2)), id: \.self) { i in
                HStack(spacing: 3) {
                    ForEach(shown[i..<min(i + 2, shown.count)]) { face in
                        ShareTopo(url: face.photo ?? "", lines: face.lines, focus: shot.line?.line.id, clear: clear, whole: whole)
                    }
                }
            }
        }
    }
}

/// Qué líneas tiene la piedra, con el número que llevan en la foto.
private struct ShotLines: View {
    let shot: StoneCardData
    let dark: Bool
    let max: Int

    var body: some View {
        let lines = Array(shot.list.prefix(max))
        let columns = lines.count > twoColumns ? 2 : 1
        let ink = dark ? Color.white : Color(hex: 0x1C1C1A)
        if !lines.isEmpty {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(stride(from: 0, to: lines.count, by: columns)), id: \.self) { i in
                    HStack(spacing: 12) {
                        ForEach(lines[i..<min(i + columns, lines.count)]) { row($0, ink) }
                        if columns == 2 && i + 1 == lines.count { Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                    }
                }
                let more = shot.list.count - lines.count
                if more > 0 { Text(L("fl_share_more_lines", more)).font(.system(size: 12)).foregroundStyle(ink.opacity(0.8)) }
            }
            .padding(.horizontal, 6).padding(.top, 8).padding(.bottom, 2)
        }
    }

    private func row(_ item: StoneLine, _ ink: Color) -> some View {
        HStack(spacing: 6) {
            Text("\(item.number)").font(.system(size: 10, weight: .bold)).foregroundStyle(GradeColor.style(item.line.grade).dark ? Color(hex: 0x1C1C1A) : .white)
                .frame(width: 17, height: 17).background(shareLineColor(item.line.grade), in: Circle())
            Text(item.line.name.nilIfBlank ?? L("fl_unnamed")).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(ink).lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
            ShareGrade(grade: item.line.grade, size: 10)
        }
        .frame(maxWidth: .infinity).frame(height: 24)
    }
}
