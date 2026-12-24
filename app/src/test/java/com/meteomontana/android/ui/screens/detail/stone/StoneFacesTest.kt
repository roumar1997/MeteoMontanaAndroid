package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.domain.model.VideoPlatform
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockFace
import com.meteomontana.android.domain.model.BlockLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoneFacesTest {
    private fun line(id: String) = BlockLine(id = id, name = id, grade = "6a", startType = null, linePath = null, sortOrder = 0)
    private fun stone(vararg faces: BlockFace) =
        Block(id = "b", schoolId = "s", type = "BLOCK", name = "1", lat = 0.0, lon = 0.0, photoPath = null, description = null, createdByUid = "", createdAt = "", lines = faces.flatMap { it.lines }, faces = faces.toList())

    private val two = stone(BlockFace("b.jpg", 1, listOf(line("c"))), BlockFace("a.jpg", 0, listOf(line("a"), line("b"))))

    @Test fun numbersGoOnFromOnePhotoToTheNext() {
        assertEquals(listOf("a" to 1, "b" to 2, "c" to 3), stoneFaces(two).flatMap { it.lines }.map { it.line.id to it.number })
        assertEquals(listOf("1–2", "3"), stoneFaces(two).photos().map { it.numbers })
    }

    @Test fun positionStartsAgainInEachPhoto() = assertEquals(listOf(0, 1, 0), stoneFaces(two).flatMap { it.lines }.map { it.indexInFace })

    @Test fun pageOfALineSkipsWhatHasNoPhoto() {
        val faces = stoneFaces(stone(BlockFace(null, 0, listOf(line("x"))), BlockFace("a.jpg", 1, listOf(line("a")))))
        assertEquals(0, faces.pageOf("a"))
        assertNull(faces.pageOf("x"))
        assertNull(faces.pageOf(null))
    }

    @Test fun videoPlatformComesFromTheAddressNotFromTheText() {
        assertEquals(VideoPlatform.INSTAGRAM, VideoPlatform.of("https://www.instagram.com/reel/abc/"))
        assertEquals(VideoPlatform.YOUTUBE, VideoPlatform.of("https://youtu.be/abc"))
        assertEquals(VideoPlatform.YOUTUBE, VideoPlatform.of("https://m.youtube.com/watch?v=1"))
        assertEquals(VideoPlatform.OTHER, VideoPlatform.of("https://vimeo.com/?from=youtube.com"))
        assertEquals(VideoPlatform.OTHER, VideoPlatform.of("no es un enlace"))
    }

    @Test fun onlyWebAddressesAreVideos() {
        assertTrue(VideoPlatform.isLink(" https://youtu.be/abc "))
        assertFalse(VideoPlatform.isLink("youtu.be/abc"))
        assertFalse(VideoPlatform.isLink("https://"))
        assertFalse(VideoPlatform.isLink("https://youtu.be/abc y más texto"))
    }
}
