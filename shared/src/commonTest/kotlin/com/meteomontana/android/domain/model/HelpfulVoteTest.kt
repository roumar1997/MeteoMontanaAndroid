package com.meteomontana.android.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class HelpfulVoteTest {
    @Test fun `tocar suma y volver a tocar quita`() {
        val liked = HelpfulVote(up = 2, down = 0, mine = 0).tapped(1)
        assertEquals(HelpfulVote(3, 0, 1), liked)
        assertEquals(HelpfulVote(2, 0, 0), liked.tapped(1))
    }

    @Test fun `lo que confirma el servidor no cuenta dos veces`() {
        assertEquals(HelpfulVote(3, 0, 1), HelpfulVote(2, 0, 0).tapped(1).to(1))
        assertEquals(HelpfulVote(3, 0, 1), HelpfulVote(2, 1, -1).to(1))
    }
}
