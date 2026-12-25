# Rediseño «flotante»: decisiones para llevarlo a la app

Estado (2026-12-23): **aprobado por Álvaro y en construcción** en `feature/rediseno-flotante`, contra staging.
Primero Android entero y luego iOS.

- Maqueta: https://claude.ai/artifact/Rb7ZrCKPZU1U4tSzk68mb3
- Copia: `Escritorio\Cumbre rediseno flotante` (`maqueta/index.html` y `fuentes/`).
- La maqueta es la referencia de medidas, textos y colores.

## Reglas al implementarlo

- SOLID y hexagonal ([ARCHITECTURE.md](../ARCHITECTURE.md)). Filtros, orden,
  agrupación, horas y memoria de preferencias van en `shared`, con pruebas; las
  pantallas solo pintan. 600 líneas como máximo por fichero.
- Android e iOS iguales. El panel de admin, solo en iOS.
- Nada de medidas fijas: comprobar en la pantalla más estrecha y en oscuro.
- No se pierde ninguna función de las que hay hoy.
- Un trozo por rama, probado con datos de staging antes del siguiente.

## Ya aprobado

- Mapa siempre abierto detrás, con barras y fichas flotantes. Al bajar la lista el
  mapa encoge, no desaparece. Se puede ver solo el mapa.
- Ayuda guiada paso a paso en cada pantalla.
- Escuela por dentro: filtrar por grado, las más repetidas, mejor hora por sector
  (**el color se queda como está**), viento en movimiento con los km/h en su botón.
- Rocódromos: ficha, Kilter y boards.
- Perfil con «Tu mapa», «Visto por otros» y compartir perfil sobre el mapa.
- Compartir «solo este bloque» o «toda la piedra», en historia y publicación.
- Admin: propuestas y gráfica de gente.

## Aprobado el 2026-12-23 (salvo los puntos 8–11, 14 y 20, ver «Correcciones»)

| # | Pantalla | Decisión |
|---|---|---|
| 1 | Vías y bloques | Escuela → sector → bloques. Cada bloque con miniatura recortada en su línea, nombre, piedra, salida, vídeo, hecho y grado. En el mapa, un círculo por escuela con cuántos hay. Botón para verlo en lista |
| 2 | Filtros | Una sola hoja y accesos rápidos: grado mínimo y máximo, bloque/vía, roca, altura (vídeo o encadenes), distancia, orientación y orden (cerca, nota, repetidos). El botón dice cuántos salen |
| 3 | Rocódromos | Símbolos propios de la app en mapa y lista, nunca pesas. Los que se pisan se juntan en un círculo con el número |
| 4 | Viento | Siempre en movimiento |
| 5 | Guía → sector | Primero el trozo de mapa con las piedras numeradas; tocar una baja hasta ella. Debajo, filtro por grado y las piedras con foto y su ✓ |
| 6 | Piedra | Nada se despliega. Cada bloque en dos filas: nombre, grado (tocar = votar) y ✓; estrellas, vídeos, comentarios y proyecto. Tocar el nombre resalta su línea |
| 7 | Hecho | Cabe sin deslizar, con «Guardar» fijo abajo. «Compartir en el feed» sale **siempre apagado** (no recuerda lo último; Álvaro, 2026-12-25). La altura solo se pregunta si falta |
| 8–9 | Vídeos | Miniaturas con filtro de altura y reproductor. Añadir: pegar enlace, vista previa y tres tarjetas de altura |
| 10 | Compartir piedra | Tres imágenes: «Con mapa», «A toda foto» y «Clásica». Sin huecos negros: lo que sobra es mapa |
| 11 | Feed | Compartir el encadene de otra persona, con o sin su nombre. En la app, **solo cuentas públicas** |
| 12 | Radar | Abre siempre en Tiempo y en tu ubicación. Se agranda para más datos y días |
| 13 | Un día | Siete días arriba, gráfica y las 24 horas con nota, temperatura, lluvia, viento y racha |
| 14 | Estadísticas | Al tocar un grado salen todos seguidos, sin «ver todos» |
| 15–18 | Chats | Lista con buscador, filtros y «N aquí ahora»; escuela y rocódromo con el botón «Aquí» para escribir; quedada con día, material y cómo llegar; responder y mandar un bloque |
| 19 | Admin | La gráfica de gente abre en «Hoy» |
| 20 | Admin | La tira de pendientes se desliza de lado (en el móvil, con el dedo) |

