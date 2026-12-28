import SwiftUI
import Shared
import CoreLocation
import UIKit
import PhotosUI
import FirebaseAuth

// Estado de la ficha de escuela y la oferta de fotos sin conexión (separados de la vista).

/// Sin red en absoluto (el sistema ya lo sabe): se va directo a lo guardado en vez de esperar a que la petición se rinda.
struct KnownOfflineError: Error {}

/// Lo que se ofrece descargar para ver la escuela sin cobertura.
struct OfertaFotosOffline {
    let urls: [String]
    let bytes: Int64

    /// "7,0 MB" / "820 KB" — la unidad que se lee de un vistazo.
    var pesoTexto: String {
        let mb = Double(bytes) / (1024 * 1024)
        if mb < 1 { return "\(Int(Double(bytes) / 1024)) KB" }
        return "\(ForecastHours.decimal(mb)) MB"
    }
}

@MainActor
final class SchoolDetailViewModel: ObservableObject {
    @Published var forecast: Forecast?
    @Published var loading = true
    @Published var errorText: String?
    @Published var isFavorite = false
    @Published var notes: [Note] = []
    /// No se han podido pedir y no hay ninguna que enseñar.
    @Published var notesFailed = false
    @Published var publishing = false
    @Published var monthlyScores: [Int] = []
    @Published var monthlyBestRange: String?
    @Published var isSaved = false          // guardada para offline
    @Published var savingOffline = false
    /// Si != nil, hay que preguntar al usuario si baja las fotos de la escuela.
    @Published var ofertaFotos: OfertaFotosOffline?
    /// Por dónde va la descarga de las fotos (0–1); nil = no se están bajando.
    @Published private(set) var photoProgress: Double?
    /// Cuántas fotos de la escuela guardada faltan en el móvil; nil = sin mirar.
    @Published private(set) var missingPhotos: Int?
    @Published var offlineForecast = false  // previsión mostrada desde caché (sin red)
    @Published var offlineSince: Int64?      // epoch ms de la última actualización cacheada
    /// Procesionaria: ¿alguna vez confirmó alguien haberla visto aquí? Para
    /// siempre. Sin datos fiables de dónde hay pinos, es la única señal real.
    @Published var hasKnownProcessionary = false
    /// ¿Toca avisar AHORA? (zona conocida + temporada dic-may).
    @Published var processionaryAlertActive = false
    /// ¿Alguien ha marcado "las he visto antes de tiempo" (aviso puntual, con caducidad)?
    @Published var processionaryActiveNowSet = false

    private let confirmProcessionaryUseCase = AppDependencies.shared.container.confirmProcessionary
    private let retractProcessionaryUseCase = AppDependencies.shared.container.retractProcessionary
    private let reportProcessionaryActiveNowUseCase = AppDependencies.shared.container.reportProcessionaryActiveNow
    private let clearProcessionaryActiveNowUseCase = AppDependencies.shared.container.clearProcessionaryActiveNow
    private let savedSchools = AppDependencies.shared.container.savedSchools
    private let getBlocks = AppDependencies.shared.container.getBlocks
    private let getForecast: GetForecastUseCase
    private let getMyFavorites: GetMyFavoritesUseCase
    private let addFavorite: AddFavoriteUseCase
    private let removeFavorite: RemoveFavoriteUseCase
    private let getNotes: GetNotesUseCase
    private let createNote: CreateNoteUseCase
    private let networkMonitor = AppDependencies.shared.container.networkMonitor

    init(
        getForecast: GetForecastUseCase = AppDependencies.shared.container.getForecast,
        getMyFavorites: GetMyFavoritesUseCase = AppDependencies.shared.container.getMyFavorites,
        addFavorite: AddFavoriteUseCase = AppDependencies.shared.container.addFavorite,
        removeFavorite: RemoveFavoriteUseCase = AppDependencies.shared.container.removeFavorite,
        getNotes: GetNotesUseCase = AppDependencies.shared.container.getNotes,
        createNote: CreateNoteUseCase = AppDependencies.shared.container.createNote
    ) {
        self.getForecast = getForecast
        self.getMyFavorites = getMyFavorites
        self.addFavorite = addFavorite
        self.removeFavorite = removeFavorite
        self.getNotes = getNotes
        self.createNote = createNote
    }

