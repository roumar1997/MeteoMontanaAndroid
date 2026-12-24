package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class MeetupShareTextTest {
    @Test fun saysWhatWhereAndWhen() = assertEquals(
        "🧗 Te invito a la quedada *Domingo de bloque* en Zarzalejo (dom 27 dic)\n👉 Únete desde aquí:\nhttps://x/q/1",
        MeetupShareText.of("Domingo de bloque", "Zarzalejo", listOf("2026-12-27"), "https://x/q/1", "es")
    )

    @Test fun doesNotRepeatWhatTheNameAlreadySays() = assertEquals(
        "🧗 Te invito a la *quedada en Sputnik Las Rozas* (sáb 26 dic, dom 27 dic)\n👉 Búscala en Cumbre (pestaña Quedadas)",
        MeetupShareText.of("Quedada en Sputnik Las Rozas", "Sputnik Las Rozas", listOf("2026-12-26", "2026-12-27"), null, "es")
    )

    @Test fun inEnglish() = assertEquals(
        "🧗 Join me at the meetup *Sunday* at Zarzalejo (Sun, Dec 27)\n👉 Join from here:\nL",
        MeetupShareText.of("Sunday", "Zarzalejo", listOf("2026-12-27"), "L", "en")
    )
}
