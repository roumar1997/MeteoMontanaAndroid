package com.meteomontana.android.help

/** `id`: solo en los puntos de funciones que aún no están en las dos apps (ver [HelpCatalog.byKey] con `hidden`). */
data class HelpItem(val title: String, val body: String, val icon: String = "info", val id: String? = null)

data class HelpTopic(
    val key: String,
    val title: String,
    val intro: String,
    val items: List<HelpItem>
)

object HelpCatalog {

    fun byKey(key: String, lang: String = "es"): HelpTopic? {
        val catalog = if (lang.startsWith("en")) EN else ES
        return catalog.firstOrNull { it.key == key }
    }

    /** Igual, sin los puntos cuyo `id` está en [hidden] (funciones que esa app todavía no tiene). */
    fun byKey(key: String, lang: String, hidden: Set<String>): HelpTopic? =
        byKey(key, lang)?.let { t -> t.copy(items = t.items.filterNot { it.id != null && it.id in hidden }) }

    // ── Spanish (default) ─────────────────────────────────────────────────

    private val ES = listOf(
        HelpTopic(
            key = "schools",
            title = "Escuelas",
            intro = "El listado de escuelas de escalada con su índice del día. El índice (0-100) resume si hoy es buen día para escalar: verde = bueno, ámbar = regular, rojo = malo.",
            items = listOf(
                HelpItem("Filtra", "Por distancia, estilo (bloque/vía), tipo de roca, y ordena por mejor score o más cercanas.", icon = "filter"),
                HelpItem("Compara varios días", "Toca los chips de día (hasta 5) para ver un tramo: el número pasa a ser la media y se marcan los días de lluvia.", icon = "calendar"),
                HelpItem("Favoritas", "Toca la estrella de una escuela para guardarla como favorita. Funciona sin conexión.", icon = "star"),
                HelpItem("Comparar tus favoritas", "Enciende «FAVS» (junto a HOY) y arriba de la lista verás tus favoritas: la nota de hoy y una tira con los próximos días, con su mejor día marcado. Toca una para abrirla. Se queda encendida hasta que la apagues.", icon = "compare", id = "schools.favs"),
                HelpItem("Comparar escuelas", "Mantén pulsada una escuela para entrar en modo comparar (hasta 3); abajo aparece COMPARAR.", icon = "compare"),
                HelpItem("Mapa", "Pulsa VER MAPA para ver las escuelas en el mapa, coloreadas por su índice.", icon = "map"),
                HelpItem("Proponer una escuela", "Con + Enviar escuela puedes proponer una escuela que falte.", icon = "plus"),
                HelpItem("Buscar vías y bloques por grado", "Arriba, cambia de «Escuelas» a «Vías/Bloques»: elige el grado mínimo y máximo y te salen las vías de ese rango dentro de la DISTANCIA que marques, agrupadas por escuela. Ordénalas por cercanía o por mejores condiciones.", icon = "filter"),
                HelpItem("El asistente (Cumbri)", "Si lo tienes activado, verás su burbuja. Pregúntale escribiendo o hablando: vías por grado y escuela, dónde ir sin lluvia, el tiempo, tu diario… Contesta con datos reales y, si te propone guardar algo (favorita, apuntar en el diario), siempre te pide confirmar. El altavoz de arriba elige si te lee las respuestas, y con la cámara le preguntas qué piedra es.", icon = "chat")
            )
        ),
        HelpTopic(
            key = "detail",
            title = "Detalle de la escuela",
            intro = "La previsión para escalar, el mapa con las piedras y las notas de la comunidad.",
            items = listOf(
                HelpItem("El índice y por qué", "Arriba ves el veredicto (SÍ/NO) y el índice /100. Toca \"¿Por qué este índice?\" para ver los factores (temperatura, humedad, viento, lluvia, secado de la roca…).", icon = "info"),
                HelpItem("Próximas horas y días", "Desliza la fila de \"Próximas 16 horas\" y mira los próximos 7 días con el mejor día marcado.", icon = "clock"),
                HelpItem("Guardar offline", "El icono de descarga guarda la escuela (previsión + mapa + piedras) para verla sin conexión.", icon = "download"),
                HelpItem("Mapa de la escuela", "Markers: P = parking, Z = sector, piedra y muros. Toca un sector (Z) para mostrar/ocultar sus piedras. Toca una piedra para ver sus bloques o vías.", icon = "map"),
                HelpItem("Marcar un ascenso hecho", "Dentro de una piedra, toca el círculo (○ → ✓) de un bloque o una vía para apuntarlo en tu diario. Funciona sin conexión.", icon = "tick"),
                HelpItem("Proponer / corregir", "Con + PROPONER añades parking, piedra, sector o corriges una posición; un admin lo revisa.", icon = "plus"),
                HelpItem("¿Qué piedra es esta?", "El icono de cámara junto a AYUDA: haz una foto a una piedra o elige una de la galería y te enseña las 3 piedras de esta escuela que más se parecen. Si la foto tiene ubicación, mira las que hay cerca; si no (capturas, fotos reenviadas), compara solo por cómo se ven. Todo se hace en el móvil: la foto no se envía a ningún sitio.", icon = "camera", id = "detail.photo"),
                HelpItem("Cuando estés en la roca", "Pulsa «Aquí» para que otros sepan que estás, y usa el símbolo del chat para hablar con quien vaya a esa escuela.", icon = "chat"),
                HelpItem("Mejor hora por sector", "Bajo la tarjeta de hoy: la mejor franja de hoy en cada sector según hacia dónde mira (sol o sombra). Despliégala para ver cada sector con una tira de 8 a 20 h coloreada por nota. Si la roca está mojada, solo cuenta cuando haya secado, y las horas con lluvia no cuentan.", icon = "clock"),
                HelpItem("Pestaña BLOQUES", "Arriba, los 3 más repetidos (cuántas personas los tienen hechos en su diario). Filtra por uno o varios grados, por beta de gente de más o menos de 1,70 o por nombre; el resto sale agrupado por sector.", icon = "book"),
                HelpItem("Restricciones", "Si una zona de la escuela está cerrada o regulada (por ejemplo, por nidificación), junto al nombre sale una pastilla con «!». Tócala para ver qué sectores, desde cuándo y la fuente. Ante la duda, manda la señalización en el lugar.", icon = "info")
            )
        ),
        HelpTopic(
            key = "propose",
            title = "Proponer en el mapa",
            intro = "Puedes añadir cosas al mapa de la escuela. Lo revisa un admin antes de publicarse.",
            items = listOf(
                HelpItem("Elige qué proponer", "Parking, piedra, sector o corregir la posición de algo existente.", icon = "plus"),
                HelpItem("Fija la posición", "Cuando salga \"Pulsa en el mapa\", toca el punto exacto donde está.", icon = "map"),
                HelpItem("Piedra con ascensos", "Añade una o varias fotos (caras) y, en cada una, sus ascensos (nombre, grado, tipo). Dibuja cada línea arrastrando sobre la foto.", icon = "edit"),
                HelpItem("Muros largos", "Elige geometría MURO, traza el muro tocando puntos en el mapa y elige el sentido de numeración.", icon = "wall")
            )
        ),
        HelpTopic(
            key = "profile",
            title = "Tu cuenta",
            intro = "Tu perfil, tu diario de escalada y tus ajustes.",
            items = listOf(
                HelpItem("Tu diario", "Toca BLOQUES, VÍAS o ESCUELAS para ver lo que has marcado como hecho. El grado máximo se calcula solo desde el diario.", icon = "book"),
                HelpItem("Añadir a mano", "Con + AÑADIR BLOQUE registras una vía/bloque sin pasar por el mapa.", icon = "plus"),
                HelpItem("Seguidores", "Toca Seguidores o Siguiendo para ver y gestionar a quién sigues.", icon = "person"),
                HelpItem("Escuelas guardadas", "Tus escuelas descargadas para usar sin conexión.", icon = "download"),
                HelpItem("Alerta de tiempo", "Configura un aviso que compara tus escuelas (o por cercanía) los días que elijas.", icon = "bell"),
                HelpItem("Editar perfil", "Cambia tu foto, @usuario, bio y si tu perfil es público.", icon = "edit"),
                HelpItem("Tu altura y los votos de grado", "En tu mochila puedes decir una vez si mides más o menos de 1,70 (es privado). Tus votos de grado cuentan en tu grupo: si los dos grupos votan un grado muy distinto, el grado de esa vía sale partido en dos colores.", icon = "person"),
                HelpItem("Objetivo del año y logros", "En Mis estadísticas tienes tu pirámide, un objetivo para el año (un grado, un número de ascensiones o de días de roca; opcional y solo lo ves tú) y los logros que vas desbloqueando.", icon = "tick"),
                HelpItem("Títulos e insignias", "Tu título sale de tu nivel; tocándolo eliges tu Cumbri (vías o bloque) o «Sin título». A veces Cumbre te da un título especial o un efecto alrededor de tu foto, que se quita eligiendo otro título.", icon = "star")
            )
        ),
        HelpTopic(
            key = "journal",
            title = "Tu diario",
            intro = "Aquí se guardan las vías y bloques que marcas como hechos.",
            items = listOf(
                HelpItem("Cómo se añade", "Marca el ✓ de un ascenso dentro de su piedra (en el detalle de la escuela) y aparece aquí.", icon = "tick"),
                HelpItem("Filtra", "Cambia entre BLOQUES y VÍAS arriba.", icon = "filter"),
                HelpItem("Abre la piedra", "Toca una entrada para abrir su piedra en la escuela.", icon = "map"),
                HelpItem("Borrar", "Puedes borrar tus propias entradas.", icon = "edit")
            )
        ),
        HelpTopic(
            key = "chat",
            title = "Mensajes",
            intro = "Habla con otras personas de la comunidad. Puedes escribir a quien sigues o te sigue, y a perfiles públicos.",
            items = listOf(
                HelpItem("Nuevo mensaje / grupo", "Con los iconos de arriba inicias una conversación nueva o creas un grupo.", icon = "chat"),
                HelpItem("Gestiona una conversación", "Desliza una conversación: a la izquierda para borrarla, a la derecha para marcarla como no leída.", icon = "edit"),
                HelpItem("Responder a un mensaje", "Dentro del chat, desliza una burbuja a la derecha para responder citándola.", icon = "reply"),
                HelpItem("Sin conexión", "En conversaciones que ya existen puedes escribir sin internet; el mensaje se envía al reconectar.", icon = "wifioff")
            )
        ),
        HelpTopic(
            key = "weather",
            title = "Tiempo",
            intro = "La previsión de tu ubicación y la comparación de tus escuelas favoritas.",
            items = listOf(
                HelpItem("Tu ubicación o una favorita", "Con los chips de arriba cambias entre tu ubicación y cada escuela favorita.", icon = "star"),
                HelpItem("Comparar favoritas", "La tabla compara el índice medio por día de tus favoritas.", icon = "compare", id = "weather.compare"),
                HelpItem("Ver un día", "Toca un día para ver su detalle por horas.", icon = "calendar")
            )
        ),
        HelpTopic(
            key = "meetups",
            title = "Quedadas",
            intro = "Organiza salidas a escalar con la comunidad. Crea una quedada, elige escuela y días, y la gente se une.",
            items = listOf(
                HelpItem("Crear una quedada", "Pulsa + para crear: elige escuela, días, privacidad (abierta, seguidos/seguidores o no mixto) y límite de plazas.", icon = "plus"),
                HelpItem("Mapa de quedadas", "Toca \"VER MAPA DE QUEDADAS\" para ver en qué escuelas hay quedadas activas. Toca una para filtrar.", icon = "map"),
                HelpItem("Filtrar por días", "Usa los chips de día para ver solo quedadas de los días que te interesan (puedes elegir varios).", icon = "calendar"),
                HelpItem("Filtrar por distancia", "Con los chips de distancia ves solo quedadas de escuelas cerca de ti.", icon = "filter"),
                HelpItem("Chat directo", "Si ya estás unido a una quedada, al tocarla entras directo al chat del grupo (no al detalle).", icon = "chat"),
                HelpItem("Alertas", "La campanita activa las alertas: elige los días que te interesan y te avisamos cuando alguien cree una quedada.", icon = "bell"),
                HelpItem("Filtros guardados", "Los filtros que elijas (tipo de grupo, distancia) se guardan y se aplican la próxima vez que abras Quedadas. Así no tienes que configurarlos cada vez.", icon = "star")
            )
        ),
        HelpTopic(
            key = "meetup_detail",
            title = "Detalle de quedada",
            intro = "Toda la información de la quedada: escuela, días con su índice meteo, participantes y chat.",
            items = listOf(
                HelpItem("Índice por día", "Cada día muestra un badge de color con el índice para escalar (verde = bueno, rojo = malo).", icon = "info"),
                HelpItem("Cómo llegar", "Toca CÓMO LLEGAR para abrir la ruta en Google Maps hasta la escuela.", icon = "map"),
                HelpItem("Descripción", "Si eres el organizador puedes añadir detalles (material, nivel, punto de encuentro) con el lápiz.", icon = "edit"),
                HelpItem("Unirse / salir", "Con UNIRSE entras a la quedada y al chat. Puedes salir en cualquier momento.", icon = "person"),
                HelpItem("Chat del grupo", "Toca el icono de chat arriba a la derecha para ir al chat.", icon = "chat")
            )
        ),
        HelpTopic(
            key = "community",
            title = "Feed",
            intro = "El feed social de Cumbre: cuando alguien marca un ascenso como hecho (y decide publicarlo) aparece aquí, con la foto de la piedra y su línea dibujada.",
            items = listOf(
                HelpItem("Vistas", "Explorar enseña lo de todo el mundo; Siguiendo, solo lo de la gente que sigues; Mías, tus publicaciones; y el trofeo, quién más aporta. Con «Mostrar todo» eliges entre ascensos y piedras nuevas.", icon = "filter"),
                HelpItem("Publicar un ascenso", "Al marcar un ascenso como hecho puedes compartirlo en el Feed o guardarlo solo en tu diario. La próxima vez saldrá como lo dejaste.", icon = "tick"),
                HelpItem("Me gusta y comentarios", "Toca el corazón para dar me gusta y el bocadillo para comentar un ascenso.", icon = "chat"),
                HelpItem("Abrir la piedra", "Toca la foto o el nombre del ascenso para abrir su piedra en la escuela.", icon = "map"),
                HelpItem("Compartir", "Con el icono de compartir preparas una imagen para Instagram o WhatsApp. El nombre de otra persona solo se puede poner si su perfil es público.", icon = "star"),
                HelpItem("Denunciar", "La bandera denuncia una publicación o comentario inapropiado; un admin lo revisa.", icon = "info")
            )
        )
    )