    func load(school: School) async {
        let schoolId = school.id
        loading = forecast == nil; errorText = nil; offlineForecast = false; offlineSince = nil
        hasKnownProcessionary = school.hasKnownProcessionary
        processionaryAlertActive = school.processionaryAlertActive
        processionaryActiveNowSet = school.processionaryActiveNowSet
        // Sin red EN ABSOLUTO (el sistema ya lo sabe): ni lo intentamos. Antes
        // se esperaba el timeout completo de Ktor (hasta 30s) para acabar
        // cayendo al mismo forecast cacheado de todas formas — Álvaro,
        // 2026-09-30: "cuando no tienes conexion, absolutamente nada, tarda
        // en entrar en la escuela". Espejo del fix en SchoolDetailLoader.kt
        // (Android), que usa el margen de 8s solo cuando SÍ hay red pero va mal.
        let sinRedConocida = networkMonitor.map { !$0.isOnlineNow() } ?? false
        do {
            guard !sinRedConocida else { throw KnownOfflineError() }
            let f = try await getForecast.invoke(schoolId: schoolId)
            forecast = f
            // Cachea para verlo offline más tarde (stale-while-revalidate, como Android).
            try? await savedSchools?.cacheForecast(schoolId: schoolId, forecast: f)
        } catch is CancellationError {
            // El propio `.refreshable` cancela esta tarea si el gesto de
            // deslizar termina antes de que acabe la petición — no es un
            // fallo de red real, así que no se toca nada (Álvaro, 2026-09-04:
            // "por qué al recargar pone sin conexión" con WiFi funcionando).
            loading = false
            return
        } catch {
            // Sin red de verdad: tira de la última previsión guardada/cacheada.
            if let cached = try? await savedSchools?.cachedForecast(schoolId: schoolId), let saved = cached.forecast.startingAt(today: DayHoursKt.nowInSpain()) {
                forecast = saved
                offlineSince = cached.fetchedAtMillis
                offlineForecast = true
            } else {
                errorText = ErrorPresenter.friendly(error, fallback: L("error_offline"))
            }
        }
        loading = false
        await loadFavorite(schoolId)
        // Quien abre la ficha puede no saber sus avisos (la lista de guardadas, por ejemplo).
        if !offlineForecast, let fresh = (try? await AppDependencies.shared.container.getSchoolById.invoke(id: schoolId)) ?? nil {
            hasKnownProcessionary = fresh.hasKnownProcessionary
            processionaryAlertActive = fresh.processionaryAlertActive
            processionaryActiveNowSet = fresh.processionaryActiveNowSet
        }
        await loadNotes(schoolId: schoolId)
        await loadMonthly(schoolId: schoolId, lat: school.lat, lon: school.lon, rockType: school.rockType)
        await checkSaved(schoolId: schoolId)
        // Si está guardada offline y hemos cargado CON red, refresca el snapshot
        // (sectores + previsión + fotos) para que el offline esté lo más al día.
        if isSaved && !offlineForecast {
            await refreshOffline(school: school)
        }
    }

    /// Contando lo marcado o quitado sin conexión, que aún no sabe el servidor.
    private func loadFavorite(_ schoolId: String) async {
        let container = AppDependencies.shared.container
        if let removed = try? await container.pendingFavoriteDeleteIds(), removed.contains(schoolId) { isFavorite = false; return }
        if let added = try? await container.pendingFavoriteIds(), added.contains(schoolId) { isFavorite = true; return }
        if let favs = try? await getMyFavorites.invoke() { isFavorite = favs.contains { $0.id == schoolId } }
    }

    /// Re-guarda en silencio el snapshot offline con los datos frescos ya cargados.
    func refreshOffline(school: School) async {
        guard let repo = savedSchools, let f = forecast else { return }
        // Si las piedras no llegan, lo guardado se queda como estaba: vaciarlo sería peor que tenerlo de ayer.
        guard let blocks = try? await getBlocks.invoke(schoolId: school.id), !blocks.isEmpty else { return }
        try? await repo.saveOffline(school: school, blocks: blocks, forecast: f)
        await ImageCache.prefetch(FotosDeEscuela.shared.urlsParaGuardar(blocks: blocks))
        await countMissingPhotos(schoolId: school.id)
    }

    func checkSaved(schoolId: String) async {
        guard let repo = savedSchools else { return }
        isSaved = (try? await repo.loadOffline(id: schoolId)) != nil
        await countMissingPhotos(schoolId: schoolId)
    }

    /// Las fotos que tiene la escuela según lo guardado.
    private func savedPhotos(schoolId: String) async -> [String] {
        guard let repo = savedSchools, let saved = try? await repo.loadOffline(id: schoolId) else { return [] }
        return FotosDeEscuela.shared.urlsParaGuardar(blocks: saved.blocks.map { repo.toBlock(entity: $0, lines: saved.lines, faces: saved.faces) })
    }

