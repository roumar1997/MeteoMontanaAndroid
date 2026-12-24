package com.meteomontana.android.di

import com.meteomontana.android.data.api.KtorGymPresenceApi
import com.meteomontana.android.data.api.KtorSchoolPresenceApi
import com.meteomontana.android.data.repository.KtorPlacePresenceRepository
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.usecase.presence.ClearPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacesWithPeopleUseCase
import com.meteomontana.android.domain.usecase.presence.MarkPlacePresenceUseCase
import io.ktor.client.HttpClient

/** «Aquí» en escuelas y rocódromos, y los chats de sitio en los que se ha entrado. La mitad de iOS del módulo de Hilt. */
class PlacePresenceModule(httpClient: HttpClient, store: KeyValueStore?) {
    private val repo = KtorPlacePresenceRepository(KtorSchoolPresenceApi(httpClient), KtorGymPresenceApi(httpClient))
    val get = GetPlacePresenceUseCase(repo)
    val mark = MarkPlacePresenceUseCase(repo)
    val clear = ClearPlacePresenceUseCase(repo)
    val placesWithPeople = GetPlacesWithPeopleUseCase(repo)
    val chatLog: PlaceChatLog? = store?.let { PlaceChatLog(it) }
}
