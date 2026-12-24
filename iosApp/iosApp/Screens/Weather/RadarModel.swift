import SwiftUI
import Shared

/// Día que enseña el radar.
enum RadarDay { case today, yesterday }

/// Una imagen del radar: cuándo se tomó (hora de España, «2026-07-03T18:40») y, en cuanto se descarga, su dibujo.
struct RadarFrameUi: Identifiable {
    let ts: String
    let capturedAt: String
    var image: UIImage?
    var id: String { ts }
    var timeLabel: String { RadarFilm.shared.timeLabel(capturedAt: capturedAt) }
}

/// El radar de lluvia de AEMET: las imágenes de un día y las escuelas para situarse. Cada día se recuerda aparte, cambiar de día
/// anula lo que se estuviera bajando y, al volver a la pestaña, se piden las imágenes nuevas. Gemelo de `RadarViewModel.kt`.
@MainActor
final class RadarModel: ObservableObject {
    @Published private(set) var day = RadarDay.today
    /// Se está pidiendo la lista de imágenes y no hay nada que enseñar todavía.
    @Published private(set) var loading = true
    /// Quedan imágenes por bajar: la película espera a tenerlas todas para no dar saltos.
    @Published private(set) var framesLoading = false
    @Published private(set) var error: String?
    @Published private(set) var bounds: RadarOverlayBounds?
    /// En orden; el tamaño no cambia mientras se descargan.
    @Published private(set) var frames: [RadarFrameUi] = []
    /// La última imagen es de hace nada.
    @Published private(set) var upToDate = false
    @Published private(set) var onMap = ScoredSchools(schools: [], scores: [:])

    /// Por dónde va la película. Sin tocar nada (nil) se queda en la última imagen, aunque lleguen nuevas.
    @Published private var chosen: Int?
    @Published private(set) var playing = false

    var ready: Bool { !framesLoading && !frames.isEmpty }
    var last: Int { max(0, frames.count - 1) }
    var position: Int { min(max(chosen ?? last, 0), last) }
    var current: RadarFrameUi? { frames.indices.contains(position) ? frames[position] : nil }

    private static let downloads = 4, freshFor: TimeInterval = 300, frameTime: UInt64 = 420_000_000
    /// Lo ya bajado de cada fecha, para ir y volver entre hoy y ayer sin esperar.
    private var seen: [String: [RadarFrameUi]] = [:]
    private var loadedAt: (date: String, at: Date)?
    private var task: Task<Void, Never>?
    private var schoolsTask: Task<Void, Never>?
    private var film: Task<Void, Never>?

    /// Al mirar el radar: si hace poco que se bajó, no se repite.
    func refresh() {
        schoolsTask?.cancel()
        schoolsTask = Task { [weak self] in
            await ScoredSchoolsSource.load { fresh in
                guard let self else { return }
                self.onMap = fresh.keepingScores(of: self.onMap)
            }
        }
        let fresh = loadedAt.map { $0.date == Self.date(day) && Date().timeIntervalSince($0.at) < Self.freshFor } ?? false
        if !fresh && !busy { load(day) }
    }

    func choose(_ next: RadarDay) {
        guard next != day else { return }
        stop()
        chosen = nil
        load(next)
    }

    func retry() { load(day) }

    // MARK: La película