    private func countMissingPhotos(schoolId: String) async {
        guard isSaved else { missingPhotos = nil; return }
        let photos = await savedPhotos(schoolId: schoolId)
        missingPhotos = await ImageCache.missing(photos)
    }

    /// Trae las fotos que falten de una escuela ya guardada.
    func downloadPhotos(schoolId: String) async {
        let photos = await savedPhotos(schoolId: schoolId)
        await download(photos, schoolId: schoolId)
    }

    /// Guarda la escuela para OFFLINE: detalle + bloques + vías + forecast. Las
    /// FOTOS se preguntan aparte (ver `ofertaFotos`).
    func saveOffline(school: School) async {
        guard let repo = savedSchools, !savingOffline else { return }
        savingOffline = true
        // Sin las piedras no se da por guardada: dentro no habría mapa ni guía, y no se sabría hasta estar allí.
        let blocks: [Block]
        do {
            blocks = try await getBlocks.invoke(schoolId: school.id)
            try await repo.saveOffline(school: school, blocks: blocks, forecast: forecast)
        } catch {
            savingOffline = false
            ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown")))
            return
        }
        // Tiles del mapa offline (mismo punto que Android): sin esto, offline el
        // mapa solo mostraba los marcadores, no el mapa de fondo, si no se había
        // visitado antes esa zona con red.
        OfflineTileManager.downloadFor(schoolId: school.id, lat: school.lat, lon: school.lon)
        // El mapa general de la GUÍA (imagen), para verla entera sin conexión.
        _ = await GuideOverviewStore.generate(schoolId: school.id, blocks: blocks)
        isSaved = true; savingOffline = false
        await countMissingPhotos(schoolId: school.id)
        ErrorPresenter.shared.show(L("fl_menu_saved"), error: false)
        // Las fotos se PREGUNTAN (paridad con Android; petición de Rodrigo
        // 2026-08-16: "que avise, así sienten que tienen el control"). Los datos
        // pesan poco y se guardan sin molestar; las fotos son casi todo el peso
        // y pueden estar gastando datos móviles.
        let fotos = FotosDeEscuela.shared.urlsParaGuardar(blocks: blocks)
        if !fotos.isEmpty {
            ofertaFotos = OfertaFotosOffline(
                urls: fotos,
                bytes: FotosDeEscuela.shared.pesoEstimadoBytes(urls: fotos)
            )
        }
    }

    /// El usuario aceptó bajarse las fotos.
    /// La oferta llega POR PARÁMETRO, no se lee de `ofertaFotos`: al pulsar el
    /// botón del aviso SwiftUI cierra el alert y su Binding pone `ofertaFotos`
    /// a nil antes de que arranque esta tarea — con el guard de antes salía
    /// sin descargar nada ni enseñar la ruedecita (Álvaro, 2026-10-02).
    func descargarFotosOffline(_ oferta: OfertaFotosOffline, schoolId: String) async {
        ofertaFotos = nil
        await download(oferta.urls, schoolId: schoolId)
    }

    private func download(_ urls: [String], schoolId: String) async {
        guard photoProgress == nil else { return }
        photoProgress = 0
        ErrorPresenter.shared.show(L("fotos_offline_dialogs_v2_guardando_las_fotos"), error: false)
        let missing = await ImageCache.prefetch(urls) { [weak self] done in self?.photoProgress = done }
        photoProgress = nil
        await countMissingPhotos(schoolId: schoolId)
        if missing > 0 {
            ErrorPresenter.shared.show(missing == 1 ? L("fotos_offline_dialogs_v3_una_foto_no_se_pudo") : L("fotos_offline_dialogs_v3_fotos_no_se_pudieron_guardar", missing))
        }
    }

    func removeOffline(schoolId: String) async {
        guard let repo = savedSchools else { return }
        let photos = await savedPhotos(schoolId: schoolId)
        guard await reporting(L("error_unknown"), { try await repo.remove(id: schoolId) }) != nil else { return }
        // Sus fotos se van con ella: son casi todo lo que ocupa.
        photos.forEach(ImageCache.remove)
        OfflineTileManager.removeFor(schoolId: schoolId)
        isSaved = false
        missingPhotos = nil
    }

    /// Stats mensuales (mejores meses del año). Cache-backed; null si no hay BD.
    func loadMonthly(schoolId: String, lat: Double, lon: Double, rockType: String?) async {
        guard let repo = AppDependencies.shared.container.monthlyStats else { return }
        if let m = try? await repo.get(schoolId: schoolId, lat: lat, lon: lon, rockType: rockType) {
            monthlyScores = m.scores.map { $0.intValue }
            monthlyBestRange = m.bestRange
        }
    }

