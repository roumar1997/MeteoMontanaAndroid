package com.meteomontana.android.di

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.meteomontana.android.data.api.KtorBlockApi
import com.meteomontana.android.data.api.KtorContributionApi
import com.meteomontana.android.data.api.KtorFavoritesApi
import com.meteomontana.android.data.api.KtorForecastApi
import com.meteomontana.android.data.api.KtorJournalApi
import com.meteomontana.android.data.api.KtorNotificationApi
import com.meteomontana.android.data.api.KtorNoteApi
import com.meteomontana.android.data.api.KtorProfileApi
import com.meteomontana.android.data.api.KtorSchoolApi
import com.meteomontana.android.data.api.KtorSocialApi
import com.meteomontana.android.data.api.KtorSubmissionApi
import com.meteomontana.android.data.auth.FirebaseAuthService
import com.meteomontana.android.data.chat.FirebaseChatService
import com.meteomontana.android.data.chat.FirebaseSchoolChatService
import com.meteomontana.android.data.repository.KtorBlockRepository
import com.meteomontana.android.data.repository.KtorContributionRepository
import com.meteomontana.android.data.repository.KtorFavoritesRepository
import com.meteomontana.android.data.repository.KtorForecastRepository
import com.meteomontana.android.data.repository.KtorJournalRepository
import com.meteomontana.android.data.repository.KtorNotificationsRepository
import com.meteomontana.android.data.repository.KtorNoteRepository
import com.meteomontana.android.data.repository.KtorProfileRepository
import com.meteomontana.android.data.repository.KtorSchoolRepository
import com.meteomontana.android.data.repository.KtorSocialRepository
import com.meteomontana.android.data.repository.KtorSubmissionRepository
import com.meteomontana.android.data.storage.AndroidFileReader
import com.meteomontana.android.data.storage.FirebaseStoragePhotoUploader
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.SchoolChatService
import com.meteomontana.android.domain.port.FileReader
import com.meteomontana.android.domain.port.PhotoUploader
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.repository.ContributionRepository
import com.meteomontana.android.domain.repository.FavoritesRepository
import com.meteomontana.android.domain.repository.ForecastRepository
import com.meteomontana.android.domain.repository.JournalRepository
import com.meteomontana.android.domain.repository.NotificationsRepository
import com.meteomontana.android.domain.repository.NoteRepository
import com.meteomontana.android.domain.repository.ProfileRepository
import com.meteomontana.android.domain.repository.SchoolRepository
import com.meteomontana.android.domain.repository.SocialRepository
import com.meteomontana.android.domain.repository.SubmissionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    // Firebase/Android platform services — live in shared/androidMain, no @Inject
    @Provides @Singleton
    fun provideAuthService(auth: FirebaseAuth): AuthService =
        FirebaseAuthService(auth)

    @Provides @Singleton
    fun provideChatService(firestore: FirebaseFirestore, auth: FirebaseAuth): ChatService =
        FirebaseChatService(firestore, auth)

    @Provides @Singleton
    fun provideSchoolChatService(firestore: FirebaseFirestore, auth: FirebaseAuth): SchoolChatService =
        FirebaseSchoolChatService(firestore, auth)

    @Provides @Singleton
    fun providePhotoUploader(
        photoApi: com.meteomontana.android.data.api.KtorPhotoApi
    ): PhotoUploader = FirebaseStoragePhotoUploader(photoApi)

    @Provides @Singleton
    fun provideFileReader(@ApplicationContext context: Context): FileReader =
        AndroidFileReader(context)

    @Provides @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context):
        com.meteomontana.android.domain.port.NetworkMonitor =
        com.meteomontana.android.data.network.AndroidNetworkMonitor(context)

    // Ktor repositories live in commonMain without @Inject
    @Provides @Singleton
    fun provideSchoolRepository(api: KtorSchoolApi): SchoolRepository =
        KtorSchoolRepository(api)

    @Provides @Singleton
    fun provideForecastRepository(api: KtorForecastApi, @ApplicationContext context: Context): ForecastRepository =
        KtorForecastRepository(
            api,
            com.meteomontana.android.data.cache.TodayScoresCache(
                com.meteomontana.android.data.local.SharedPrefsKeyValueStore(context, "cumbre_scores")
            )
        )

    @Provides @Singleton
    fun provideBlockRepository(
        api: KtorBlockApi,
        db: com.meteomontana.db.MeteoMontanaDb
    ): BlockRepository =
        KtorBlockRepository(api, db)

    @Provides @Singleton
    fun provideNoteRepository(api: KtorNoteApi): NoteRepository =
        KtorNoteRepository(api)

    @Provides @Singleton
    fun provideSuggestionRepository(
        api: com.meteomontana.android.data.api.KtorSuggestionApi
    ): com.meteomontana.android.domain.repository.SuggestionRepository =
        com.meteomontana.android.data.repository.KtorSuggestionRepository(api)

    @Provides @Singleton
    fun provideContributionRepository(api: KtorContributionApi): ContributionRepository =
        KtorContributionRepository(api)

    @Provides @Singleton
    fun provideChatPushRepository(
        api: com.meteomontana.android.data.api.KtorChatPushApi
    ): com.meteomontana.android.domain.repository.ChatPushRepository =
        com.meteomontana.android.data.repository.KtorChatPushRepository(api)

    @Provides @Singleton
    fun provideFavoritesRepository(api: KtorFavoritesApi, db: com.meteomontana.db.MeteoMontanaDb): FavoritesRepository =
        KtorFavoritesRepository(api, com.meteomontana.android.data.cache.ServerPageCache(db))

    @Provides @Singleton
    fun provideProfileRepository(api: KtorProfileApi): ProfileRepository =
        KtorProfileRepository(api)

    @Provides @Singleton
    fun provideNotificationsRepository(api: KtorNotificationApi): NotificationsRepository =
        KtorNotificationsRepository(api)

    @Provides @Singleton
    fun provideMountainRepository(
        api: com.meteomontana.android.data.api.KtorMountainApi
    ): com.meteomontana.android.domain.repository.MountainRepository =
        com.meteomontana.android.data.repository.KtorMountainRepository(api)

    @Provides @Singleton
    fun provideRadarRepository(
        api: com.meteomontana.android.data.api.KtorRadarApi
    ): com.meteomontana.android.domain.repository.RadarRepository =
        com.meteomontana.android.data.repository.KtorRadarRepository(api)

    @Provides @Singleton
    fun provideModerationRepository(
        api: com.meteomontana.android.data.api.KtorModerationApi
    ): com.meteomontana.android.domain.repository.ModerationRepository =
        com.meteomontana.android.data.repository.KtorModerationRepository(api)

    @Provides @Singleton
    fun provideJournalRepository(api: KtorJournalApi, db: com.meteomontana.db.MeteoMontanaDb): JournalRepository =
        KtorJournalRepository(api, com.meteomontana.android.data.cache.ServerPageCache(db))

    @Provides
    @Singleton
    fun provideCommunityRepository(api: com.meteomontana.android.data.api.KtorCommunityApi):
            com.meteomontana.android.domain.repository.CommunityRepository =
        com.meteomontana.android.data.repository.KtorCommunityRepository(api)

    @Provides @Singleton
    fun provideSubmissionRepository(api: KtorSubmissionApi): SubmissionRepository =
        KtorSubmissionRepository(api)

    @Provides @Singleton
    fun provideSocialRepository(api: KtorSocialApi): SocialRepository =
        KtorSocialRepository(api)

    @Provides @Singleton
    fun provideFeedRepository(
        api: com.meteomontana.android.data.api.KtorFeedApi,
        db: com.meteomontana.db.MeteoMontanaDb,
        networkMonitor: com.meteomontana.android.domain.port.NetworkMonitor
    ): com.meteomontana.android.domain.repository.FeedRepository =
        com.meteomontana.android.data.repository.KtorFeedRepository(api, db, networkMonitor)

    @Provides @Singleton
    fun provideApproachRepository(
        api: com.meteomontana.android.data.api.KtorApproachApi
    ): com.meteomontana.android.domain.repository.ApproachRepository =
        com.meteomontana.android.data.repository.KtorApproachRepository(api)
}
