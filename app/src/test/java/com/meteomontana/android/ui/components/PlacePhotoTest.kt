package com.meteomontana.android.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacePhotoTest {
    private val story = Size(360f, 640f)
    private val landscape = Size(1600f, 1200f)

    @Test fun fillsTheCardAndMovesTowardsTheLine() {
        val place = placePhoto(landscape, story, 0f, listOf(Offset(0.7f, 0.2f), Offset(0.75f, 0.8f)), whole = false)
        assertFalse(place.whole)
        assertEquals(640f, place.rect.height, 0.1f)
        val x = place.rect.left + 0.725f * place.rect.width
        assertEquals(180f, x, 0.5f)
    }

    @Test fun neverLeavesAGapAtTheEdge() {
        val place = placePhoto(landscape, story, 0f, listOf(Offset(0.99f, 0.5f)), whole = false)
        assertTrue(place.rect.left <= 0f && place.rect.right >= 360f - 0.1f)
    }

    @Test fun aTraverseThatWouldBeCutShowsTheWholePhoto() {
        val place = placePhoto(landscape, story, 150f, listOf(Offset(0.05f, 0.5f), Offset(0.95f, 0.5f)), whole = false)
        assertTrue(place.whole)
        assertEquals(360f, place.rect.width, 0.1f)
        assertTrue(place.rect.bottom <= 490f)
    }
}
