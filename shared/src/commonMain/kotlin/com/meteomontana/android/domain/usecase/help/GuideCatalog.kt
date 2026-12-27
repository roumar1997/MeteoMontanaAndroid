package com.meteomontana.android.domain.usecase.help

/** Un punto de una guía: qué elemento de la pantalla se señala (`target`, lo registra la UI) y qué se cuenta de él. */
data class GuideStep(val target: String, val title: String, val body: String)

/** Recorrido corto de UNA pantalla (o de una pestaña). La clave coincide con la de la ayuda de texto cuando existe. */
data class Guide(val key: String, val steps: List<GuideStep>)

/**
 * Guías por pantalla ("¿Te enseño esta pantalla?"): máximo [MAX_STEPS] puntos cada una, ES y EN. Viven aquí (no en cada
 * app) para que iOS y Android cuenten lo mismo con las mismas palabras. La UI solo tiene que registrar cada `target`
 * (siempre con el prefijo `<clave>.`).
 *
 * Regla para elegir los puntos de una pantalla: 1) lo que más se usa, 2) lo que está escondido y nadie descubriría,
 * 3) lo que suele confundir. Si hay más de 3, se quita alguno: una guía larga es otro tour que nadie lee.
 *
 * La ficha de escuela tiene una guía general (`detail`) y una por pestaña (`detail_map`, `detail_blocks`,
 * `detail_weather`, `detail_notes`).
 */
object GuideCatalog {

    const val MAX_STEPS = 3

    /** Claves de todas las guías (para tests y para saber qué pantallas tienen guía). */
    val KEYS: List<String> = listOf(
        "schools", "detail", "detail_map", "detail_blocks", "detail_weather", "detail_notes", "detail_stone", "ascent",
        "weather", "community", "meetups", "profile",
        // Panel de administración: solo existe en iOS.
        "admin", "proposals", "proposal"
    )

    /** `lang`: "es" o "en" (cualquier otro valor cae a español). `null` si esa pantalla no tiene guía. */
    fun byKey(key: String, lang: String): Guide? = byKey(key, lang, emptySet())

    /**
     * Igual, quitando los puntos cuyo `target` está en [hidden]: lo usa la app que todavía NO tiene esa función (p. ej.
     * la cámara de «¿qué piedra es esta?» llega antes a iOS), para no señalar un botón que no existe.
     */
    fun byKey(key: String, lang: String, hidden: Set<String>): Guide? {
        val steps = ((if (lang.lowercase().startsWith("en")) EN else ES)[key] ?: return null)
            .filterNot { it.target in hidden }
        return if (steps.isEmpty()) null else Guide(key, steps)
    }