## Correcciones aprobadas el 2026-12-23

- **Estadísticas**: la lista se desliza entera, las barras se ven con el color de
  su grado y al bajar solo queda fija la cabecera con las dos pestañas.
- **Vídeos**: la altura siempre a la vista, en miniatura y dentro del vídeo.
  Amarillo `#FFD23F` para más de 1,70, turquesa `#4FE0D2` para menos y blanco para
  todos. Al filtrar por altura salen también los que sirven a todos.
- **Compartir un encadene**: foto de perfil grande, nombre y «ha encadenado este
  bloque» (o «esta vía»).
- **Piedra con varias fotos**: la foto se desliza, con «1 de 3» y miniaturas que
  dicen qué bloques hay en cada una. La lista va separada por foto y al tocar un
  bloque se va a la suya. Igual dentro de un sector. Al compartir la piedra salen
  todas juntas o se elige una. Modelo: `Block.facesOrDerived()`, ya en `shared`.
- **Mandar cosas en los chats**: el «+» de todos los chats (escuela, rocódromo,
  quedada, grupo y privado) manda un bloque o vía, una escuela con su nota, un
  bloque de board o una quedada. Se toca y se abre.
- **«Aquí ahora» en la lista de chats**: escuelas y rocódromos con gente a menos de
  50 km y las favoritas a cualquier distancia, con los km. Sin ubicación, solo favoritas.
- **Tira de pendientes de admin**: se arrastra sin abrir nada al soltar.

Dato: hoy «Aquí» se puede pulsar desde cualquier sitio y dura 10 horas; ni la app
ni el servidor miran la distancia. **Decidido el 2026-12-23**: para
marcar «Aquí» hay que estar a menos de 2 km del rocódromo o de 5 km de la escuela.
Lo pulsa siempre la persona, nunca se marca solo por proximidad. Al chat se entra y
se escribe desde cualquier sitio, buscándolo o desde la lista, sin marcar «Aquí».

## De dónde sale cada cosa

| Trozo | Android | iOS | `shared` |
|---|---|---|---|
| Vías y bloques | `schools/ExploreLineRows`, `ExploreLinesViewModel`, `SchoolFiltersBar` | `ExploreLinesViewModel` | `ExploreLinesUseCase`: agrupar por sector y rango de grado |
| Guía y piedra | `detail/guide/SchoolGuideSectors`, `components/BlockLineItem` | sus equivalentes | progreso por sector |
| Hecho | `detail/PendingTickSheet` y la hoja de encadene | su equivalente | recordar «compartir en el feed» |
| Tiempo | `components/ForecastBody` | `SchoolForecastViews` | `Forecast`: 24 horas por día |
| Compartir | `core/ui/share/*` | `ShareProfileImage` y afines | textos y datos de la imagen |
| Chats | `feature/chat`, `SchoolChatScreen`, `GymChatScreen` | `ChatListView` y afines | tarjeta de bloque a partir del enlace |
| Rocódromos | `gyms/GymMarkerIcons` | `Gyms/GymMarkerRenderer` | — |

## Estudio del 2026-12-23: qué hay y qué falta

### Ya existe (solo cambia la pantalla)

