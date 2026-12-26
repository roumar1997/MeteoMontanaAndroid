package com.meteomontana.android.di

import android.content.Context
import com.meteomontana.android.data.local.DatabaseFactory
import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.data.api.KtorSchoolApi
import com.meteomontana.android.data.stats.MonthlyStatsRepository
import com.meteomontana.db.MeteoMontanaDb
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocalModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): MeteoMontanaDb =
        DatabaseFactory(ctx).create()

    @Provides @Singleton
    fun provideMonthlyStatsRepository(
        db: MeteoMontanaDb,
        api: KtorSchoolApi
    ): MonthlyStatsRepository = MonthlyStatsRepository(db, api)

    @Provides @Singleton
    fun provideSavedSchoolRepository(db: MeteoMontanaDb): SavedSchoolRepository =
        SavedSchoolRepository(db)

    @Provides @Singleton
    fun provideCachedSchoolsRepository(db: MeteoMontanaDb): CachedSchoolsRepository =
        CachedSchoolsRepository(db)

    @Provides @Singleton
    fun provideLocalCacheCleaner(db: MeteoMontanaDb): com.meteomontana.android.data.local.LocalCacheCleaner =
        com.meteomontana.android.data.local.LocalCacheCleaner(db)

    @Provides @Singleton
    fun provideOfflineTileManager(@ApplicationContext ctx: Context):
        com.meteomontana.android.data.map.OfflineTileManager =
        com.meteomontana.android.data.map.OfflineTileManager(ctx)

    /** Fotos de las escuelas guardadas, para verlas sin cobertura (iOS ya lo
     *  tenía con ImageCache; Android se fiaba de la caché de Coil, que el
     *  sistema borra cuando le hace falta espacio). */
    @Provides @Singleton
    fun provideCacheFotosOffline(@ApplicationContext ctx: Context):
        com.meteomontana.android.data.photos.CacheFotosOffline =
        com.meteomontana.android.data.photos.CacheFotosOffline(ctx)

    @Provides @Singleton
    fun provideOutboxRepository(db: MeteoMontanaDb, auth: com.meteomontana.android.data.auth.AuthManager):
        com.meteomontana.android.data.outbox.OutboxRepository =
        com.meteomontana.android.data.outbox.OutboxRepository(db, auth::currentUid)

    /** Una sola para toda la app: es lo que impide mandar dos veces lo mismo. */
    @Provides @Singleton
    fun provideContributionQueue(
        outbox: com.meteomontana.android.data.outbox.OutboxRepository,
        photos: com.meteomontana.android.data.outbox.OutboxPhotos,
        network: com.meteomontana.android.domain.port.NetworkMonitor,
        submit: com.meteomontana.android.domain.usecase.contributions.SubmitContributionUseCase,
        uploader: com.meteomontana.android.domain.port.PhotoUploader,
        @ApplicationContext ctx: Context
    ): com.meteomontana.android.data.outbox.ContributionQueue = com.meteomontana.android.data.outbox.ContributionQueue(
        outbox, photos, online = { network.isOnline.value },
        submit = { schoolId, request -> submit(schoolId, request) },
        upload = { bytes, schoolId -> uploader.uploadBoulderPhoto(bytes, "image/jpeg", schoolId) },
        drafts = com.meteomontana.android.ui.screens.detail.PhoneDrafts(ctx)
    )

    /** Una sola también: el orden entre quitar y volver a apuntar depende de ella. */
    @Provides @Singleton
    fun provideJournalOutbox(
        outbox: com.meteomontana.android.data.outbox.OutboxRepository,
        network: com.meteomontana.android.domain.port.NetworkMonitor,
        getServerJournal: com.meteomontana.android.domain.usecase.journal.GetMyServerJournalUseCase,
        create: com.meteomontana.android.domain.usecase.journal.CreateJournalEntryUseCase,
        delete: com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
    ): com.meteomontana.android.data.outbox.JournalOutbox = com.meteomontana.android.data.outbox.JournalOutbox(
        outbox, getServerJournal = { getServerJournal() }, create = { create(it) }, delete = { delete(it) }, online = { network.isOnline.value }
    )

    @Provides @Singleton
    fun provideProposalPlaces(db: MeteoMontanaDb, blocks: com.meteomontana.android.domain.repository.BlockRepository):
        com.meteomontana.android.data.saved.ProposalPlaces = com.meteomontana.android.data.saved.ProposalPlaces(db, blocks)

    @Provides fun provideJournalDoneStore(accounts: com.meteomontana.android.data.local.AccountStores) = accounts.done

    @Provides fun provideJournalProjectStore(accounts: com.meteomontana.android.data.local.AccountStores) = accounts.projects

    @Provides @Singleton
    fun provideCatalogEtagStore(@ApplicationContext ctx: Context):
        com.meteomontana.android.data.local.CatalogEtagStore =
        com.meteomontana.android.data.local.CatalogEtagStore(ctx)

    @Provides @Singleton
    fun provideProfileCache(@ApplicationContext ctx: Context):
        com.meteomontana.android.data.local.ProfileCache =
        com.meteomontana.android.data.local.ProfileCache(ctx)

    @Provides @Singleton
    fun provideMeetupCacheRepository(db: MeteoMontanaDb):
        com.meteomontana.android.data.saved.MeetupCacheRepository =
        com.meteomontana.android.data.saved.MeetupCacheRepository(db)

    @Provides
    fun providePushTokens(impl: com.meteomontana.android.push.FirebasePushTokens): com.meteomontana.android.data.push.PushTokens = impl

    // LocationProvider: interfaz en shared/commonMain, impl Android (FusedLocation).
    @Provides @Singleton
    fun provideLocationProvider(
        impl: com.meteomontana.android.data.location.AndroidLocationProvider
    ): com.meteomontana.android.domain.port.LocationProvider = impl
}