    // ── English ───────────────────────────────────────────────────────────

    private val EN = listOf(
        HelpTopic(
            key = "schools",
            title = "Schools",
            intro = "The list of climbing schools with today's index. The index (0-100) summarizes whether today is a good day to climb: green = good, amber = fair, red = bad.",
            items = listOf(
                HelpItem("Filter", "By distance, style (boulder/route), rock type, and sort by best score or nearest.", icon = "filter"),
                HelpItem("Compare days", "Tap the day chips (up to 5) to see a range: the number becomes the average and rainy days are marked.", icon = "calendar"),
                HelpItem("Favorites", "Tap a school's star to save it as a favorite. Works offline.", icon = "star"),
                HelpItem("Compare your favorites", "Turn on \"FAVS\" (next to TODAY) and above the list you'll see your favorites: today's score and a strip with the next days, with their best day marked. Tap one to open it. It stays on until you turn it off.", icon = "compare", id = "schools.favs"),
                HelpItem("Compare schools", "Long-press a school to enter compare mode (up to 3); COMPARE appears at the bottom.", icon = "compare"),
                HelpItem("Map", "Tap VIEW MAP to see the schools on the map, colored by their index.", icon = "map"),
                HelpItem("Suggest a school", "With + Submit school you can suggest a school that's missing.", icon = "plus"),
                HelpItem("Search routes and boulders by grade", "At the top, switch from \"Schools\" to \"Routes/Boulders\": pick the lowest and highest grade and you get the lines in that range within the DISTANCE you set, grouped by crag. Sort them by proximity or by best conditions.", icon = "filter"),
                HelpItem("The assistant (Cumbri)", "If it's enabled for you, you'll see its bubble. Ask by typing or speaking: lines by grade and crag, where to go without rain, the weather, your journal… It answers with real data and, if it offers to save something (favourite, log in your journal), it always asks you to confirm. The speaker at the top chooses whether it reads answers aloud, and with the camera you ask which boulder it is.", icon = "chat")
            )
        ),
        HelpTopic(
            key = "detail",
            title = "School detail",
            intro = "The climbing forecast, the map with boulders and the community notes.",
            items = listOf(
                HelpItem("The index and why", "At the top you see the verdict (YES/NO) and the index /100. Tap \"Why this index?\" to see the factors (temperature, humidity, wind, rain, rock drying…).", icon = "info"),
                HelpItem("Upcoming hours and days", "Scroll the \"Next 16 hours\" row and check the next 7 days with the best day highlighted.", icon = "clock"),
                HelpItem("Save offline", "The download icon saves the school (forecast + map + boulders) to use without internet.", icon = "download"),
                HelpItem("School map", "Markers: P = parking, Z = sector, boulder and walls. Tap a sector (Z) to show/hide its boulders. Tap a boulder to see its climbs.", icon = "map"),
                HelpItem("Mark a climb done", "Inside a boulder, tap the circle (○ → ✓) of a climb to log it in your journal. Works offline.", icon = "tick"),
                HelpItem("Propose / correct", "With + PROPOSE you can add parking, boulder, sector or correct a position; an admin reviews it.", icon = "plus"),
                HelpItem("Which boulder is this?", "The camera icon next to HELP: take a photo of a boulder or pick one from your gallery and it shows the 3 boulders of this crag that look most alike. If the photo has a location it checks the ones nearby; if not (screenshots, forwarded photos), it compares by looks only. Everything happens on your phone: the photo isn't sent anywhere.", icon = "camera", id = "detail.photo"),
                HelpItem("When you're at the crag", "Tap \"Here\" so others know you're there, and use the chat symbol to talk to whoever is heading to that crag.", icon = "chat"),
                HelpItem("Best time per sector", "Under today's card: today's best time window for each sector, based on the way it faces (sun or shade). Expand it to see each sector with an 8 am–8 pm strip coloured by score. If the rock is wet it only counts once it has dried, and rainy hours don't count.", icon = "clock"),
                HelpItem("BOULDERS tab", "At the top, the 3 most repeated (how many people have them done in their journal). Filter by one or more grades, by beta from people taller or shorter than 1.70 m, or by name; the rest is grouped by sector.", icon = "book"),
                HelpItem("Restrictions", "If part of the crag is closed or regulated (for example, for nesting birds), a pill with \"!\" appears next to its name. Tap it to see which sectors, since when and the source. When in doubt, the signs on site rule.", icon = "info")
            )
        ),
        HelpTopic(
            key = "propose",
            title = "Propose on the map",
            intro = "You can add things to the school map. An admin reviews it before publishing.",
            items = listOf(
                HelpItem("Choose what to propose", "Parking, boulder, sector or correct the position of something existing.", icon = "plus"),
                HelpItem("Set the position", "When \"Tap on the map\" appears, tap the exact spot where it is.", icon = "map"),
                HelpItem("Boulder with climbs", "Add one or more photos (faces) and, on each one, its climbs (name, grade, type). Draw each line by dragging on the photo.", icon = "edit"),
                HelpItem("Long walls", "Choose WALL geometry, trace the wall by tapping points on the map and choose the numbering direction.", icon = "wall")
            )
        ),
        HelpTopic(
            key = "profile",
            title = "Your account",
            intro = "Your profile, climbing journal and settings.",
            items = listOf(
                HelpItem("Your journal", "Tap BOULDERS, ROUTES or SCHOOLS to see what you've marked as done. The max grade is calculated from the journal.", icon = "book"),
                HelpItem("Add manually", "With + ADD BOULDER you can log a route/boulder without going through the map.", icon = "plus"),
                HelpItem("Followers", "Tap Followers or Following to see and manage who you follow.", icon = "person"),
                HelpItem("Saved schools", "Your schools downloaded to use offline.", icon = "download"),
                HelpItem("Weather alert", "Set up a notification that compares your schools (or by proximity) on the days you choose.", icon = "bell"),
                HelpItem("Edit profile", "Change your photo, @username, bio and whether your profile is public.", icon = "edit"),
                HelpItem("Your height and grade votes", "In your backpack you can say once whether you're taller or shorter than 1.70 m (it's private). Your grade votes count in your group: if both groups vote a very different grade, that line's grade is split into two colours.", icon = "person"),
                HelpItem("Yearly goal and achievements", "In My stats you have your pyramid, a goal for the year (a grade, a number of ascents or of rock days; optional and only you see it) and the achievements you unlock.", icon = "tick"),
                HelpItem("Titles and badges", "Your title comes from your level; tap it to choose your Cumbri (routes or boulder) or \"No title\". Sometimes Cumbre gives you a special title or an effect around your photo, which goes away when you pick another title.", icon = "star")
            )
        ),
        HelpTopic(
            key = "journal",
            title = "Your journal",
            intro = "Here you'll find the routes and boulders you've marked as done.",
            items = listOf(
                HelpItem("How to add", "Tap the ✓ of a climb inside its boulder (in the school detail) and it appears here.", icon = "tick"),
                HelpItem("Filter", "Switch between BOULDERS and ROUTES at the top.", icon = "filter"),
                HelpItem("Open the boulder", "Tap an entry to open its boulder in the school.", icon = "map"),
                HelpItem("Delete", "You can delete your own entries.", icon = "edit")
            )
        ),
        HelpTopic(
            key = "chat",
            title = "Messages",
            intro = "Chat with other people in the community. You can message people you follow, who follow you, and public profiles.",
            items = listOf(
                HelpItem("New message / group", "Use the icons at the top to start a new conversation or create a group.", icon = "chat"),
                HelpItem("Manage a conversation", "Swipe a conversation: left to delete, right to mark as unread.", icon = "edit"),
                HelpItem("Reply to a message", "Inside the chat, swipe a bubble to the right to reply quoting it.", icon = "reply"),
                HelpItem("Offline", "In conversations that already exist you can write without internet; the message sends when you reconnect.", icon = "wifioff")
            )
        ),
        HelpTopic(
            key = "weather",
            title = "Weather",
            intro = "The forecast for your location and the comparison of your favorite schools.",
            items = listOf(
                HelpItem("Your location or a favorite", "Use the chips at the top to switch between your location and each favorite school.", icon = "star"),
                HelpItem("Compare favorites", "The table compares the average index by day of your favorites.", icon = "compare", id = "weather.compare"),
                HelpItem("View a day", "Tap a day to see its hourly detail.", icon = "calendar")
            )
        ),
        HelpTopic(
            key = "meetups",
            title = "Meetups",
            intro = "Organize climbing sessions with the community. Create a meetup, choose a school and days, and people join.",
            items = listOf(
                HelpItem("Create a meetup", "Tap + to create: choose school, days, privacy (open, followers or women-only) and participant limit.", icon = "plus"),
                HelpItem("Meetup map", "Tap \"VIEW MEETUP MAP\" to see which schools have active meetups. Tap one to filter.", icon = "map"),
                HelpItem("Filter by days", "Use the day chips to see only meetups on the days you're interested in (you can select multiple).", icon = "calendar"),
                HelpItem("Filter by distance", "With the distance chips you see only meetups at schools near you.", icon = "filter"),
                HelpItem("Direct chat", "If you've already joined a meetup, tapping it takes you straight to the group chat (not the detail).", icon = "chat"),
                HelpItem("Alerts", "The bell activates alerts: choose the days you're interested in and we'll notify you when someone creates a meetup.", icon = "bell"),
                HelpItem("Saved filters", "The filters you choose (group type, distance) are saved and applied next time you open Meetups. No need to configure them every time.", icon = "star")
            )
        ),
        HelpTopic(
            key = "meetup_detail",
            title = "Meetup detail",
            intro = "All the meetup info: school, days with climbing index, participants and chat.",
            items = listOf(
                HelpItem("Index per day", "Each day shows a colored badge with the climbing index (green = good, red = bad).", icon = "info"),
                HelpItem("Directions", "Tap DIRECTIONS to open the route in Google Maps to the school.", icon = "map"),
                HelpItem("Description", "If you're the organizer you can add details (gear, level, meeting point) with the pencil.", icon = "edit"),
                HelpItem("Join / leave", "With JOIN you enter the meetup and its chat. You can leave at any time.", icon = "person"),
                HelpItem("Group chat", "Tap the chat icon at the top right to go to the chat.", icon = "chat")
            )
        ),
        HelpTopic(
            key = "community",
            title = "Feed",
            intro = "Cumbre's social feed: when someone ticks a climb (and chooses to post it) it shows up here, with the boulder photo and its line drawn on top.",
            items = listOf(
                HelpItem("Views", "Explore shows everyone; Following, only people you follow; Mine, your posts; and the trophy, who contributes the most. With «Show all» you choose between sends and new boulders.", icon = "filter"),
                HelpItem("Post a send", "When you tick a climb you can share it in the Feed or keep it in your journal only. Next time it stays the way you left it.", icon = "tick"),
                HelpItem("Likes and comments", "Tap the heart to like and the bubble to comment on a send.", icon = "chat"),
                HelpItem("Open the boulder", "Tap the photo or the climb name to open its boulder in the school.", icon = "map"),
                HelpItem("Share", "The share icon prepares an image for Instagram or WhatsApp. Someone else's name can only be added if their profile is public.", icon = "star"),
                HelpItem("Report", "The flag reports an inappropriate post or comment; an admin reviews it.", icon = "info")
            )
        )
    )
}
