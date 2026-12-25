import Foundation
import Shared

// Lo que se lee en una publicación. Lo usan el Feed, la ficha de una publicación y la imagen de compartir.

private let feedTimeFormatter: DateFormatter = {
    let df = DateFormatter()
    df.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
    df.locale = Locale(identifier: "en_US_POSIX")
    // La hora del servidor es UTC (interpretarla como local sumaba 2 h en España).
    df.timeZone = TimeZone(identifier: "UTC")
    return df
}()

/// «hace 2 h» a partir de un «yyyy-MM-ddTHH:mm:ss» del servidor.
func feedRelativeTime(_ createdAt: String) -> String {
    feedTimeFormatter.date(from: String(createdAt.prefix(19))).map { feedRelativeTime($0) } ?? ""
}

func feedRelativeTime(_ date: Date) -> String {
    let minutes = max(Int(Date().timeIntervalSince(date) / 60), 0)
    if minutes < 1 { return L("feed_time_now") }
    if minutes < 60 { return L("feed_time_min", minutes) }
    if minutes < 60 * 24 { return L("feed_time_hours", minutes / 60) }
    return LP("feed_time_days", minutes / (60 * 24))
}

extension FeedPost {
    var isRoute: Bool { discipline?.uppercased() == "ROUTE" }

    /// El rótulo de encima: encadene, proyecto conseguido, piedra nueva…
    var kindLabel: String {
        switch kind {
        case "PROJECT_DONE": return L("fd_kind_project")
        case "NEW_BLOCK": return L("fd_kind_stone")
        case "NEW_LINE": return L(isRoute ? "fd_kind_route" : "fd_kind_boulder")
        default: return L("fd_kind_ascent")
        }
    }

    /// «El mundo al revés» o, si va de la piedra entera, «Piedra 6».
    var title: String {
        if lineId == nil && lineName == nil { return stoneName(blockName ?? "") }
        guard let name = lineName, !name.trimmingCharacters(in: .whitespaces).isEmpty else { return L("fl_unnamed") }
        return name
    }

    /// Escuela · sector · cómo empieza · cómo se hizo; en una piedra nueva, su roca.
    var place: String {
        let rock = rockType.flatMap { $0.isEmpty || isAscent ? nil : rockLabel($0) }
        return [schoolName, sectorName?.trimmingCharacters(in: .whitespaces), startTypeLabel(startType)?.lowercased(), isAscent ? how : nil, rock]
            .compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")
    }

    private var how: String? {
        if onsight { return L("fd_onsight") }
        if flash || Attempts.shared.isFlash(n: attempts) { return L("fd_flash") }
        guard let attempts, Attempts.shared.showsCount(n: attempts) else { return nil }
        return LP("fl_attempts", attempts.intValue)
    }

    /// La publicación con el nombre de quien la firma, o «Alguien de Cumbre».
    var authorName: String { author.shownName ?? L("fd_someone") }

    /// Las líneas que se dibujan en su foto: todas las de la cara en una piedra o una vía nueva; en un encadene, solo la suya.
    var drawnLines: [TopoVia] {
        let all = (blockLines ?? []).enumerated().compactMap { i, l in Self.via(i, l.grade, l.startType, l.linePath) }
        return all.isEmpty ? [Self.via(0, grade, startType, linePath)].compactMap { $0 } : all
    }

    private static func via(_ index: Int, _ grade: String?, _ start: String?, _ path: String?) -> TopoVia? {
        let points = TopoParse.points(path)
        return points.isEmpty ? nil : TopoVia(number: index + 1, grade: grade, startType: start, points: points)
    }
}

// Los modelos de Kotlin ya traen `id`.
extension FeedPost: Identifiable {}
extension FeedComment: Identifiable {}
