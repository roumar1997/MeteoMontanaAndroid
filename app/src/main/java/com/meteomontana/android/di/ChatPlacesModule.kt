package com.meteomontana.android.di

import android.content.Context
import com.meteomontana.android.data.api.KtorGymPresenceApi
import com.meteomontana.android.data.api.KtorSchoolPresenceApi
import com.meteomontana.android.data.local.SharedPrefsKeyValueStore
import com.meteomontana.android.data.repository.KtorPlacePresenceRepository
import com.meteomontana.android.domain.chat.GetMyLinesUseCase
import com.meteomontana.android.domain.chat.ChatSendables
import com.meteomontana.android.domain.usecase.gym.SearchBoardProblemsUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolsUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.chat.ResolveChatCardUseCase
import com.meteomontana.android.domain.repository.BlockRepository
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

    @Provides
    fun provideResolveChatCard(schools: SchoolRepository, blocks: BlockRepository, meetups: MeetupRepository, forecast: ForecastRepository) =
        ResolveChatCardUseCase(schools, blocks, meetups, forecast)

    @Provides fun provideGetMyLines(journal: JournalRepository, blocks: BlockRepository) = GetMyLinesUseCase(journal, blocks)

    @Provides fun provideChatSendables(
        lines: GetMyLinesUseCase, searchLines: SearchLinesUseCase, schools: GetSchoolsUseCase, scores: GetTodayScoresUseCase, boards: SearchBoardProblemsUseCase, meetups: GetMeetupsUseCase
    ) = ChatSendables(lines, searchLines, schools, scores, boards, meetups)
}
