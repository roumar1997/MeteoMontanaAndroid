package com.meteomontana.android.domain.util

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindFieldTest {

    /** Lo que se mueven de media las estelas que siguen vivas entre el punto más viejo y el más nuevo. */
    private fun drift(fromDegrees: Double): Pair<Float, Float> {
        val f = WindField(400f, 800f, 20.0)
        repeat(40) { f.step(33f, fromDegrees, it * 33.0) }
        val alive = (0 until f.count).filter { f.size(it) > 3 }
        assertTrue(alive.isNotEmpty())
        return alive.map { f.trailX(it, f.size(it) - 1) - f.trailX(it, 0) }.average().toFloat() to
            alive.map { f.trailY(it, f.size(it) - 1) - f.trailY(it, 0) }.average().toFloat()
    }

    @Test fun north_wind_goes_down_the_screen() {
        val (dx, dy) = drift(0.0)
        assertTrue(dy > 0 && dy > kotlin.math.abs(dx))
    }

    @Test fun west_wind_goes_to_the_right() {
        val (dx, dy) = drift(270.0)
        assertTrue(dx > 0 && dx > kotlin.math.abs(dy))
    }

    @Test fun trails_never_grow_past_their_limit() {
        val f = WindField(400f, 800f, 60.0)
        repeat(200) { f.step(33f, 45.0, it * 33.0) }
        assertTrue((0 until f.count).all { f.size(it) <= WindField.TRAIL && f.strength(it) in 0f..1f })
    }

    @Test fun more_wind_more_trails() {
        assertEquals(58, WindField(1f, 1f, 0.0).count)
        assertTrue(WindField(1f, 1f, 50.0).count > WindField(1f, 1f, 10.0).count)
    }

    private fun grown() = WindField(400f, 800f, 20.0).also { f -> repeat(40) { n -> f.step(33f, 0.0, n * 33.0) } }
    private fun WindField.trails() = (0 until count).map { i -> (0 until size(i)).map { trailX(i, it) to trailY(i, it) } }

    @Test fun moving_the_map_moves_every_trail_with_the_ground() {
        val f = grown()
        val before = f.trails()
        assertTrue(f.follow(f.nearX + 30f, f.nearY - 12f, f.farX + 30f, f.farY - 12f))
        before.flatten().zip(f.trails().flatten()).forEach { (old, now) ->
            assertEquals(old.first + 30f, now.first, 0.01f)
            assertEquals(old.second - 12f, now.second, 0.01f)
        }
    }

    @Test fun zooming_in_spreads_them_from_the_middle_of_the_screen() {
        val f = grown()
        val before = f.trails()
        // Al doble y sin mover el centro (200, 400).
        assertTrue(f.follow(0f, 0f, 400f, 800f))
        before.flatten().zip(f.trails().flatten()).forEach { (old, now) ->
            assertEquals((old.first - 200f) * 2 + 200f, now.first, 0.05f)
            assertEquals((old.second - 400f) * 2 + 400f, now.second, 0.05f)
        }
    }

    @Test fun a_still_map_and_a_broken_projection_change_nothing() {
        val f = grown()
        val before = f.trails()
        assertTrue(!f.follow(f.nearX + 0.1f, f.nearY, f.farX + 0.1f, f.farY))
        assertTrue(!f.follow(Float.NaN, 0f, Float.NaN, 0f))
        assertEquals(before, f.trails())
    }

    @Test
    fun segments_come_grouped_by_shade_and_fill_exactly_what_they_say() {
        val field = WindField(390f, 800f, 25.0)
        var data = FloatArray(0)
        repeat(60) { data = field.frame(28f, 0.0, it * 28.0, 5) }
        val counts = (0 until 5).map { data[it].toInt() }
        val expected = (0 until field.count).filter { field.strength(it) > 0f }.sumOf { field.size(it) }
        assertEquals(expected, counts.sum())
        assertTrue(counts.sum() > 0 && 5 + counts.sum() * 4 <= data.size)
        // Cada tramo es corto: si el reparto se descuadrara, uniría puntos de estelas distintas.
        for (n in 0 until counts.sum()) {
            val at = 5 + n * 4
            assertTrue(hypot(data[at + 2] - data[at], data[at + 3] - data[at + 1]) < 20f)
        }
    }
}
