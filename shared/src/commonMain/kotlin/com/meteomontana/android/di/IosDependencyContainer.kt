package com.meteomontana.android.di

import com.meteomontana.android.data.api.*
import com.meteomontana.android.data.repository.*
import com.meteomontana.android.data.saved.*
import com.meteomontana.android.data.stats.MonthlyStatsRepository
import com.meteomontana.android.domain.port.*
import com.meteomontana.db.MeteoMontanaDb
import com.meteomontana.android.domain.usecase.favorites.*
import com.meteomontana.android.domain.usecase.notes.*
import com.meteomontana.android.domain.usecase.notifications.*
import com.meteomontana.android.domain.usecase.profile.*
import com.meteomontana.android.domain.usecase.social.*
import com.meteomontana.android.domain.usecase.submissions.*
import com.meteomontana.android.domain.usecase.contributions.*
import com.meteomontana.android.domain.usecase.journal.*
import com.meteomontana.android.domain.usecase.admin.*
import com.meteomontana.android.domain.usecase.blocks.*
import com.meteomontana.android.domain.usecase.forecast.*
import com.meteomontana.android.domain.usecase.schools.*
import com.meteomontana.android.domain.usecase.meetups.*
import com.meteomontana.android.domain.usecase.weather.GetMountainBulletinUseCase

/**
 * Grafo de dependencias para iOS, construido en Kotlin (commonMain).
 *
 * Por qué en Kotlin y no en Swift: toda la fontanería `suspend`/`StateFlow`
 * (p. ej. el tokenProvider del HttpClient) queda del lado Kotlin, donde es
 * trivial. Swift solo instancia este contenedor y coge use cases ya listos
 * (que SKIE expone como funciones `async`). Es el equivalente iOS de los
 * módulos Hilt de Android (NetworkModule + UseCasesModule).
 *
 * Para el MVP público (escuelas + forecast, endpoints sin auth) `authService`
 * puede ser null. Cuando se añada login, se pasa el `AuthService` (impl Swift
 * con Firebase) y el tokenProvider lo usará.
 *
 * Este contenedor compila también para androidTarget, así que se verifica en
 * Windows aunque su uso real sea iOS.
 */
