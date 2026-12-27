package com.meteomontana.android.help

/** La ayuda escrita, en español. */
internal val HELP_ES: List<HelpTopic> = listOf(
    HelpTopic(
        "schools", "Escuelas",
        "Las escuelas de escalada con su nota de hoy, de 0 a 100: verde, buen día; ámbar, regular; rojo, mejor no.",
        listOf(
            HelpItem(
                "Filtros",
                "Distancia, roca, estilo y orden. En «Vías y bloques», también el grado mínimo y máximo.",
                icon = "filter"
            ),
            HelpItem(
                "Varios días",
                "Toca «Hoy» y marca hasta 5 días: la nota pasa a ser la media y se avisa de los días de lluvia.",
                icon = "calendar"
            ),
            HelpItem(
                "Favoritas",
                "Toca la estrella de una escuela para guardarla. La estrella de arriba deja solo tus favoritas y las compara día a día.",
                icon = "star"
            ),
            HelpItem(
                "Comparar escuelas",
                "Mantén pulsada una escuela y toca otra, hasta 3. Abajo sale «Comparar».",
                icon = "compare"
            ),
            HelpItem(
                "El mapa",
                "Está detrás de la lista: bájala para verlo entero. Toca un punto para ir a esa escuela.",
                icon = "map"
            ),
            HelpItem(
                "Vías y bloques",
                "Busca una línea por su nombre en todas las escuelas, o filtra por grado. Tócala para ver su piedra.",
                icon = "search"
            ),
            HelpItem(
                "Rocódromos",
                "Los rocódromos cerca de ti, con su horario, precio y quién está ahora. Si falta uno, lo puedes añadir.",
                icon = "wall"
            ),
            HelpItem(
                "Aportar",
                "Manda la foto de una piedra o propón una escuela que falte.",
                icon = "plus"
            ),
            HelpItem(
                "El asistente (Cumbri)",
                "Si lo tienes activado, verás su burbuja. Pregúntale escribiendo o hablando: vías por grado, dónde ir sin lluvia, tu " +
                    "diario… Antes de guardar algo, siempre te pide confirmar.",
                icon = "chat"
            )
        )
    ),
    HelpTopic(
        "detail", "Una escuela",
        "La previsión para escalar, el mapa con sus piedras y las notas de la comunidad.",
        listOf(
            HelpItem(
                "Si se puede escalar hoy",
                "Sí o no, la nota y cómo está la roca. Tócalo para ver las próximas horas y por qué sale esa nota.",
                icon = "info"
            ),
            HelpItem(
                "Mejor hora por sector",
                "La mejor franja de hoy en cada sector según hacia dónde mira. Si la roca está mojada, cuenta desde que se seca.",
                icon = "clock"
            ),
            HelpItem(
                "El mapa",
                "S es un sector y P un parking. De lejos, cada sector es una zona con sus piedras; acércate para tocar una.",
                icon = "map"
            ),
            HelpItem(
                "La guía",
                "Los tres ascensos más repetidos y todos los sectores. Busca por nombre o filtra por grado y por vídeos de beta de tu " +
                    "altura.",
                icon = "book"
            ),
            HelpItem(
                "¿Qué piedra es esta?",
                "Con la cámara de arriba, haz una foto a una piedra o elige una: te enseña las 3 que más se parecen. La foto no sale de" +
                    " tu móvil.",
                icon = "camera", id = "detail.photo"
            ),
            HelpItem(
                "Marcar como hecho",
                "Dentro de una piedra, toca el círculo de un ascenso para apuntarlo en tu diario. Funciona sin conexión.",
                icon = "tick"
            ),
            HelpItem(
                "Proponer y corregir",
                "Añade una piedra, un parking o un sector, o corrige lo que esté mal. Se revisa antes de publicarse.",
                icon = "plus"
            ),
            HelpItem(
                "Cuando estés allí",
                "En «···», junto a las pestañas, tienes el chat de la escuela, abierto para todos, estés donde estés. Dentro, «Aquí» avisa de que " +
                    "estás en la escuela.",
                icon = "chat"
            ),
            HelpItem(
                "Sin conexión",
                "La flecha de descargar de arriba guarda la escuela con su previsión, su mapa y sus fotos.",
                icon = "download"
            ),
            HelpItem(
                "Restricciones",
                "Si una zona está cerrada o regulada, sale un aviso con «!». Tócalo para ver dónde, hasta cuándo y la fuente. Ante la " +
                    "duda, manda la señalización del lugar.",
                icon = "info"
            )
        )
    ),
    HelpTopic(
        "propose", "Proponer en el mapa",
        "Lo que añades al mapa se revisa antes de publicarse.",
        listOf(
            HelpItem(
                "Qué se puede proponer",
                "Una piedra, un parking o un sector. Con «Corregir algo» tocas en el mapa lo que está mal: su sitio, su nombre o sus líneas.",
                icon = "plus"
            ),
            HelpItem(
                "Dónde está",
                "Primero la foto y luego el sitio: mueve el mapa hasta dejar la punta encima. Si la foto lleva la ubicación, ya sale colocada.",
                icon = "map"
            ),
            HelpItem(
                "Dibujar las líneas",
                "Primero su grado y su salida, y luego pasas el dedo por la foto. Con «Unir a otras», al rozar otra línea sigue por ella.",
                icon = "edit"
            ),
            HelpItem(
                "Muros largos",
                "Marca el muro tocando varios puntos y elige por qué lado se empieza a numerar.",
                icon = "wall"
            ),
            HelpItem(
                "Sin cobertura",
                "Se guarda en el móvil y se envía solo cuando vuelva la conexión. Si lo dejas a medias, luego puedes seguir.",
                icon = "wifioff"
            )
        )
    ),
    HelpTopic(
        "profile", "Tu perfil",
        "Lo que has escalado, tus proyectos y tus ajustes.",
        listOf(
            HelpItem(
                "Tu diario",
                "Toca «Bloques», «Vías» o «Escuelas» para ver lo que has hecho. El mapa enseña dónde.",
                icon = "book"
            ),
            HelpItem(
                "Apuntar",
                "Un ascenso que no está en el mapa o un entreno de rocódromo.",
                icon = "plus"
            ),
            HelpItem(
                "Estadísticas y objetivo",
                "Tu pirámide, un objetivo para el año, que solo ves tú, y tus logros.",
                icon = "tick"
            ),
            HelpItem(
                "Boards",
                "Lo que has hecho en Kilter, MoonBoard, Tension y los demás, con sus grados.",
                icon = "wall"
            ),
            HelpItem(
                "Tu gente",
                "Toca «Siguiendo» o «Seguidores» para verlos y gestionarlos.",
                icon = "person"
            ),
            HelpItem(
                "Tu altura",
                "Dila una vez, en tu material. Es privada: solo sirve para comparar grados entre gente de tu altura.",
                icon = "person"
            ),
            HelpItem(
                "Alerta de escuelas",
                "Te avisa el día que elijas de cómo pintan tus escuelas, o cuando vuelven a estar secas.",
                icon = "bell"
            ),
            HelpItem(
                "Tu título",
                "Sale de tu nivel. Tócalo para elegir el de vías, el de bloque o ninguno.",
                icon = "star"
            )
        )
    ),
    HelpTopic(
        "chat", "Chats",
        "Escribe a quien sigues, a quien te sigue y a perfiles públicos, y entra en el chat de cualquier escuela o rocódromo.",
        listOf(
            HelpItem(
                "Nuevo mensaje o grupo",
                "Con los iconos de arriba.",
                icon = "chat"
            ),
            HelpItem(
                "En la lista",
                "Desliza un chat a la izquierda para borrarlo o a la derecha para marcarlo como no leído.",
                icon = "edit"
            ),
            HelpItem(
                "Responder",
                "Dentro del chat, desliza un mensaje a la derecha para contestar citándolo.",
                icon = "reply"
            ),
            HelpItem(
                "Mandar algo de la app",
                "Con el «+» mandas un bloque o una vía, una escuela, un bloque de board o una quedada.",
                icon = "plus"
            ),
            HelpItem(
                "Sin conexión",
                "En los chats que ya tienes puedes escribir sin internet: se envía al volver la conexión.",
                icon = "wifioff"
            )
        )
    ),
    HelpTopic(
        "weather", "Tiempo y radar",
        "La previsión para escalar donde tú quieras y la lluvia sobre el mapa.",
        listOf(
            HelpItem(
                "Elige el sitio",
                "Tu ubicación, una favorita o cualquier escuela del mapa.",
                icon = "star"
            ),
            HelpItem(
                "Ver un día",
                "Toca un día para verlo hora a hora.",
                icon = "calendar"
            ),
            HelpItem(
                "El radar",
                "La lluvia de hoy y de ayer. Arrastra la barra para ir a una hora.",
                icon = "clock"
            )
        )
    ),
    HelpTopic(
        "meetups", "Quedadas",
        "Sal a escalar con más gente, en roca o en rocódromo.",
        listOf(
            HelpItem(
                "Crear una quedada",
                "Elige sitio, días, quién puede apuntarse y cuántas plazas hay.",
                icon = "plus"
            ),
            HelpItem(
                "El mapa",
                "Cada punto dice cuántas quedadas hay en ese sitio. Tócalo para verlas.",
                icon = "map"
            ),
            HelpItem(
                "Filtros",
                "Días, distancia y tipo de grupo. Se guardan para la próxima vez.",
                icon = "filter"
            ),
            HelpItem(
                "Alertas",
                "La campana te avisa cuando alguien crea una quedada que te encaja.",
                icon = "bell"
            )
        )
    ),
    HelpTopic(
        "meetup_detail", "Una quedada",
        "El sitio, los días con su nota, quién va y el chat.",
        listOf(
            HelpItem(
                "La nota de cada día",
                "Verde, buen día para escalar; rojo, malo.",
                icon = "info"
            ),
            HelpItem(
                "Apuntarse o salir",
                "Al apuntarte entras también en el chat. Puedes salir cuando quieras.",
                icon = "person"
            ),
            HelpItem(
                "Si la organizas tú",
                "Añade con el lápiz el material, el nivel o el punto de encuentro.",
                icon = "edit"
            ),
            HelpItem(
                "Cómo llegar",
                "Abre la ruta en tu app de mapas.",
                icon = "map"
            )
        )
    ),
    HelpTopic(
        "community", "Feed",
        "Lo que escala la gente: cada ascenso con la foto de la piedra y su línea dibujada.",
        listOf(
            HelpItem(
                "Vistas",
                "«Explorar» es todo el mundo; «Siguiendo», la gente que sigues; «Mías», lo tuyo. Con «Mostrar todo» eliges entre " +
                    "ascensos y piedras nuevas.",
                icon = "filter"
            ),
            HelpItem(
                "Publicar un ascenso",
                "Al marcarlo como hecho eliges si sale en el feed o se queda en tu diario.",
                icon = "tick"
            ),
            HelpItem(
                "Reaccionar",
                "El corazón para dar me gusta y el bocadillo para comentar.",
                icon = "chat"
            ),
            HelpItem(
                "Abrir la piedra",
                "Toca la foto o el nombre del ascenso.",
                icon = "map"
            ),
            HelpItem(
                "Compartir",
                "Prepara una imagen para Instagram o WhatsApp. El nombre de otra persona solo se puede poner si su perfil es público.",
                icon = "star"
            ),
            HelpItem(
                "Denunciar",
                "La bandera avisa de algo inapropiado. Se revisa.",
                icon = "info"
            )
        )
    ),
    // Panel de administración: solo existe en iOS.
    HelpTopic(
        "admin", "Admin",
        "Lo que hay por revisar, cuánta gente entra y las herramientas del equipo.",
        listOf(
            HelpItem(
                "Por revisar",
                "Arriba, las propuestas; debajo, denuncias, sugerencias y rocódromos con lo que tienen pendiente.",
                icon = "tick"
            ),
            HelpItem(
                "Gente en la app",
                "Pasa el dedo por la línea para ver cada hora, día o semana, y toca abajo para ver quiénes son.",
                icon = "person"
            )
        )
    ),
    HelpTopic(
        "proposals", "Propuestas",
        "Lo que manda la gente para mejorar la guía.",
        listOf(
            HelpItem(
                "Pendientes, aprobadas y rechazadas",
                "Las tres se abren igual, con lo que cambia.",
                icon = "tick"
            ),
            HelpItem(
                "Por tipo",
                "Las pastillas dejan solo piedras, cambios, sectores, parkings o escuelas.",
                icon = "filter"
            )
        )
    ),
    HelpTopic(
        "proposal", "Revisar una propuesta",
        "Mira qué cambia antes de decidir.",
        listOf(
            HelpItem(
                "Antes y ahora",
                "En la foto, lo discontinuo es como estaba. Tócala para ampliarla.",
                icon = "compare"
            ),
            HelpItem(
                "Rechazar",
                "Le llega el motivo a quien la mandó.",
                icon = "info"
            ),
            HelpItem(
                "Editar",
                "Cambia tú lo que haga falta y apruébala así.",
                icon = "edit"
            )
        )
    )
)