    func loadNotes(schoolId: String) async {
        // Sin red no se borran las notas que ya estaban.
        if let n = try? await getNotes.invoke(schoolId: schoolId) { notes = n; notesFailed = false } else { notesFailed = notes.isEmpty }
    }

    /// El corazón de una nota, al momento; si no llega al servidor, vuelve a como estaba.
    func voteNote(_ note: Note, value: Int) async {
        guard let before = notes.first(where: { $0.id == note.id }) else { return }
        showNote(note.id) { $0.tapped(value: Int32(value)) }
        let mine = await reporting(L("error_unknown")) { try await AppDependencies.shared.container.noteApi.voteNote(noteId: note.id, value: Int32(value)) }
        showNote(note.id) { $0.voted(vote: mine?.int32Value ?? before.myVote) }
    }

    private func showNote(_ id: String, _ edit: (Note) -> Note) { notes = notes.map { $0.id == id ? edit($0) : $0 } }

    /// Publica una nota (texto + foto opcional) y refresca la lista. Si hay
    /// imagen, la sube a Firebase Storage y adjunta su URL.
    /// Devuelve si ha salido: si no, quien escribe conserva lo escrito.
    func publishNote(schoolId: String, text: String, image: UIImage?) async -> Bool {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !publishing else { return false }
        publishing = true
        defer { publishing = false }
        do {
            // Sin su foto no se manda: publicarla sin ella y sin decirlo sería perderla.
            var photoUrl: String?
            if let image { photoUrl = try await StorageUploader.uploadNotePhoto(image, schoolId: schoolId) }
            _ = try await createNote.invoke(schoolId: schoolId, text: trimmed, photoUrl: photoUrl)
        } catch {
            ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown")))
            return false
        }
        await loadNotes(schoolId: schoolId)
        return true
    }

    /// Se ve al momento. Si no llega al servidor queda en cola, igual que desde la lista de escuelas.
    func toggleFavorite(schoolId: String) {
        let was = isFavorite
        isFavorite = !was
        Task {
            do {
                if was { try await removeFavorite.invoke(schoolId: schoolId) }
                else { try await addFavorite.invoke(schoolId: schoolId) }
            } catch {
                try? await AppDependencies.shared.container.enqueueFavorite(schoolId: schoolId, favorite: !was)
            }
        }
    }

    /// "Sí que hay en este sector": marca la escuela para siempre. Toggleable.
    func confirmProcessionary(schoolId: String) {
        guard !hasKnownProcessionary else { return }
        Task {
            do {
                try await confirmProcessionaryUseCase.invoke(schoolId: schoolId)
                hasKnownProcessionary = true
                processionaryAlertActive = ProcessionarySeason.shared.isInSeason() || processionaryActiveNowSet
                ProcessionaryOverrideStore.shared.set(schoolId: schoolId, alertActive: processionaryAlertActive)
            } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
        }
    }

    /// Deshace "Sí que hay en este sector". Toggleable.
    func retractProcessionary(schoolId: String) {
        guard hasKnownProcessionary else { return }
        Task {
            do {
                try await retractProcessionaryUseCase.invoke(schoolId: schoolId)
                hasKnownProcessionary = false
                processionaryAlertActive = false
                processionaryActiveNowSet = false
                ProcessionaryOverrideStore.shared.set(schoolId: schoolId, alertActive: false)
            } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
        }
    }

    /// "Las he visto antes de tiempo": activa la alarma ya, con caducidad. Toggleable.
    func reportProcessionaryActiveNow(schoolId: String) {
        Task {
            do {
                try await reportProcessionaryActiveNowUseCase.invoke(schoolId: schoolId)
                hasKnownProcessionary = true
                processionaryAlertActive = true
                processionaryActiveNowSet = true
                ProcessionaryOverrideStore.shared.set(schoolId: schoolId, alertActive: true)
            } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
        }
    }

    /// Deshace solo "Las he visto antes de tiempo" (no toca la confirmación permanente). Toggleable.
    func clearProcessionaryActiveNow(schoolId: String) {
        guard processionaryActiveNowSet else { return }
        Task {
            do {
                try await clearProcessionaryActiveNowUseCase.invoke(schoolId: schoolId)
                processionaryActiveNowSet = false
                processionaryAlertActive = hasKnownProcessionary && ProcessionarySeason.shared.isInSeason()
                ProcessionaryOverrideStore.shared.set(schoolId: schoolId, alertActive: processionaryAlertActive)
            } catch { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) }
        }
    }
}