- **24 horas de siete días**: el servidor manda todas las horas desde las 00:00 de hoy.
- **Feed**: cada publicación trae foto, línea, grado, escuela y piedra.
- **Listas de vías**: traen foto, línea, sector, repeticiones, y vídeos con altura.
- **Varias fotos por piedra**: `Block.facesOrDerived()`.
- **Agrupar por sector y filtrar**: `SchoolLinesExplorer`, ya en `shared`.
- **Capturas de mapa satélite**: la guía en PDF ya las hace en las dos apps.
- **Enlaces que abren la app**: escuela `/s/e/`, bloque o vía `/s/v/`, quedada
  `/s/q/`, publicación `/s/p/`, perfil `/s/u/`.

### Falta en el servidor (todo añadido, sin tocar lo que usan las apps de ahora)

1. **Gente ahora**: `GET /api/presence/nearby?lat&lon&radiusKm=50`, escuelas y
   rocódromos con cuántos hay, más las favoritas. Hoy solo se puede preguntar
   sitio por sitio. Una consulta agrupada por tabla; las tablas ya tienen índice.
2. **«Aquí» con distancia** (2 km rocódromo, 5 km escuela): `lat`/`lon` opcionales al marcar.
   Las versiones instaladas no los mandan y tienen que seguir funcionando.
3. **Número de comentarios por bloque** en `/api/search/lines`, contados de una vez.
4. **Perfil público o privado del autor** en el feed, para no ofrecer compartir el
   encadene de una cuenta privada.
5. **Enlace a un bloque de board**: no hay ruta `/s/` para ellos.

### Falta en las apps

- **Tarjetas en los chats**: el mensaje lleva el enlace de siempre y la app nueva lo
  pinta como tarjeta. Quien tenga una versión vieja ve el enlace y puede abrirlo.
  La lógica (enlace → tarjeta) va en `shared`, una sola vez.
- **Responder en el chat de escuela y rocódromo**: hoy `SchoolChatService.Message`
  no guarda a qué se responde; los chats privados y de grupo sí. Las reglas de
  Firestore del repo (`origin/main`) ya admiten los campos nuevos: no hay que tocarlas.
  Tope de texto: 500 letras en escuela y rocódromo, 1000 en el resto.
- **Cápsula flotante sobre el mapa siempre abierto**: pieza nueva, en
  `core:designsystem` y su gemela en iOS. Sustituye a las pantallas en lista.
- **Las tres imágenes de compartir**, con el crédito del mapa que pide Esri.

### Riesgos

- `SchoolListScreen`, `MainScreen`, `SchoolMap`, `SchoolListView` y `MapLibreView`
  están entre 574 y 599 líneas: hay que partirlos **antes** de añadir nada.
- Un mapa siempre vivo gasta memoria y batería: un solo mapa compartido entre
  pestañas, y medir fluidez en el Xiaomi en la primera pieza, no al final.
- El viento (`feature/viento`) no está en `main`. El rediseño sale de esa rama.
- Firestore es el mismo en pruebas y en producción: los mensajes de prueba los ve gente real.

### Cómo se hace

Rama nueva `feature/rediseno-flotante` desde `feature/viento`. Cada pieza va
completa (servidor en `develop`, `shared` con pruebas, Android, iOS), se compara con
la maqueta y la app sigue funcionando entera al acabarla. A `main` va todo junto.

## Fallos de la app actual que se arreglan de paso

1. `ShareConditionsImage.kt`: el enlace de App Store lleva `id0000000000`; el bueno es `id6785776686`.
2. La imagen del perfil repite el nombre de usuario.
3. La imagen de un bloque sale con el nombre de la piedra, sin logo ni sector y sin resaltar la línea.
4. En Android, las imágenes para compartir no usan las letras de la app.
5. En Boards, los números del filtro de ángulo no cuadran.
6. Hoja de títulos con fondo lila; «Morad» y «Amarill» cortados; la cabra tapa «Entreno».
7. Por confirmar: `MiniTopoThumbnail` recorta la foto pero no la línea, que puede salir desplazada.

## Orden

