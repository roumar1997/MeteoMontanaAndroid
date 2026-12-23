package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaceChatLogTest {
    private val store = object : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
    }
    private val log = PlaceChatLog(store)
    private val school = PresencePlace.School("zarzalejo")
    private val gym = PresencePlace.Gym(7)

    @Test fun theLastOneJoinedGoesFirstAndIsNotRepeated() {
        log.join(school, "Zarzalejo", 1); log.join(gym, "Sputnik\tLas Rozas", 2); log.join(school, "Zarzalejo", 3)
        assertEquals(listOf(PlaceChat(school, "Zarzalejo", 3), PlaceChat(gym, "Sputnik Las Rozas", 2)), log.all())
    }

    @Test fun readingAChatYouAreNotInDoesNotAddIt() {
        log.read(school, 5)
        assertEquals(emptyList(), log.all())
    }

    @Test fun leavingRemovesOnlyThatOne() {
        log.join(school, "Z", 1); log.join(gym, "S", 1); log.leave(gym)
        assertEquals(listOf(school), log.all().map { it.place })
    }

    @Test fun chatIdsGoBothWays() {
        listOf(school, gym, PresencePlace.School("gym-club")).forEach { assertEquals(it, PresencePlace.ofChatId(it.chatId)) }
    }
}