    func toggle() {
        if playing { stop(); return }
        guard ready, frames.count > 1 else { return }
        if position == last { chosen = 0 }
        playing = true
        film = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: Self.frameTime)
                guard let self, !Task.isCancelled else { return }
                guard self.ready else { continue }
                let next = self.position + 1
                if next >= self.last { self.stop(); self.chosen = nil } else { self.chosen = next }
            }
        }
    }

    func seek(_ to: Int) {
        stop()
        chosen = to < last ? to : nil
    }

    func stop() {
        film?.cancel()
        film = nil
        if playing { playing = false }
    }

    // MARK: Las imágenes

    private var busy = false

    private func load(_ next: RadarDay) {
        task?.cancel()
        let date = Self.date(next)
        let known = seen[date] ?? []
        day = next
        frames = known
        loading = known.isEmpty
        framesLoading = false
        error = nil
        upToDate = next == .today && isNow(known)
        busy = true
        task = Task { [weak self] in await self?.bring(date, known: known) }
    }

    private func bring(_ date: String, known: [RadarFrameUi]) async {
        do {
            let film = try await AppDependencies.shared.container.radarApi.getFrames(lat: nil, lon: nil, hours: 2, date: date)
            guard !Task.isCancelled else { return }
            let count = film.frames.count
            let have = Dictionary(known.map { ($0.ts, $0.image) }, uniquingKeysWith: { a, _ in a })
            let wanted = film.frames.enumerated().filter { RadarFilm.shared.keeps(i: Int32($0.offset), size: Int32(count)) }
                .map { RadarFrameUi(ts: $0.element.ts, capturedAt: $0.element.capturedAt, image: have[$0.element.ts] ?? nil) }
            bounds = RadarOverlayBounds(north: film.bounds.north, south: film.bounds.south, west: film.bounds.west, east: film.bounds.east)
            frames = wanted
            loading = false
            framesLoading = wanted.contains { $0.image == nil }
            upToDate = day == .today && isNow(wanted)
            await download(film.radar)
            guard !Task.isCancelled else { return }
            // Las que no han llegado se quitan: la barra solo recorre lo que se puede ver.
            let complete = frames.filter { $0.image != nil }
            seen = seen.filter { $0.key == Self.date(.today) || $0.key == Self.date(.yesterday) }
            seen[date] = complete
            loadedAt = (date, Date())
            frames = complete
            framesLoading = false
            upToDate = day == .today && isNow(complete)
            error = !wanted.isEmpty && complete.isEmpty ? L("rt_radar_failed") : nil
            RadarFrameStore.prune()
        } catch {
            guard !Task.isCancelled else { return }
            loading = false
            framesLoading = false
            self.error = known.isEmpty ? L("rt_radar_failed") : nil
        }
        busy = false
    }

    /// De la más nueva a la más vieja, que lo primero que se mira es ahora. Se enseñan por tandas: de una en una daba tirones.
    private func download(_ radar: String) async {
        var missing = frames.filter { $0.image == nil }.map(\.ts)
        var arrived: [String: UIImage] = [:]
        var painted = Date()
        await withTaskGroup(of: (String, UIImage?).self) { group in
            func next() {
                guard let ts = missing.popLast() else { return }
                group.addTask { (ts, await RadarFrameStore.load(radar: radar, ts: ts)) }
            }
            for _ in 0..<Self.downloads { next() }
            for await (ts, image) in group {
                if Task.isCancelled { group.cancelAll(); return }
                if let image { arrived[ts] = image }
                if Date().timeIntervalSince(painted) > 0.2 { paint(arrived); arrived = [:]; painted = Date() }
                next()
            }
        }
        if !Task.isCancelled { paint(arrived) }
    }

    private func paint(_ arrived: [String: UIImage]) {
        guard !arrived.isEmpty else { return }
        frames = frames.map { f in
            var out = f
            if let image = arrived[f.ts] { out.image = image }
            return out
        }
    }

    private func isNow(_ list: [RadarFrameUi]) -> Bool {
        list.last.map { RadarFilm.shared.isNow(capturedAt: $0.capturedAt, now: DayHoursKt.nowInSpain()) } ?? false
    }

    /// «20261224», en la fecha de España.
    private static func date(_ day: RadarDay) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: "Europe/Madrid")
        f.dateFormat = "yyyyMMdd"
        return f.string(from: day == .today ? Date() : Date().addingTimeInterval(-86_400))
    }
}

/// Las imágenes del radar, guardadas en el móvil: no cambian nunca, así que al reabrir solo se bajan las nuevas.
enum RadarFrameStore {
    /// El servidor guarda dos días; lo anterior sobra.
    private static let keep: TimeInterval = 2 * 24 * 3600

    private static var dir: URL {
        let d = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("radar", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }

    /// nil si no se ha podido: la película se la salta.
    static func load(radar: String, ts: String) async -> UIImage? {
        let safe = ts.replacingOccurrences(of: "[^A-Za-z0-9-]", with: "_", options: .regularExpression)
        let file = dir.appendingPathComponent("\(radar)_\(safe).png")
        if let data = try? Data(contentsOf: file), !data.isEmpty {
            if let image = await decoded(data) { return image }
            // Un archivo a medias no se queda para siempre.
            try? FileManager.default.removeItem(at: file)
        }
        guard let bytes = try? await AppDependencies.shared.container.radarApi.getFramePng(radar: radar, ts: ts) else { return nil }
        let data = bytes.toData()
        guard let image = await decoded(data) else { return nil }
        try? data.write(to: file, options: .atomic)
        return image
    }

    private static func decoded(_ data: Data) async -> UIImage? {
        await Task.detached(priority: .userInitiated) { ImageCache.decode(data, maxPixel: ImageCache.displayMaxPixel) }.value
    }

    static func prune() {
        let limit = Date().addingTimeInterval(-keep)
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.contentModificationDateKey])) ?? []
        for f in files {
            if let at = (try? f.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate, at < limit { try? FileManager.default.removeItem(at: f) }
        }
    }
}

extension KotlinByteArray {
    /// ByteArray de Kotlin → Data (los PNG del radar).
    func toData() -> Data {
        var data = Data(count: Int(size))
        for i in 0..<Int(size) { data[i] = UInt8(bitPattern: get(index: Int32(i))) }
        return data
    }
}