0. Partir los ficheros al límite, cápsula flotante y mapa único. Medir en el Xiaomi.
1. Escuelas, vías y bloques, y rocódromos.
2. Escuela por dentro, guía, sector y piedra con varias fotos.
3. Hecho, comentarios y vídeos con altura.
4. Quedadas y chats: tarjetas, responder y gente ahora.
5. Feed, radar y tiempo con 24 horas.
6. Perfil, estadísticas y las imágenes de compartir.
7. Cumbri. 8. Admin (solo iOS).
9. Pruebas completas: emulador, TestFlight y los dos móviles de Álvaro.

## Añadido el 2026-12-23 (Álvaro)

- **Compartir una sola línea**: en la piedra, cada fila lleva su botón de compartir (junto a vídeo, comentarios y proyecto). Sale su trazado grueso y con el color del grado, y el resto fino. El botón de la cabecera comparte la piedra entera, con todas las líneas dibujadas. Android e iOS.

## Añadido el 2026-12-23 (segunda ronda, viendo la app)

- **Al compartir, la línea lleva siempre su número arriba y su salida abajo** (PIE, SIT…), en las tres imágenes, con una
  línea o con la piedra entera, y también al compartir desde el feed.
- **Las fotos de las piedras van enteras, a todo el ancho y con su altura real**: ni recortadas, ni con franjas, ni con
  fondo desenfocado. Al pasar de una a otra, la altura acompaña al dedo. Vale para la piedra y la guía por sectores.
- **El sector va en grande** debajo de la foto; la escuela y la roca, en pequeño debajo.
- **Compartir** es el cuadrado con la flecha hacia arriba en las dos apps (`IosShare` / `square.and.arrow.up`).
- **Proyecto** es una P en un círculo, hueca o rellena (`ProjectIcons` / `p.circle` y `p.circle.fill`). La bandera se queda solo
  para denunciar.
- El globo de **comentarios** lleva su número y se pone terracota si hay alguno.
- **Hecho**: tocar uno ya hecho abre la misma página para corregirlo, con «Quitar de mi diario».
- **Paridad absoluta**: iconos, textos, medidas y colores iguales en iOS y Android.
- **Todos los iconos, como los del iPhone** (compartir, chats, perfil, avisos, mapa…). En Android salen de `CumbreIcons`
  (`core:designsystem`), dibujados por nosotros con la misma forma porque los de Apple no se pueden usar fuera de sus sistemas.
  Icono nuevo en Android: se añade ahí con el nombre de su gemelo de iOS, no se coge de Material.

## Aportar, proponer y editar (pedido por Álvaro el 2026-12-23)

No estaba en la maqueta: se hace en el mismo estilo flotante, sin perder ninguna opción de hoy.

| De dónde se entra | Qué se puede hacer |
|---|---|
| «Aportar», en la cabecera de Escuelas | Una piedra desde una foto (la foto dice la escuela) · una escuela nueva |
| «Proponer», en el mapa de la escuela | Piedra · piedra desde una foto · parking · sector · seguir una piedra a medias |
| «Proponer», apartado Corregir | Posición de lo que se toque en el mapa · nombre de la escuela · estilo (bloque, vía o los dos) |
| Dentro de una piedra | Añadir líneas y fotos · ordenar fotos · corregir nombre, grado, inicio y trazo de una línea · trazar el muro |
| Rocódromo | Avisar de datos mal o que faltan |
| Perfil | Mis propuestas y mis contribuciones |

