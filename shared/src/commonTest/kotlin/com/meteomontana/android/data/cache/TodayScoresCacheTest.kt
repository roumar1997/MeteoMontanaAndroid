package com.meteomontana.android.data.cache

import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.port.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TodayScoresCacheTest {
    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
    }

    private fun score(id: String) = SchoolScore(id, 80, listOf(70, 80), true)

    @Test fun returnsWhatWasSavedWithin30Minutes() {
        var t = 1_000_000L
        val cache = TodayScoresCache(MapStore()) { t }
        cache.put(listOf(score("a")))
        t += TodayScoresCache.TTL_MILLIS - 1
        assertEquals(setOf("a"), cache.fresh(listOf("a", "b")).keys)
    }

    @Test fun expiresAfter30Minutes() {
        var t = 1_000_000L
        val cache = TodayScoresCache(MapStore()) { t }
        cache.put(listOf(score("a")))
        t += TodayScoresCache.TTL_MILLIS + 1
        assertTrue(cache.fresh(listOf("a")).isEmpty())
    }

    @Test fun expiresWhenTheHourChanges() {
        var t = TodayScoresCache.HOUR_MILLIS - 1_000
        val cache = TodayScoresCache(MapStore()) { t }
        cache.put(listOf(score("a")))
        t += 2_000
        assertTrue(cache.fresh(listOf("a")).isEmpty())
    }

    @Test fun survivesReopeningTheApp() {
        val store = MapStore()
        TodayScoresCache(store) { 5L }.put(listOf(score("a")))
        assertEquals(80, TodayScoresCache(store) { 6L }.fresh(listOf("a"))["a"]?.todayScore)
    }

    @Test fun clearForgetsEverything() {
        val cache = TodayScoresCache(MapStore()) { 5L }
        cache.put(listOf(score("a")))
        cache.clear()
        assertTrue(cache.fresh(listOf("a")).isEmpty())
    }
}
