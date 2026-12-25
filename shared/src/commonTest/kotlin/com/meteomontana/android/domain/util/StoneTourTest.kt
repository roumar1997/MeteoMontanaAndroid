package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoneTourTest {
    @Test fun conTresFotosSeVaDeUnaEnUnaHastaElRepaso() {
        var tour = StoneTour.start(3)
        val seen = mutableListOf<Int>()
        while (tour.stage != StoneStage.REVIEW) {
            seen += tour.photo
            tour = tour.draw().advance(3)
        }
        assertEquals(listOf(0, 1, 2), seen)
        assertEquals(StoneTour(StoneStage.REVIEW, 2), tour)
    }

    @Test fun conUnaSolaFotoLoSiguienteEsRepasar() {
        val tour = StoneTour.start(1)
        assertEquals(StoneStage.PHOTO, tour.stage)
        assertEquals(TourNext.REVIEW, tour.next(1, empty = true))
        assertEquals(TourNext.REVIEW, tour.next(1, empty = false))
    }

    @Test fun unaFotoSinLineasSeSalta() {
        val tour = StoneTour.start(2)
        assertEquals(TourNext.SKIP_PHOTO, tour.next(2, empty = true))
        assertEquals(TourNext.NEXT_PHOTO, tour.next(2, empty = false))
        assertEquals(1, tour.advance(2).photo)
    }

    @Test fun sinFotosSeEntraEnElRepaso() = assertEquals(StoneStage.REVIEW, StoneTour.start(0).stage)

    @Test fun desdeElRepasoSeEntraEnUnaFotoYSeVuelveAEl() {
        val visit = StoneTour(photo = 1).select(0).lines()
        assertEquals(TourNext.REVIEW, visit.next(3, empty = false))
        assertEquals(StoneTour(StoneStage.REVIEW, 0), visit.advance(3))
        assertEquals(StoneTour(StoneStage.REVIEW, 0), visit.back())
    }

    @Test fun atrasDeshaceElCaminoYEnLaPrimeraSeSale() {
        val second = StoneTour.start(2).advance(2)
        assertEquals(second, second.draw().back())
        assertEquals(StoneTour.start(2), second.back())
        assertNull(StoneTour.start(2).back())
        assertNull(StoneTour().back())
    }

    @Test fun elBorradorVuelveALaFotoDondeSeQuedo() {
        val halfway = StoneTour.start(3).advance(3).draw()
        assertEquals(1, halfway.resumeAt)
        val back = StoneTour.resume(halfway.resumeAt, 3)
        assertEquals(1, back.photo)
        assertTrue(back.walking)
        assertEquals(StoneStage.REVIEW, StoneTour.resume(null, 3).stage, "los de antes van al repaso")
        assertEquals(0, StoneTour.resume(2, 1).photo, "faltan fotos: la ultima que haya")
        assertNull(StoneTour().lines().resumeAt)
    }
}