    private val ES: Map<String, List<GuideStep>> = mapOf(
        "admin" to listOf(
            GuideStep("admin.strip", "Lo que espera respuesta",
                "Cada tarjeta es una propuesta. Tócala para revisarla."),
            GuideStep("admin.tiles", "El resto por revisar",
                "Denuncias, sugerencias y cambios de rocódromos. En terracota, lo que tiene algo pendiente."),
            GuideStep("admin.people", "Quién entra",
                "Cambia entre hoy, 7 días, 30 días y 3 meses. Pasa el dedo por la línea y abajo salen las personas.")
        ),
        "proposals" to listOf(
            GuideStep("proposals.tabs", "Tres listas",
                "Lo pendiente, lo aprobado y lo rechazado. Todo se abre igual que cuando lo revisaste."),
            GuideStep("proposals.kinds", "Por tipo",
                "Piedras, cambios, movimientos, sectores, parkings o escuelas.")
        ),
        "proposal" to listOf(
            GuideStep("proposal.compare", "Antes y ahora",
                "Mira cómo estaba, cómo queda o las dos cosas a la vez. Toca la foto para verla en grande."),
            GuideStep("proposal.changes", "Qué cambia",
                "Y debajo, lo que se queda igual."),
            GuideStep("proposal.decide", "Decide",
                "Rechaza con un motivo, edítala tú o apruébala.")
        ),
        "schools" to listOf(
            GuideStep("schools.score", "La nota de hoy",
                "Este número (0–100) dice si hoy se puede escalar en esa escuela. Cuanto más alto y más verde, mejor."),
            GuideStep("schools.filters", "Afina la lista",
                "Elige distancia, roca y estilo. Con «Hoy» marcas hasta 5 días para comparar un tramo y ver dónde llueve."),
            GuideStep("schools.map", "Todo en un mapa",
                "Está siempre detrás de la lista. Aquí lo ves entero, con cada escuela del color de su nota.")
        ),
        "detail" to listOf(
            GuideStep("detail.hoy", "Hoy, de un vistazo",
                "Sí o no, la nota y el estado de la roca. Tócala para ver las próximas 16 horas y por qué sale esa nota."),
            GuideStep("detail.tabs", "Cuatro pestañas",
                "El mapa con sectores, parkings y piedras; la guía, para buscar por grado, sector o beta; el tiempo de los próximos días, y las notas de la comunidad."),
            GuideStep("detail.photo", "¿Qué piedra es esta?",
                "Haz una foto a una piedra (o elige una de la galería) y te digo cuál de esta escuela es. También desde casa, con fotos sin ubicación.")
        ),
        "detail_map" to listOf(
            GuideStep("detail_map.places", "Sectores y parkings",
                "S = sector, P = parking. Toca uno y el mapa vuela hasta él."),
            GuideStep("detail_map.orientation", "Orientación",
                "Filtra las piedras por hacia dónde miran, para buscar sol o sombra."),
            GuideStep("detail_map.propose", "¿Falta algo o está mal?",
                "Añade una piedra, un parking o un sector, o toca en el mapa lo que haya que corregir. Se revisa antes de publicarlo y funciona sin cobertura.")
        ),
        "detail_blocks" to listOf(
            GuideStep("detail_blocks.search", "Busca por nombre",
                "Escribe el nombre de un bloque, una vía, una piedra o un sector."),
            GuideStep("detail_blocks.filters", "Grado y beta",
                "Uno o varios grados, y los ascensos con vídeo de beta de gente de más o de menos de 1,70."),
            GuideStep("detail_blocks.podium", "Las más repetidas",
                "El podio son los 3 ascensos que más gente ha hecho. Debajo, el resto por sectores: toca un sector para abrirlo.")
        ),
        "detail_stone" to listOf(
            GuideStep("detail_stone.photo", "La foto y sus líneas",
                "La que miras sale gruesa. Toca el nombre de otra para cambiar. Amplía con dos dedos."),
            GuideStep("detail_stone.done", "Hecho y grado",
                "Toca el círculo y queda en tu diario. Toca la pastilla del grado para votar otro."),
            GuideStep("detail_stone.tools", "Estrellas, vídeos y más",
                "Valora, mira la beta, comenta, guárdalo como proyecto o comparte solo esa línea.")
        ),
        "ascent" to listOf(
            GuideStep("ascent.how", "¿Cómo te salió?",
                "A vista, al flash o en cuántos intentos. Es opcional."),
            GuideStep("ascent.grade", "Tu opinión del grado",
                "Toca solo si te parece otro. Si dudas entre dos seguidos, toca los dos."),
            GuideStep("ascent.share", "El feed",
                "Apagado, solo queda en tu diario. Encendido, sale también en el feed. Recuerda lo último que elegiste.")
        ),
        "detail_weather" to listOf(
            GuideStep("detail_weather.heat", "El día de un vistazo",
                "La barra de colores va hora a hora: verde, se puede escalar; rojo, mejor no."),
            GuideStep("detail_weather.now", "Ahora mismo",
                "Humedad, viento, lluvia de las últimas 24 horas y nubes."),
            GuideStep("detail_weather.days", "Los próximos días",
                "Toca un día para ver su detalle hora a hora.")
        ),
        "detail_notes" to listOf(
            GuideStep("detail_notes.order", "Las más útiles primero",
                "Ordena las notas por me gusta. Toca el corazón en las que te sirvan."),
            GuideStep("detail_notes.write", "Aporta tu nota",
                "Cuenta lo que sepas de la escuela (acceso, parking, restricciones) y añade una foto si quieres.")
        ),
        "weather" to listOf(
            GuideStep("weather.toggle", "Tiempo y radar",
                "Tiempo es la previsión para escalar; Radar, la lluvia de hoy y de ayer sobre el mapa."),
            GuideStep("weather.chips", "Tu sitio o tus favoritas",
                "Tu ubicación y tus escuelas favoritas. También puedes tocar cualquier escuela del mapa.")
        ),
        "community" to listOf(
            GuideStep("community.tabs", "Tres vistas",
                "Explorar: todo el mundo. Siguiendo: solo la gente que sigues. Mías: lo que has publicado. Con «Mostrar todo» eliges si quieres ver ascensos o piedras nuevas."),
            GuideStep("community.ranking", "Quién más aporta",
                "El trofeo abre la clasificación de quienes más piedras y vías añaden, de siempre o por meses."),
            GuideStep("community.post", "Reacciona y abre la piedra",
                "Toca el corazón o el bocadillo para reaccionar, y la foto o el nombre del ascenso para abrir su piedra en la escuela.")
        ),
        "meetups" to listOf(
            GuideStep("meetups.create", "Crea una quedada",
                "Con «+ Crear» eliges sitio, días y quién puede ir, y la gente se apunta."),
            GuideStep("meetups.alert", "Alertas",
                "La campana te avisa cuando alguien crea una quedada en los días, la escuela o la distancia que te interesan."),
            GuideStep("meetups.filters", "Filtra",
                "El botón de filtros deja solo las quedadas de ciertos días, distancia o tipo de grupo, y se guardan para la próxima vez.")
        ),
        "profile" to listOf(
            GuideStep("profile.diary", "Tu diario",
                "Toca «Bloques», «Vías» o «Escuelas» para ver lo que has hecho. El grado máximo se calcula solo."),
            GuideStep("profile.stats", "Tus estadísticas",
                "Tu pirámide de grados, tu objetivo del año, tus logros y cuánto has escalado cada mes."),
            GuideStep("profile.follows", "Seguidores",
                "Toca Seguidores o Siguiendo para ver y gestionar a la gente que sigues.")
        )
    )