class IosDependencyContainer(
    baseUrl: String,
    authService: AuthService? = null,
    /**
     * Ubicación del usuario. En iOS se pasa un [IosLocationProvider]
     * (envoltorio del bridge Swift con CLLocationManager). Null → la pantalla
     * de Tiempo cae a una ubicación por defecto (Madrid).
     */
    val locationProvider: LocationProvider? = null,
    /**
     * BD SQLDelight para el caché local del catálogo. La construye el lado
     * Swift con `DatabaseFactory().create()` (driver nativo) y la pasa aquí.
     * Null → la lista funciona sin caché (solo red).
     */
    database: MeteoMontanaDb? = null,
    /**
     * Chat 1-a-1 (Firestore). En iOS se pasa un [com.meteomontana.android.data.chat.IosChatService]
     * (envoltorio del bridge Swift con FirebaseFirestore). Null → sin chat.
     */
    val chatService: ChatService? = null,
    /**
     * Chat ABIERTO de una escuela ("Estoy aquí"). En iOS se pasa un
     * [com.meteomontana.android.data.chat.IosSchoolChatService] (envoltorio
     * del bridge Swift con FirebaseFirestore, colección `school_chats`).
     * Null → sin chat de escuela.
     */
    val schoolChatService: com.meteomontana.android.domain.port.SchoolChatService? = null,
    /**
     * Estado de conexión en vivo. En iOS se pasa un [com.meteomontana.android.data.network.IosNetworkMonitor]
     * (NWPathMonitor). Null → se asume "puede haber red" (comportamiento de
     * antes: siempre se intenta la llamada de red).
     * Álvaro, 2026-09-30: "cuando no tienes conexion, absolutamente nada,
     * tarda en entrar en la escuela" — sin esto, SchoolDetailViewModel
     * esperaba el timeout completo de Ktor aunque el sistema ya supiera que
     * no hay red en absoluto.
     */
    val networkMonitor: com.meteomontana.android.domain.port.NetworkMonitor? = null,
    /** Almacén clave-valor (NSUserDefaults en iOS) para recordar los interruptores de funciones. */
    keyValueStore: com.meteomontana.android.domain.port.KeyValueStore? = null
) {
    private val httpClient = buildApiHttpClient(baseUrl) {
        authService?.currentIdToken(false)
    }

    // Interruptores de funciones del servidor (módulo aparte para no engordar este fichero).
    private val featureFlags = FeatureFlagsModule(httpClient, keyValueStore)
    val observeFeatureFlags = featureFlags.observeFeatureFlags
    val refreshFeatureFlags = featureFlags.refreshFeatureFlags

    // Rocodromos (catalogo con copia sin conexion, filtros, mapa, reportes, presencia). Apagado hasta gyms_enabled.
    val account = AccountStoresModule(keyValueStore) { authService?.currentUid() }
    val gyms = GymsModule(httpClient, account.store, currentUid = { authService?.currentUid() })
    val presence = PlacePresenceModule(httpClient, keyValueStore)

    // Catálogo de efectos de título (aureola animada), con copia en disco.
    private val titleEffects = TitleEffectsModule(httpClient, keyValueStore)
    val observeTitleEffects = titleEffects.observeTitleEffects
    val refreshTitleEffects = titleEffects.refreshTitleEffects

    // Público: iOS lo usa para el buscador global de vías/bloques.
    val schoolApi = KtorSchoolApi(httpClient)
    private val forecastApi = KtorForecastApi(httpClient)
    val radarApi = KtorRadarApi(httpClient)
    val getMountainBulletin = GetMountainBulletinUseCase(KtorMountainRepository(KtorMountainApi(httpClient)))
    val appVersionApi = com.meteomontana.android.data.api.KtorAppVersionApi(httpClient)
    /** Catalogo de paises y regiones para el desplegable de proponer escuela. */
    val geoApi = com.meteomontana.android.data.api.KtorGeoApi(httpClient)
    val getCountries = com.meteomontana.android.domain.usecase.geo.GetCountriesUseCase(
        com.meteomontana.android.data.repository.KtorCountryRepository(geoApi))
    val searchPlaces = com.meteomontana.android.domain.usecase.geo.SearchPlacesUseCase(
        com.meteomontana.android.data.repository.KtorPlaceSearchRepository(geoApi))
    private val favoritesApi = KtorFavoritesApi(httpClient)
    val noteApi = KtorNoteApi(httpClient)
    private val profileApi = KtorProfileApi(httpClient)
    private val notificationApi = KtorNotificationApi(httpClient)
    private val socialApi = KtorSocialApi(httpClient)
    private val feedApi = com.meteomontana.android.data.api.KtorFeedApi(httpClient)
    // Subida de fotos Tipo A a R2 vía backend (perfil/piedra/nota/quedada).
    val photoApi = com.meteomontana.android.data.api.KtorPhotoApi(httpClient)
    private val submissionApi = KtorSubmissionApi(httpClient)
    private val contributionApi = KtorContributionApi(httpClient)
    // Botón "?" de ayuda → "Sugerir algo / reportar un fallo".
    private val suggestionApi = com.meteomontana.android.data.api.KtorSuggestionApi(httpClient)

    /** Chat: iniciar conversación (autorización + creación del doc en el backend)
     *  y disparar la push del receptor. Expuesto a Swift para el chat iOS. */
    val chatPushApi = KtorChatPushApi(httpClient)
    /** Chats silenciados, en el móvil y en el servidor. */
    val chatMutes = com.meteomontana.android.domain.chat.ChatMutes(
        keyValueStore ?: InMemoryKeyValueStore(),
        com.meteomontana.android.data.repository.KtorChatMuteRepository(com.meteomontana.android.data.api.KtorChatMuteApi(httpClient))
    ) { authService?.currentUid() }
    /** Envío de mensajes, con su aviso, sin depender de la pantalla. */
    val chatSender = chatService?.let { com.meteomontana.android.domain.chat.ChatSender(it, com.meteomontana.android.data.repository.KtorChatPushRepository(chatPushApi)) }

    private val schoolRepository = KtorSchoolRepository(schoolApi)
    private val forecastRepository = KtorForecastRepository(forecastApi, com.meteomontana.android.data.cache.TodayScoresCache(keyValueStore))
    private val pageCache = com.meteomontana.android.data.cache.ServerPageCache(database)
    private val favoritesRepository = KtorFavoritesRepository(favoritesApi, pageCache)
    private val noteRepository = KtorNoteRepository(noteApi)
    private val profileRepository = KtorProfileRepository(profileApi)
    private val notificationsRepository = KtorNotificationsRepository(notificationApi)
    private val socialRepository = KtorSocialRepository(socialApi)
    private val feedRepository = com.meteomontana.android.data.repository.KtorFeedRepository(feedApi, database, networkMonitor)
    private val submissionRepository = KtorSubmissionRepository(submissionApi)
    private val contributionRepository = KtorContributionRepository(contributionApi)
    private val suggestionRepository =
        com.meteomontana.android.data.repository.KtorSuggestionRepository(suggestionApi)
    // Asistente de búsqueda con IA (burbuja flotante + chat).
    private val assistantRepository = com.meteomontana.android.data.repository.KtorAssistantRepository(
        com.meteomontana.android.data.api.KtorAssistantApi(httpClient))
    private val journalRepository = KtorJournalRepository(KtorJournalApi(httpClient), pageCache)
    // Público: iOS lo usa directo para los comentarios de piedras/vías.
    val blockApi = KtorBlockApi(httpClient)
    // Moderación UGC (denunciar/bloquear) — requisito App Store.
    val moderationApi = com.meteomontana.android.data.api.KtorModerationApi(httpClient)
    /** A quién tengo bloqueado, en el móvil y en el servidor; y mis conversaciones ya filtradas por eso. */
    val blockedPeople = com.meteomontana.android.domain.chat.BlockedPeople(
        keyValueStore ?: InMemoryKeyValueStore(), com.meteomontana.android.data.repository.KtorBlockedPeopleRepository(moderationApi)
    ) { authService?.currentUid() }
    val chatInbox = chatService?.let { com.meteomontana.android.domain.chat.ChatInbox(it, blockedPeople) }
    private val moderationRepository =
        com.meteomontana.android.data.repository.KtorModerationRepository(moderationApi)
    private val blockRepository = KtorBlockRepository(blockApi, database)
    // Aproximaciones (caminos). Lectura pública; alta SOLO ADMIN por ahora
    // (ver docs/APPROACH_DESIGN.md §2.6/§10) — iOS llama a approachApi directo
    // para el alta, sin repositorio intermedio (patrón admin simple).
    val approachApi = com.meteomontana.android.data.api.KtorApproachApi(httpClient)
    private val approachRepository = com.meteomontana.android.data.repository
        .KtorApproachRepository(approachApi)
    private val communityRepository = com.meteomontana.android.data.repository
        .KtorCommunityRepository(com.meteomontana.android.data.api.KtorCommunityApi(httpClient))
    private val adminRepository = KtorAdminRepository(KtorAdminApi(httpClient))
    val meetupApi = KtorMeetupApi(httpClient)
    private val meetupCache: MeetupCacheRepository? = database?.let { MeetupCacheRepository(it) }

    // Use cases públicos del MVP (sin auth). Se irán añadiendo más a medida
    // que las pantallas iOS los necesiten.
    val getSchools = GetSchoolsUseCase(schoolRepository)
    val getSchoolById = GetSchoolByIdUseCase(schoolRepository)
    val searchSchools = SearchSchoolsUseCase(schoolRepository)
    val searchLines = com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase(schoolRepository)
    val exploreLines = com.meteomontana.android.domain.usecase.schools.ExploreLinesUseCase(schoolRepository)
    val loadSchoolLines = com.meteomontana.android.domain.usecase.schools.LoadSchoolLinesUseCase(exploreLines, blockRepository)
    val loadBetaLineIds = com.meteomontana.android.domain.usecase.schools.LoadBetaLineIdsUseCase(exploreLines)
    val confirmProcessionary = com.meteomontana.android.domain.usecase.schools.ConfirmProcessionaryUseCase(schoolRepository)
    val retractProcessionary = com.meteomontana.android.domain.usecase.schools.RetractProcessionaryUseCase(schoolRepository)
    val reportProcessionaryActiveNow = com.meteomontana.android.domain.usecase.schools.ReportProcessionaryActiveNowUseCase(schoolRepository)
    val clearProcessionaryActiveNow = com.meteomontana.android.domain.usecase.schools.ClearProcessionaryActiveNowUseCase(schoolRepository)
    val getForecast = GetForecastUseCase(forecastRepository)
    val getForecastByLocation = GetForecastByLocationUseCase(
        forecastRepository, database?.let { com.meteomontana.android.data.saved.SavedHereForecast(it) })
    val getTodayScores = GetTodayScoresUseCase(forecastRepository)
    // Votación comunitaria (C2/C5) + fecha del diario (C3).
    val getOrientation =
        com.meteomontana.android.domain.usecase.community.GetOrientationUseCase(communityRepository)
    val voteOrientation =
        com.meteomontana.android.domain.usecase.community.VoteOrientationUseCase(communityRepository)
    val getSchoolOrientations =
        com.meteomontana.android.domain.usecase.community.GetSchoolOrientationsUseCase(communityRepository)
    val getSunHours =
        com.meteomontana.android.domain.usecase.community.GetSunHoursUseCase(communityRepository)
    val getGradeVotes =
        com.meteomontana.android.domain.usecase.community.GetGradeVotesUseCase(communityRepository, account.store)
    val voteGrade =
        com.meteomontana.android.domain.usecase.community.VoteGradeUseCase(communityRepository)
    val removeGradeVote =
        com.meteomontana.android.domain.usecase.community.RemoveGradeVoteUseCase(communityRepository)
    val getGradeSplits =
        com.meteomontana.android.domain.usecase.community.GetGradeSplitsUseCase(communityRepository)
    val getSchoolGradeSplits =
        com.meteomontana.android.domain.usecase.community.GetSchoolGradeSplitsUseCase(communityRepository)
    val updateJournalDate =
        com.meteomontana.android.domain.usecase.journal.UpdateJournalDateUseCase(journalRepository)
    val updateJournalStyle =
        com.meteomontana.android.domain.usecase.journal.UpdateJournalStyleUseCase(journalRepository)
    val editAscent =
        com.meteomontana.android.domain.usecase.journal.EditAscentUseCase(journalRepository)
    val getAdminUsers =
        com.meteomontana.android.domain.usecase.admin.GetAdminUsersUseCase(moderationRepository)
    val getAdminActiveUsers =
        com.meteomontana.android.domain.usecase.admin.GetAdminActiveUsersUseCase(moderationRepository)
    val getDailyActivity =
        com.meteomontana.android.domain.usecase.admin.GetDailyActivityUseCase(moderationRepository)
    val getPeopleSeries =
        com.meteomontana.android.domain.usecase.admin.GetPeopleSeriesUseCase(moderationRepository)
    val getAdminNotes =
        com.meteomontana.android.domain.usecase.admin.GetAdminNotesUseCase(moderationRepository)
    val getAdminSuggestions =
        com.meteomontana.android.domain.usecase.admin.GetAdminSuggestionsUseCase(moderationRepository)
    val respondToSuggestion =
        com.meteomontana.android.domain.usecase.admin.RespondToSuggestionUseCase(moderationRepository)
    val getRangeScores = GetRangeScoresUseCase(forecastRepository)
    val getRainOutlook = com.meteomontana.android.domain.usecase.schools.GetRainOutlookUseCase(forecastRepository)

    // Favoritas (requieren sesión; el token lo aporta el authService del
    // httpClient). Estrella en lista/detalle + grid en el tab Tiempo.
    val getMyFavorites = GetMyFavoritesUseCase(favoritesRepository)
    val getFavoritesGrid = GetFavoritesGridUseCase(favoritesRepository)
    val addFavorite = AddFavoriteUseCase(favoritesRepository)
    val removeFavorite = RemoveFavoriteUseCase(favoritesRepository)

    // Notas comunitarias del detalle de escuela (leer público, crear requiere
    // sesión). Foto adjunta pendiente del bridge de Firebase Storage.
    val getNotes = GetNotesUseCase(noteRepository)
    val createNote = CreateNoteUseCase(noteRepository)

    // Botón "?" de ayuda → "Sugerir algo / reportar un fallo".
    val submitSuggestion =
        com.meteomontana.android.domain.usecase.suggestion.SubmitSuggestionUseCase(suggestionRepository)

    // Asistente de búsqueda con IA: una pregunta → qué entendió + resultados reales.
    val askAssistant =
        com.meteomontana.android.domain.usecase.assistant.AskAssistantUseCase(assistantRepository)
    // ¿Puede esta cuenta usar el asistente? Decide si se ve la burbuja (el servidor combina admin / global / activado).
    val getAssistantAccess =
        com.meteomontana.android.domain.usecase.assistant.GetAssistantAccessUseCase(assistantRepository)

    // Perfil privado (JIT provisioning en el primer getMyProfile).
    val getMyProfile = GetMyProfileUseCase(profileRepository)
    // Mi altura (más o menos de 1,70 m): agrupa mis votos de grado. Privada.
    // Sin red se guarda en la cola offline y se sube sola al volver (drenado de outboxSync).
    private val pendingHeight by lazy { com.meteomontana.android.data.outbox.OutboxPendingHeightStore(outbox) }
    val getMyHeight by lazy { com.meteomontana.android.domain.usecase.profile.GetMyHeightUseCase(profileRepository, pendingHeight, account.store) }
    val setMyHeight by lazy { com.meteomontana.android.domain.usecase.profile.SetMyHeightUseCase(profileRepository, pendingHeight, account.store) }

    // Restricciones de escalada (cierres por nidificación…): "!" en sectores y bloques; CRUD del admin.
    private val restrictionRepository = com.meteomontana.android.data.repository.KtorRestrictionRepository(
        com.meteomontana.android.data.api.KtorRestrictionApi(httpClient))
    val getActiveRestrictions =
        com.meteomontana.android.domain.usecase.restriction.GetActiveRestrictionsUseCase(restrictionRepository)
    val getSchoolActiveRestrictions =
        com.meteomontana.android.domain.usecase.restriction.GetSchoolActiveRestrictionsUseCase(restrictionRepository)
    val getSchoolRestrictions =
        com.meteomontana.android.domain.usecase.restriction.GetSchoolRestrictionsUseCase(restrictionRepository)
    val saveRestriction =
        com.meteomontana.android.domain.usecase.restriction.SaveRestrictionUseCase(restrictionRepository)
    val deleteRestriction =
        com.meteomontana.android.domain.usecase.restriction.DeleteRestrictionUseCase(restrictionRepository)

    // Admin: historial de cambios del catálogo (restaurar) y aportaciones por persona con su confianza.
    private val adminHistoryRepository = com.meteomontana.android.data.repository.KtorAdminHistoryRepository(
        com.meteomontana.android.data.api.KtorAdminHistoryApi(httpClient))
    val getContentHistory = com.meteomontana.android.domain.usecase.admin.GetContentHistoryUseCase(adminHistoryRepository)
    val restoreContentChange = com.meteomontana.android.domain.usecase.admin.RestoreContentChangeUseCase(adminHistoryRepository)
    val getContributors = com.meteomontana.android.domain.usecase.admin.GetContributorsUseCase(adminHistoryRepository)
    val setUserTrust = com.meteomontana.android.domain.usecase.admin.SetUserTrustUseCase(adminHistoryRepository)

    // Admin: panel de SALUD (errores 24 h, usuarios activos, cupo del asistente, propuestas pendientes).
    val getAdminHealth = com.meteomontana.android.domain.usecase.admin.GetAdminHealthUseCase(
        com.meteomontana.android.data.repository.KtorAdminHealthRepository(
            com.meteomontana.android.data.api.KtorAdminHealthApi(httpClient)))

    // Recompensas: nivel, título, insignias y viero/bloquero.
    private val rewardsRepository = com.meteomontana.android.data.repository.KtorRewardsRepository(
        com.meteomontana.android.data.api.KtorRewardsApi(httpClient))
    val getUserRewards = com.meteomontana.android.domain.usecase.profile.GetUserRewardsUseCase(rewardsRepository)
    val getMyRewards = com.meteomontana.android.domain.usecase.profile.GetMyRewardsUseCase(rewardsRepository)
    val getUserBadges = com.meteomontana.android.domain.usecase.profile.GetUserBadgesUseCase(rewardsRepository)
    val setSpecialTitle = com.meteomontana.android.domain.usecase.profile.SetSpecialTitleUseCase(rewardsRepository)
    val setTitleEffect = com.meteomontana.android.domain.usecase.profile.SetTitleEffectUseCase(rewardsRepository)
    val updateMyRewards = com.meteomontana.android.domain.usecase.profile.UpdateMyRewardsUseCase(rewardsRepository)

    // Logros: sincronizar los míos y cuánta gente tiene cada uno.
    private val achievementsRepository = com.meteomontana.android.data.repository.KtorAchievementsRepository(
        com.meteomontana.android.data.api.KtorAchievementsApi(httpClient))
    val syncMyAchievements = com.meteomontana.android.domain.usecase.journal.SyncMyAchievementsUseCase(achievementsRepository)
    val getMyAchievementIds = com.meteomontana.android.domain.usecase.journal.GetMyAchievementIdsUseCase(achievementsRepository)
    val getAchievementRarity = com.meteomontana.android.domain.usecase.journal.GetAchievementRarityUseCase(achievementsRepository)

    // Objetivo del año (pantalla de Estadísticas).
    private val goalRepository = com.meteomontana.android.data.repository.KtorGoalRepository(
        com.meteomontana.android.data.api.KtorGoalApi(httpClient))
    val getYearGoal = com.meteomontana.android.domain.usecase.journal.GetYearGoalUseCase(goalRepository)
    val saveYearGoal = com.meteomontana.android.domain.usecase.journal.SaveYearGoalUseCase(goalRepository)
    val deleteYearGoal = com.meteomontana.android.domain.usecase.journal.DeleteYearGoalUseCase(goalRepository)

    // Mejor hora por sector (fila plegable de la tarjeta de la nota).
    val getSectorHours = com.meteomontana.android.domain.usecase.forecast.GetSectorHoursUseCase(
        com.meteomontana.android.data.repository.KtorSectorHoursRepository(
            com.meteomontana.android.data.api.KtorSectorHoursApi(httpClient)))
    val updateMyProfile = UpdateMyProfileUseCase(profileRepository)
    val deleteMyAccount = DeleteMyAccountUseCase(profileRepository)
    val updateFcmToken = com.meteomontana.android.domain.usecase.profile.UpdateFcmTokenUseCase(profileRepository)

    // Alerta de tiempo (preferencias en /api/me/weekend-alert).
    val getWeekendAlert = GetWeekendAlertUseCase(profileRepository)
    val updateWeekendAlert = UpdateWeekendAlertUseCase(profileRepository)
    val getSchoolAlerts = com.meteomontana.android.domain.usecase.profile.GetSchoolAlertsUseCase(profileRepository)
    val updateSchoolAlerts = com.meteomontana.android.domain.usecase.profile.UpdateSchoolAlertsUseCase(profileRepository)

    // Notificaciones / inbox.
    val getMyNotifications = GetMyNotificationsUseCase(notificationsRepository)
    val inboxActions = com.meteomontana.android.domain.usecase.notifications.InboxActions(notificationsRepository)

    // Social: buscar usuarios, perfil público, seguir/dejar de seguir,
    // seguidores/seguidos y solicitudes de seguimiento.
    // Caché de perfiles públicos (nombre/foto offline en el chat). Null si no hay BD.
    private val profileCache: com.meteomontana.android.data.saved.ProfileCacheRepository? =
        database?.let { com.meteomontana.android.data.saved.ProfileCacheRepository(it) }

    /** Catálogo de ayuda contextual (mismo copy que Android). iOS lo lee por clave. */
    fun helpTopic(key: String): com.meteomontana.android.help.HelpTopic? =
        com.meteomontana.android.help.HelpCatalog.byKey(key)

    val searchUsers = SearchUsersUseCase(socialRepository)
    val getTopContributors =
        com.meteomontana.android.domain.usecase.social.GetTopContributorsUseCase(socialRepository)
    val getPublicProfile = GetPublicProfileUseCase(socialRepository, profileCache, networkMonitor)
    /** Una por pantalla: así una foto de perfil nueva se ve al volver a entrar. */
    fun chatDirectory() = com.meteomontana.android.domain.chat.ChatDirectory(profileCache) { getPublicProfile(it) }
    val getFollowStatus = GetFollowStatusUseCase(socialRepository)
    /** A quién sigo, para toda la app. */
    val follows = com.meteomontana.android.domain.social.FollowStore(socialRepository) { authService?.currentUid() }
    val followUser = FollowUserUseCase(socialRepository)
    val unfollowUser = UnfollowUserUseCase(socialRepository)
    val removeFollower = com.meteomontana.android.domain.usecase.social.RemoveFollowerUseCase(socialRepository)
    val getFollowers = GetFollowersUseCase(socialRepository)
    val getFollowing = GetFollowingUseCase(socialRepository)
    val getMyFollowRequests = GetMyFollowRequestsUseCase(socialRepository)
    val acceptFollowRequest = AcceptFollowRequestUseCase(socialRepository)
    val rejectFollowRequest = RejectFollowRequestUseCase(socialRepository)

    // Feed social "Comunidad" (pestaña nueva): página del feed, publicar/borrar
    // ascensos, likes y comentarios. Patrón exacto de Social.
    val getFeedPage = com.meteomontana.android.domain.usecase.feed.GetFeedPageUseCase(feedRepository, follows)
    val getFeedPostCount = com.meteomontana.android.domain.usecase.feed.GetFeedPostCountUseCase(feedRepository, keyValueStore)
    val getFeedPost = com.meteomontana.android.domain.usecase.feed.GetFeedPostUseCase(feedRepository)
    val publishFeedPost = com.meteomontana.android.domain.usecase.feed.PublishFeedPostUseCase(feedRepository)
    val uploadFeedPhoto = com.meteomontana.android.domain.usecase.feed.UploadFeedPhotoUseCase(feedRepository)
    val deleteFeedPost = com.meteomontana.android.domain.usecase.feed.DeleteFeedPostUseCase(feedRepository)
    val removeAscentPosts = com.meteomontana.android.domain.usecase.feed.RemoveAscentPostsUseCase(feedRepository)
    val likeFeedPost = com.meteomontana.android.domain.usecase.feed.LikeFeedPostUseCase(feedRepository)
    val unlikeFeedPost = com.meteomontana.android.domain.usecase.feed.UnlikeFeedPostUseCase(feedRepository)
    val getFeedComments = com.meteomontana.android.domain.usecase.feed.GetFeedCommentsUseCase(feedRepository)
    val addFeedComment = com.meteomontana.android.domain.usecase.feed.AddFeedCommentUseCase(feedRepository)
    val deleteFeedComment = com.meteomontana.android.domain.usecase.feed.DeleteFeedCommentUseCase(feedRepository)
    val likeFeedComment = com.meteomontana.android.domain.usecase.feed.LikeFeedCommentUseCase(feedRepository)
    val unlikeFeedComment = com.meteomontana.android.domain.usecase.feed.UnlikeFeedCommentUseCase(feedRepository)

    // Mis propuestas de escuela y mis contribuciones de mejora (estado pending/
    // approved/rejected) — accesibles desde el perfil.
    val getMySubmissions = GetMySubmissionsUseCase(submissionRepository)
    val submitSchool = SubmitSchoolUseCase(submissionRepository)
    val getMyContributions = GetMyContributionsUseCase(contributionRepository)
    val submitContribution = SubmitContributionUseCase(contributionRepository)

    // Diario de escalada: entradas, stats (bloques/escuelas/grado máximo), crear/borrar.
    // Bloques de una escuela (para autocompletar el diario con vías/sectores reales).
    val getBlocks = GetBlocksUseCase(blockRepository)
    val getApproaches = com.meteomontana.android.domain.usecase.approach
        .GetApproachesUseCase(approachRepository)

    // Admin: cola de propuestas/contribuciones pendientes + aprobar/rechazar.
    val getPendingSubmissions = GetPendingSubmissionsUseCase(adminRepository)
    val getPendingContributions = GetPendingContributionsUseCase(adminRepository)
    val approveSubmission = ApproveSubmissionUseCase(adminRepository)
    val rejectSubmission = RejectSubmissionUseCase(adminRepository)
    val approveContribution = ApproveContributionUseCase(adminRepository)
    val rejectContribution = RejectContributionUseCase(adminRepository)
    // Admin avanzado (iOS): stats, logs de auditoría, push manual y edición de
    // bloques desde GESTIONAR (mover/editar/borrar reutilizando los use cases).
    val getAdminStats = GetAdminStatsUseCase(adminRepository)
    val getAdminLogs = GetAdminLogsUseCase(adminRepository)
    val sendPush = SendPushUseCase(adminRepository)
    val getPendingReports = GetPendingReportsUseCase(adminRepository)
    val resolveReport = ResolveReportUseCase(adminRepository)
    val updateBlock = UpdateBlockUseCase(blockRepository)
    val deleteBlock = DeleteBlockUseCase(blockRepository)
    // Un bloque suelto por id, para saltar directo desde el Historial de admin
    // a "MODIFICAR" (Álvaro, 2026-09-30).
    val getBlock = com.meteomontana.android.domain.usecase.blocks.GetBlockUseCase(blockRepository)
    val editSchool = com.meteomontana.android.domain.usecase.admin.EditSchoolUseCase(adminRepository)
    val backfillGradeScore = com.meteomontana.android.domain.usecase.admin.BackfillGradeScoreUseCase(adminRepository)
    // Admin: activar el asistente de IA a un usuario concreto desde su perfil.
    val getUserAssistantAccess = com.meteomontana.android.domain.usecase.admin.GetUserAssistantAccessUseCase(adminRepository)
    val setUserAssistantAccess = com.meteomontana.android.domain.usecase.admin.SetUserAssistantAccessUseCase(adminRepository)
    // Numerar piedras por sector + arreglar el orden a mano o por GPS (Álvaro, 2026-09-14).
    val reorderBlocks = ReorderBlocksUseCase(blockRepository)
    val autoReorderBlocks = AutoReorderBlocksUseCase(blockRepository)
    val rateLine = com.meteomontana.android.domain.usecase.blocks.RateLineUseCase(blockRepository)
    // Comentarios de piedras/vías por use case (regla DI: nada de blockApi directo).
    val getLineComments = com.meteomontana.android.domain.usecase.blocks.GetLineCommentsUseCase(blockRepository)
    val addLineComment = com.meteomontana.android.domain.usecase.blocks.AddLineCommentUseCase(blockRepository)
    val voteLineComment = com.meteomontana.android.domain.usecase.blocks.VoteLineCommentUseCase(blockRepository)
    val deleteLineComment = com.meteomontana.android.domain.usecase.blocks.DeleteLineCommentUseCase(blockRepository)
    // Enlaces de beta directos, varios por vía con categoría de altura (Álvaro, 2026-09-15).
    val getBetaLinks = com.meteomontana.android.domain.usecase.blocks.GetBetaLinksUseCase(blockRepository)
    val addBetaLink = com.meteomontana.android.domain.usecase.blocks.AddBetaLinkUseCase(blockRepository)
    val deleteBetaLink = com.meteomontana.android.domain.usecase.blocks.DeleteBetaLinkUseCase(blockRepository)

    val getMyJournal = GetMyJournalUseCase(journalRepository)
    val getMyJournalStats = GetMyJournalStatsUseCase(journalRepository)
    // Diario y stats de OTRO usuario (perfil público de quien sigues).
    val getUserJournal = GetUserJournalUseCase(journalRepository)
    val getUserStats = GetUserStatsUseCase(journalRepository)
    val createJournalEntry = CreateJournalEntryUseCase(journalRepository)
    val deleteJournalEntry = DeleteJournalEntryUseCase(journalRepository)
    // Nº de piedra + sector de cada vía del diario, resueltos en vivo del catálogo.
    val getJournalViaInfo =
        com.meteomontana.android.domain.usecase.journal.GetJournalViaInfoUseCase(blockRepository)


    // Caché local del catálogo (stale-while-revalidate): la lista pinta desde
    // aquí al instante y refresca desde red después. Null si no hay BD.
    val cachedSchools: CachedSchoolsRepository? = database?.let { CachedSchoolsRepository(it) }

    // Escuelas guardadas para OFFLINE (detalle + bloques + vías + forecast). La
    // lógica está en commonMain; iOS solo cachea aparte las FOTOS (ImageCache Swift).
    val savedSchools: SavedSchoolRepository? = database?.let { SavedSchoolRepository(it) }

    // Stats mensuales (mejores meses del año por escuela). Requiere BD para la
    // caché; el cálculo lo hace el backend. Null si no hay BD.
    val monthlyStats: MonthlyStatsRepository? = database?.let { MonthlyStatsRepository(it, schoolApi) }

    // Limpieza de cachés al cerrar sesión (preserva outbox y guardados offline).
    val localCacheCleaner: com.meteomontana.android.data.local.LocalCacheCleaner? =
        database?.let { com.meteomontana.android.data.local.LocalCacheCleaner(it) }

    // Quedadas (meetups): lista, detalle, crear, unirse, salir, expulsar.
    // Puerto MeetupRepository (orquesta red + caché SQLDelight para offline);
    // los use cases dependen de él, no del KtorMeetupApi concreto. Se conservan
    // las puertas `meetupCache?.let` para no cambiar la nulabilidad que Swift ya
    // consume (los que necesitan caché siguen siendo opcionales).
    private val meetupRepo: com.meteomontana.android.domain.repository.MeetupRepository =
        com.meteomontana.android.data.repository.KtorMeetupRepository(meetupApi, meetupCache, networkMonitor)
    val getMeetups: GetMeetupsUseCase? = meetupCache?.let { GetMeetupsUseCase(meetupRepo) }
    /** Lo que se manda a un chat: buscarlo y pintar su tarjeta. */
    val resolveChatCard = com.meteomontana.android.domain.chat.ResolveChatCardUseCase(schoolRepository, blockRepository, meetupRepo, forecastRepository)
    /** Uno nuevo cada vez: recuerda lo buscado mientras la hoja está abierta. */
    fun chatSendables() = com.meteomontana.android.domain.chat.ChatSendables(
        com.meteomontana.android.domain.chat.GetMyLinesUseCase(journalRepository, blockRepository), searchLines, getSchools, getTodayScores, gyms.searchBoardProblems, getMeetups
    )
    val getMeetup: GetMeetupUseCase? = meetupCache?.let { GetMeetupUseCase(meetupRepo) }
    val createMeetup: CreateMeetupUseCase? = meetupCache?.let { CreateMeetupUseCase(meetupRepo) }
    val joinMeetup: JoinMeetupUseCase? = meetupCache?.let { JoinMeetupUseCase(meetupRepo) }
    val leaveMeetup: LeaveMeetupUseCase? = meetupCache?.let { LeaveMeetupUseCase(meetupRepo) }
    val updateMeetup: UpdateMeetupUseCase? = meetupCache?.let { UpdateMeetupUseCase(meetupRepo) }
    val getMeetupByConversation = GetMeetupByConversationUseCase(meetupRepo)
    val kickMeetupMember  = KickMeetupMemberUseCase(meetupRepo)
    val reportMeetup      = ReportMeetupUseCase(meetupRepo)
    val updateMyGear      = UpdateMyGearUseCase(meetupRepo)
    val getMeetupAlert    = GetMeetupAlertUseCase(meetupRepo)
    val setMeetupAlert    = SetMeetupAlertUseCase(meetupRepo)

    // ─── Cola offline (outbox) ───────────────────────────────────────────────
    // La lógica vive en OutboxSyncService (SRP); aquí solo se instancia y se
    // exponen delegadores con la MISMA firma que Swift ya llama con `try?`.
    private val outbox: com.meteomontana.android.data.outbox.OutboxRepository? =
        database?.let { com.meteomontana.android.data.outbox.OutboxRepository(it, { authService?.currentUid() }) }
    private val outboxSync = com.meteomontana.android.data.outbox.OutboxSyncService(
        outbox = outbox,
        getServerJournal = { com.meteomontana.android.domain.usecase.journal.GetMyServerJournalUseCase(journalRepository)() },
        createJournalEntry = { createJournalEntry(it) },
        deleteJournalEntry = { deleteJournalEntry(it) },
        addFavorite = { addFavorite(it) },
        removeFavorite = { removeFavorite(it) },
        flushPendingHeight = {
            com.meteomontana.android.domain.usecase.profile.FlushPendingHeightUseCase(profileRepository, pendingHeight)()
        },
    )

    /** Propuestas que esperan conexión y aviso de que ha vuelto. */
    val queues = QueuesModule(
        outbox, networkMonitor, submitContribution, photoApi, com.meteomontana.android.data.saved.ProposalPlaces(database, blockRepository)
    )

    @Throws(Exception::class)
    suspend fun recordJournal(req: com.meteomontana.android.data.api.dto.CreateJournalRequest): Boolean = outboxSync.recordJournal(req)

    /** Desde qué día es proyecto una línea (también sin conexión); null si no lo es. */
    @Throws(Exception::class)
    suspend fun projectSince(schoolId: String, lineId: String?, viaName: String): String? =
        outboxSync.projectSince(knownJournal(), schoolId, lineId, viaName)

    /** Apunta una línea sin mirar antes si era proyecto (el asistente): si lo era, lo quita. true = ya está en el servidor. */
    @Throws(Exception::class)
    suspend fun recordAscent(req: com.meteomontana.android.data.api.dto.CreateJournalRequest): Boolean = outboxSync.recordAscent(req, knownJournal())

    /** El diario del servidor o, sin conexión, la última copia. */
    private suspend fun knownJournal(): List<com.meteomontana.android.domain.model.JournalSession> = try {
        getMyJournal()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    @Throws(Exception::class)
    suspend fun dequeueJournal(key: String): Boolean = outboxSync.dequeueJournal(key)

    @Throws(Exception::class)
    suspend fun enqueueJournalDelete(key: String) = outboxSync.enqueueJournalDelete(key)

    @Throws(Exception::class)
    suspend fun pendingJournalKeys(): Set<String> = outboxSync.pendingJournalKeys()

    @Throws(Exception::class)
    suspend fun pendingJournalKeysByStatus(status: String): Set<String> =
        outboxSync.pendingJournalKeysByStatus(status)

    @Throws(Exception::class)
    suspend fun pendingJournalDeleteKeys(): Set<String> = outboxSync.pendingJournalDeleteKeys()

    @Throws(Exception::class)
    suspend fun enqueueJournalDeleteById(id: String) = outboxSync.enqueueJournalDeleteById(id)

    @Throws(Exception::class)
    suspend fun pendingJournalDeleteIds(): Set<String> = outboxSync.pendingJournalDeleteIds()

    @Throws(Exception::class)
    suspend fun enqueueFavorite(schoolId: String, favorite: Boolean) =
        outboxSync.enqueueFavorite(schoolId, favorite)

    /**
     * SchoolScore derivado del forecast cacheado de una escuela (offline), o null.
     * Lo usa la lista iOS para pintar el score de las guardadas/visitadas sin red
     * (en vez de "—"). Se construye en Kotlin para no armar listas desde Swift.
     */
    @Throws(Exception::class)
    suspend fun cachedTodayScore(schoolId: String): com.meteomontana.android.domain.model.SchoolScore? {
        val forecast = savedSchools?.loadCachedForecast(schoolId)?.first ?: return null
        return com.meteomontana.android.domain.model.SchoolScore.fromSaved(schoolId, forecast)
    }

    @Throws(Exception::class)
    suspend fun pendingFavoriteIds(): Set<String> = outboxSync.pendingFavoriteIds()

    @Throws(Exception::class)
    suspend fun pendingFavoriteDeleteIds(): Set<String> = outboxSync.pendingFavoriteDeleteIds()

    @Throws(Exception::class)
    suspend fun flushJournalOutbox() = outboxSync.flushJournalOutbox()

    /**
     * Refresca TODAS las escuelas guardadas offline (re-descarga bloques +
     * forecast y reemplaza el snapshot), para que offline no muestre datos
     * viejos. Llamar al abrir la app y al volver a primer plano. Sin red, cada
     * escuela conserva lo guardado (no se borra).
     */
    suspend fun syncSavedSchools() {
        val repo = savedSchools ?: return
        runCatching {
            repo.syncAllSaved(
                fetchBlocks = { getBlocks(it) },
                fetchForecast = { runCatching { getForecast(it) }.getOrNull() }
            )
        }
    }
}