Pantallas que cambian:
1. **Elegir qué proponer**: hoja flotante en dos grupos, Añadir y Corregir, con icono y una frase por opción.
2. **Colocar en el mapa**: el mapa no se tapa; barra flotante con el paso y los botones Cancelar y Seguir.
3. **Piedra nueva y añadir líneas**: a pantalla completa, foto a todo lo ancho con sus líneas y tarjetas por línea (número, nombre, grado, inicio).
4. **Dibujar la línea**: foto entera y herramientas flotantes (deshacer, borrar, unir, ver todas, guardar).
5. **Corregir una línea**: el mismo formulario, con lo que hay ahora a la vista.
6. **Parking, sector, nombre y estilo**: hojas cortas; en las correcciones se ve «ahora» y «propuesto».
7. **Enviado**: aviso con el tiempo de revisión, o «publicado» si es de confianza; sin cobertura, «se envía sola».
8. **Escuela nueva** y **mis propuestas**: tarjetas flotantes.

Se conservan los borradores, el envío sin cobertura, la guía por pasos y el EXIF de la foto. En los textos cuadran la modalidad
(bloque, vía) y los nombres de siempre. Va después de Quedadas y antes de Feed.

### Aportar, proponer y editar: cómo se va a programar (Android, sin empezar el código; 2026-12-23)

- Paquete nuevo `ui/screens/propose/`. Los modelos (`BoulderBloqueForm`, `BoulderDraft`, `EditFaces`, borradores) se quedan en `detail/`.
- `ProposalMapBridge` + los ~20 avisos de `ProposeContributionFlow` se juntan en un solo `ProposalState` sin Compose, con pruebas.
  Pasos: elegir, colocar (toque, se ajusta tocando otra vez, «Seguir»), datos, piedra, trazar muro, nombre, estilo, elegir qué mover, mover, enviado.
- La foto con ubicación entra en «colocar» con el punto ya puesto. Desde el formulario se puede volver a cambiar el sitio sin perder lo escrito.
- La barra de colocar va abajo, como la tarjeta de «Hoy»; el mapa se ve entero.
- Piedra nueva y «Editar líneas» comparten piezas: tira de fotos, foto a todo el ancho con sus líneas, tarjeta por línea (una abierta cada vez), muro y sector.
  Botón de enviar fijo abajo, con la guía de pasos encima. Nada de hojas que se arrastren en formularios largos.
- Los números de línea siguen de una foto a otra, igual que en la ficha (hoy el editor vuelve a empezar en cada foto). La cuenta, en `shared`.
- `EditLineFlow` no se abre desde ningún sitio: lo cubre el editor entero, que se abrirá por la línea elegida.

Fallos vistos al leer el código, por arreglar en este bloque:
- Mover una posición: si el envío falla, no se avisa.
- Piedra guardada sin cobertura: se pierde la orientación (`QueuedBoulder` no la lleva).

### Proponer, versión nueva (maqueta del 2026-12-25; sustituye a lo de arriba donde no coincida)

Maqueta: https://claude.ai/artifact/24b1sRqqTkPoTjXgxWJC5m (copia en `Escritorio\Cumbre rediseno flotante\proponer`).

Decidido por Álvaro:
- Primero la foto y luego el mapa; con ubicación en la foto, la piedra se coloca sola.
- Para colocar o mover se mueve el mapa bajo una punta fija.
- **Los datos de la línea antes que el dibujo** (dibujar primero: no).
- Avisar si ya hay una piedra muy cerca; se puede seguir igual.
- Sector y orientación rellenos solos, y se pueden cambiar.
- «Otra piedra aquí al lado» al acabar.
- Una sola opción de corregir: se toca en el mapa lo que está mal.
- Tiene que servir con varias fotos por piedra y sin conexión, dibujarse bien y ser intuitivo.
- Hay líneas que se cruzan o comparten salida, tramo o final.

Preguntado y sin respuesta todavía: que el trazo se una solo a otra línea al pasar cerca, el tramo común a rayas, y las fotos en una tira arriba.

## Pendiente en iOS (se hace de una vez, con pocas compilaciones)

Android está hecho; todo esto falta en iOS. iOS manda en el aspecto: si algo no encaja, se cambia en los dos.

