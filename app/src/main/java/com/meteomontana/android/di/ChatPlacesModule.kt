package com.meteomontana.android.di

import android.content.Context
import com.meteomontana.android.data.api.KtorChatMuteApi
import com.meteomontana.android.data.api.KtorGymPresenceApi
import com.meteomontana.android.data.api.KtorModerationApi
import com.meteomontana.android.data.api.KtorSchoolPresenceApi
import com.meteomontana.android.data.local.SharedPrefsKeyValueStore
import com.meteomontana.android.data.repository.KtorBlockedPeopleRepository
import com.meteomontana.android.data.repository.KtorChatMuteRepository
import com.meteomontana.android.data.repository.KtorPlacePresenceRepository
import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.data.saved.ProfileCacheRepository
import com.meteomontana.android.domain.chat.ChatDirectory
import com.meteomontana.android.domain.chat.ChatInbox
import com.meteomontana.android.domain.chat.ChatMutes
import com.meteomontana.android.domain.chat.ChatSender
import com.meteomontana.android.domain.chat.GetMyLinesUseCase
import com.meteomontana.android.domain.chat.ChatSendables
import com.meteomontana.android.domain.usecase.gym.SearchBoardProblemsUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolsUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase
import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import com.meteomontana.db.MeteoMontanaDb
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.chat.ResolveChatCardUseCase
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.repository.ChatPushRepository
import com.meteomontana.android.domain.repository.ForecastRepository
import com.meteomontana.android.domain.repository.JournalRepository
import com.meteomontana.android.domain.repository.MeetupRepository
import com.meteomontana.android.domain.repository.PlacePresenceRepository
import com.meteomontana.android.domain.repository.SchoolRepository
import com.meteomontana.android.domain.usecase.presence.ClearPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacesWithPeopleUseCase
import com.meteomontana.android.domain.usecase.presence.MarkPlacePresenceUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton

/** «Aquí» en escuelas y rocódromos, sus chats y las cosas que se mandan en ellos. */
@Module
@InstallIn(SingletonComponent::class)
object ChatPlacesModule {

    @Provides @Singleton
    fun providePlacePresenceRepository(client: HttpClient): PlacePresenceRepository =
        KtorPlacePresenceRepository(KtorSchoolPresenceApi(client), KtorGymPresenceApi(client))

    @Provides fun provideGetPlacePresence(repo: PlacePresenceRepository) = GetPlacePresenceUseCase(repo)
    @Provides fun provideMarkPlacePresence(repo: PlacePresenceRepository) = MarkPlacePresenceUseCase(repo)
    @Provides fun provideClearPlacePresence(repo: PlacePresenceRepository) = ClearPlacePresenceUseCase(repo)
    @Provides fun provideGetPlacesWithPeople(repo: PlacePresenceRepository) = GetPlacesWithPeopleUseCase(repo)

    @Provides @Singleton
    fun providePlaceChatLog(@ApplicationContext context: Context) = PlaceChatLog(SharedPrefsKeyValueStore(context, "cumbre_place_chats"))

    /** El fichero de siempre: de ahí salen los silenciados por versiones anteriores. */
    @Provides @Singleton
    fun provideChatMutes(@ApplicationContext context: Context, client: HttpClient, auth: AuthService) =
        ChatMutes(SharedPrefsKeyValueStore(context, "muted_chats"), KtorChatMuteRepository(KtorChatMuteApi(client))) { auth.currentUid() }

    @Provides @Singleton
    fun provideBlockedPeople(@ApplicationContext context: Context, api: KtorModerationApi, auth: AuthService) =
        BlockedPeople(SharedPrefsKeyValueStore(context, "blocked_people"), KtorBlockedPeopleRepository(api)) { auth.currentUid() }

    @Provides @Singleton
    fun provideChatInbox(chat: ChatService, blocked: BlockedPeople) = ChatInbox(chat, blocked)

    /** Una por pantalla: así una foto de perfil nueva se ve al volver a entrar. */
    @Provides
    fun provideChatDirectory(db: MeteoMontanaDb, profile: GetPublicProfileUseCase) = ChatDirectory(ProfileCacheRepository(db)) { profile(it) }

    @Provides @Singleton
    fun provideChatSender(chat: ChatService, push: ChatPushRepository) = ChatSender(chat, push)

    @Provides
    fun provideResolveChatCard(schools: SchoolRepository, blocks: BlockRepository, meetups: MeetupRepository, forecast: ForecastRepository) =
        ResolveChatCardUseCase(schools, blocks, meetups, forecast)

    @Provides fun provideGetMyLines(journal: JournalRepository, blocks: BlockRepository) = GetMyLinesUseCase(journal, blocks)

    @Provides fun provideChatSendables(
        lines: GetMyLinesUseCase, searchLines: SearchLinesUseCase, schools: GetSchoolsUseCase, scores: GetTodayScoresUseCase, boards: SearchBoardProblemsUseCase, meetups: GetMeetupsUseCase
    ) = ChatSendables(lines, searchLines, schools, scores, boards, meetups)
}