    private val EN: Map<String, List<GuideStep>> = mapOf(
        "admin" to listOf(
            GuideStep("admin.strip", "Waiting for an answer",
                "Each card is a proposal. Tap it to review it."),
            GuideStep("admin.tiles", "Everything else to review",
                "Reports, suggestions and gym changes. Terracotta means something is pending."),
            GuideStep("admin.people", "Who comes in",
                "Switch between today, 7 days, 30 days and 3 months. Drag along the line and the people show up below.")
        ),
        "proposals" to listOf(
            GuideStep("proposals.tabs", "Three lists",
                "Pending, approved and rejected. Everything opens just as it did when you reviewed it."),
            GuideStep("proposals.kinds", "By type",
                "Boulders, changes, moves, sectors, parkings or crags.")
        ),
        "proposal" to listOf(
            GuideStep("proposal.compare", "Before and now",
                "See how it was, how it ends up, or both at once. Tap the photo to enlarge it."),
            GuideStep("proposal.changes", "What changes",
                "And below, what stays the same."),
            GuideStep("proposal.decide", "Decide",
                "Reject it with a reason, edit it yourself or approve it.")
        ),
        "schools" to listOf(
            GuideStep("schools.score", "Today's score",
                "This number (0–100) tells you if you can climb at that school today. The higher and greener, the better."),
            GuideStep("schools.filters", "Narrow the list",
                "Pick distance, rock and style. With \"Today\" you mark up to 5 days to compare a range and see where it rains."),
            GuideStep("schools.map", "Everything on a map",
                "It is always behind the list. Here you see it whole, with each school in the color of its score.")
        ),
        "detail" to listOf(
            GuideStep("detail.hoy", "Today at a glance",
                "Yes or no, the score and the rock's condition. Tap it to see the next 16 hours and why the score is what it is."),
            GuideStep("detail.tabs", "Four tabs",
                "The map with sectors, car parks and boulders; the guide, to search by grade, sector or beta; the weather for the next days, and the community notes."),
            GuideStep("detail.photo", "Which boulder is this?",
                "Take a photo of a boulder (or pick one from your gallery) and I'll tell you which one of this school it is. Works from home too, with photos without location.")
        ),
        "detail_map" to listOf(
            GuideStep("detail_map.places", "Sectors and car parks",
                "S = sector, P = car park. Tap one and the map flies to it."),
            GuideStep("detail_map.orientation", "Aspect",
                "Filter boulders by the way they face, to look for sun or shade."),
            GuideStep("detail_map.propose", "Something missing or wrong?",
                "Add a boulder, a car park or a sector, or tap what needs fixing on the map. It is reviewed before it goes live, and it works offline.")
        ),
        "detail_blocks" to listOf(
            GuideStep("detail_blocks.search", "Search by name",
                "Type the name of a boulder, a route, a rock or a sector."),
            GuideStep("detail_blocks.filters", "Grade and beta",
                "One or more grades, and climbs with a beta video from people over or under 1.70 m."),
            GuideStep("detail_blocks.podium", "Most repeated",
                "The podium is the 3 climbs most people have done. Below, the rest by sector: tap a sector to open it.")
        ),
        "detail_stone" to listOf(
            GuideStep("detail_stone.photo", "The photo and its lines",
                "The one you are looking at is drawn thicker. Tap another name to switch. Pinch to zoom in."),
            GuideStep("detail_stone.done", "Done and grade",
                "Tap the circle to save it to your logbook. Tap the grade to vote for a different one."),
            GuideStep("detail_stone.tools", "Stars, videos and more",
                "Rate it, watch the beta, comment, save it as a project or share just that line.")
        ),
        "ascent" to listOf(
            GuideStep("ascent.how", "How did it go?",
                "Onsight, flash or how many attempts. It is optional."),
            GuideStep("ascent.grade", "Your take on the grade",
                "Only tap if you think it is different. Torn between two in a row? Tap both."),
            GuideStep("ascent.share", "The feed",
                "Off, it stays in your logbook. On, it also goes to the feed. It remembers your last choice.")
        ),
        "detail_weather" to listOf(
            GuideStep("detail_weather.heat", "The day at a glance",
                "The color bar runs hour by hour: green, climb; red, better not."),
            GuideStep("detail_weather.now", "Right now",
                "Humidity, wind, rain over the last 24 hours and cloud."),
            GuideStep("detail_weather.days", "The next days",
                "Tap a day to see it hour by hour.")
        ),
        "detail_notes" to listOf(
            GuideStep("detail_notes.order", "Most useful first",
                "Sort notes by likes. Tap the heart on the ones that help."),
            GuideStep("detail_notes.write", "Add your note",
                "Share what you know about the school (access, parking, restrictions) and add a photo if you like.")
        ),
        "weather" to listOf(
            GuideStep("weather.toggle", "Weather and radar",
                "Weather is the climbing forecast; Radar shows today's and yesterday's rain on the map."),
            GuideStep("weather.chips", "Your spot or your favorites",
                "Your location and your favorite schools. You can also tap any school on the map.")
        ),
        "community" to listOf(
            GuideStep("community.tabs", "Three views",
                "Explore: everyone. Following: only people you follow. Mine: what you've posted. «Show all» lets you pick sends or new boulders."),
            GuideStep("community.ranking", "Top contributors",
                "The trophy shows who adds the most boulders and routes, of all time or by month."),
            GuideStep("community.post", "React and open the boulder",
                "Tap the heart or the bubble to react, and the photo or the climb name to open its boulder at the school.")
        ),
        "meetups" to listOf(
            GuideStep("meetups.create", "Create a meetup",
                "With “+ Create” you choose place, days and who can go, and people join."),
            GuideStep("meetups.alert", "Alerts",
                "The bell tells you when someone creates a meetup on the days, school or distance you care about."),
            GuideStep("meetups.filters", "Filter",
                "The filter button keeps only meetups on certain days, distance or group type, and remembers them for next time.")
        ),
        "profile" to listOf(
            GuideStep("profile.diary", "Your logbook",
                "Tap \"Boulders\", \"Routes\" or \"Schools\" to see what you've done. Your max grade is worked out for you."),
            GuideStep("profile.stats", "Your statistics",
                "Your grade pyramid, your yearly goal, your achievements and how much you climbed each month."),
            GuideStep("profile.follows", "Followers",
                "Tap Followers or Following to see and manage the people you follow.")
        )
    )
}