**Reutilizar de `shared` (no volver a escribirlo en Swift):** `CardHours` (`SchoolListCards:185-223`), `SearchText`, `Decimals`, `Diary`, `NotificationTarget`, `SchoolComparison`,
`MountainBulletin.stormWarning`, `MeetupShareText` (`MeetupDetailParts:12`, `GroupChatView:86`), `HelpCatalog`, `GuideCatalog`, `GearJson.forDiscipline`, `GoalCalculator`, `WorkoutDraft`, `CatalogLabels.scoreLabel`.

**Fallos que ya se arreglaron en Android y siguen en iOS**
- Buscadores sin tildes («albarracin»): `SchoolListViewModel:210`, `SchoolMapViewModel:51,56`, `AddBlockSheet:109,129,140`, `PhotoProposal:403`,
  `ChatListView:145,329`, `NewGroupView:58`, `FollowListView:128`, `WeekendAlertView:60`, `AdminManageTab:39`, `AdminUsersScreens:121,193`, `AdminGymsView:144`.
- Salida de la línea siempre abajo (`TopoRenderer.fromTopToStart`): copia a mano en `TopoPainter.swift` y `TopoSharedSegments.swift` + `TopoSharedTests`.
- Decir la verdad cuando algo falla: `ModerationViews:29-46`, `MeetupDetailView`, notas, favoritos, comentarios, betas, votos, avisos, grupo nuevo.
- Pedir confirmación: entreno (`GymDetailView:84`), comentario y vídeo propios, dejar de seguir.
- Textos falsos de ubicación: `Localizable.strings` (~922 y ~1484, es/en) y `project.yml:141`. En inglés, «school» y nunca «crag».
- Vías y bloques: «No hay vías ni bloques…» y no «escuelas»; si la búsqueda falla, se dice y no se dejan los resultados anteriores.
- Quedada de rocódromo: sin tarjeta de material si no hay nada que llevar; grados en mayúscula.
- Decimales según idioma (`SchoolForecastViews:263`, `L10n:114`), grados en mayúscula también al proponer, nota en minúsculas, plurales.
- Diario y objetivo cuentan lo mismo (línea repetida, una vez). Material por modalidad (`MeetupDetailParts:199`, `GroupChatView:82,172`).
- Escuela guardada entera sin conexión (guía, orientación, favorita), diario y proyectos sin conexión, «Cargando» en los contadores.
- Radar que se refresca el mismo día; el tiempo no se vacía si falla; sin permiso de ubicación no se inventa Madrid.
- Perfil privado: al dejar de seguir se limpia el mapa. Retirar una solicitud pendiente. Borrar la cuenta avisa si falla.
- Enlace de la tienda en las imágenes de compartir; `NotOnIOS.swift` aún lista `weather.compare`.

**Pantallas por hacer:** barra y cabeceras flotantes, Escuelas (mapa y bandeja), escuela por dentro (Mapa, Guía, Tiempo, Notas), piedra, sector,
hecho, proponer/editar (todas las hojas), Tiempo y radar, Feed, comentarios, ranking, Quedadas (lista, detalle, crear, aviso), Chats, avisos, comparar,
aproximación, perfil (diario, proyectos, escuelas, paredes, logros, material, título, objetivo, ajustes, compartir), personas, rocódromo (ficha, entreno,
historial, aviso de error, nuevo), entrada, bienvenida, esqueletos, imágenes de compartir (escuela, estadísticas, piedra, línea, perfil), Cumbri.

**Detalles:** iconos propios (también proyecto = P: `GymClimbScreens:73`, `ProfileClimbBlocks:123`, `ProjectsView:65,128`), imágenes de las paredes
(`GymTrainRoutesBoards:34-41`), insignias de tres letras en inglés, la burbuja se esconde si no cabe y deja hueco al final de las listas,
Ko-fi en Ajustes (`SchoolListHeader:185`), «?» de Vías y Rocódromos abre la ayuda, campos nuevos de `FeedPost` (`FeedView:268`).
