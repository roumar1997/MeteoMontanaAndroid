# Ronda 388 — fallos y cambios pedidos (2026-12-25)

Fuentes: pasada de Álvaro por el TestFlight 387 y prueba de Claude en su iPhone. Todo va en las dos apps, con los mismos textos, orden y
aspecto, y en UN solo TestFlight. Marcar cada punto al terminarlo (hecho / probado en Android / probado en iPhone).

## P. Proponer una piedra
- P1. «Aportar» → Piedra (cámara o galería): elegida la escuela (o sabida por la foto) solo se abre la escuela. Tiene que seguir el proceso con esa foto.
- P2. Dentro de la escuela, «Hacer la foto ahora» no hace nada: la cámara se presenta mientras la hoja se cierra y iOS lo descarta. Sin permiso de
  cámara tampoco avisa. Lo mismo para galería, avisos y compartir. Al cancelar la cámara con fotos ya puestas se vuelve a las fotos.
- P3. Orden: foto → si la foto dice dónde, la piedra se coloca sola; si no, LO PRIMERO es colocarla en el mapa → «¿Empezamos con las líneas?» / más
  fotos → líneas foto a foto → resumen → enviar. En el resumen se puede cambiar el sitio. Se sigue preguntando «¿Es la misma piedra?» si hay otra al lado.
- P4. Al colocar, el mapa empieza ya cerca, para que se aprecie la roca. Al cancelar vuelve exactamente a donde estaba.
- P5. El nombre de cada línea se escribe donde pone «Sin nombre», no en un campo de abajo.
- P6. La página de dibujar sale en oscuro con la app en claro: tiene que seguir el tema.
- P7. El botón «Repasar» pasa a «Seguir».
- P8. El resumen obliga a deslizar muchísimo: más compacto, con «Enviar» siempre a la vista y la orientación recogida.
- P9. Botón «Guardar» para dejarlo a medias y seguir otro día; varias a la vez. En «Mis propuestas»: «A medias» y «Esperando conexión».
- P10. Sin conexión: se guarda y sale solo, una sola vez. Fallos de la cola: ruta absoluta de la foto en iOS, dos vaciados a la vez, iOS no envía al
  volver la red, 4xx reintentado para siempre, fotos que se resuben, corte a mitad = «falló», tipos desconocidos borrados, «guardada» sin guardar.
- P11. «Tienes cambios sin enviar» falso al entrar en una piedra con fotos nuevas, y fotos duplicadas.
- P12. Volver con el gesto desde el resumen pregunta bien, pero abre el dibujo por detrás.
- P13. «Mis propuestas» no dice qué es cada una ni se puede tocar: miniatura, nombre, qué cambia, y tocar lleva a la piedra, el sector o la escuela.

## E. Escuela, piedra, encadenes y Feed
- E1. No se puede desmarcar un encadene desde la piedra: pulsar el ✓ ya hecho abre otra vez «apuntar». Tiene que dejar quitarlo.
- E2. «Compartir en el Feed» sale QUITADO por defecto; sin marcarlo no se publica.
- E3. Tocar en el Feed un encadene recién publicado se queda cargando para siempre. Ninguna carga puede quedarse sin fin: error y reintentar.
- E4. Tres filas «¿Hacia dónde mira?»: una sola.
- E5. El sol de la pared está abajo del todo: arriba, junto a la foto (más baja si hace falta) y sin deslizar.
- E6. Chips de sector y parking: solo llevan el mapa hasta allí. Tocar el pin: tarjeta corta con «Cómo llegar» y, quien puede, editar (nombre y
  posición). Sin listas de sectores. Mirar cómo era en main.
- E7. El chip de orientación es un circulito minúsculo; la hoja de orientación deja un hueco vacío.
- E8. Cabecera de la escuela: favorita, descargar/guardada, cómo llegar, procesionaria, ayuda y lo demás a la vista, no en «…». Que se distinga si
  está guardada sin conexión.
- E9. El icono de la procesionaria es una hormiga: vuelve el nuestro.
- E10. Número y salida cambiados en iOS si la línea se dibuja de abajo arriba (falta `fromTopToStart`).

## L. Listas, mapas y burbuja
- L1. En Escuelas, al bajar desaparece la barra de arriba (Aportar, chats…): se queda.
- L2. Vías y bloques: los grados se eligen tocándolos (uno, o primero y último), no con la barra. Filtro «con vídeo» independiente de la altura.
- L3. Mis bloques de una escuela: grados y buscador en la primera pantalla, sin pasar por «Todo lo de la escuela».
- L4. Mapa del perfil: todas mis escuelas a la vista, ninguna bajo las tarjetas.
- L5. Tiempo, «Tu ubicación»: mucho más cerca, que se reconozca el pueblo.
- L6. La burbuja de Cumbri se puede volver a mover y recuerda su sitio; no tapa botones; también en la piedra. Se quedaba en una posición vieja.
- L7. «Buscar gente» rota si alguien está en «Te siguen» y en «Recientes» (ids repetidos en la lista perezosa). Buscar el mismo patrón en toda la app.
- L8. Admin: mapa de escuela nueva con el estilo de siempre; la burbuja tapa «Aprobar» y «Aplicar».

## R. Revisión
- R1. Comparar main con esta rama, función a función, y recuperar lo que se haya perdido.
- R2. Probarlo todo en Android; después TestFlight y iPhone.

## V. Recuperado al comparar con la app publicada (sale de R1)
- V1. (L) Mapas de Escuelas, Vías y bloques y Rocódromos: al tocar un pin sale allí mismo, sobre el mapa, una tarjeta corta (nombre, índice y lo esencial) con «Ver escuela» (o «Ver rocódromo»), «Cómo llegar» y «Corregir». La lista no se desliza sola. Se cierra tocando el mapa o con la X; otro pin la cambia; el pin elegido se queda a la vista. Quedadas, igual, con «Ver quedada».
- V2. (L) Limpiar filtros quita el límite de distancia también en iOS (volvía a 50 km). Vías y bloques: tirar para recargar repite la búsqueda en Android.
- V3. (L) Comparar favoritas a mano sin tener que filtrar antes.
- V4. (L) Estadísticas: tocar un día filtra el panel, filtro por grado y «Todo» (roca y rocódromo juntos).
- V5. Descartado por Álvaro (2026-12-25): el rocódromo habitual no hace falta en el perfil. La racha sigue en Estadísticas.
- V6. (L) Mapa de Quedadas: el pin dice cuántas hay si es más de una.
- V7. (E) Tiempo de la escuela: vuelven las condiciones de ahora (nubes, rocío, probabilidad de lluvia).
- V8. (E) Caminos a pie: acceso a la vista y «Comprobado / Sin comprobar» en cada uno.
- V9. (E) Guía: «Ver en el mapa» y «Cómo llegar» en cada piedra.
- V10. (E) Línea sin nombre: «Vía N», como en el diario.
- V11. (E) El chat de la escuela se actualiza solo o deja recargar: comprobarlo.
- Decisión pendiente de Álvaro: votar en contra un comentario (hoy solo hay corazón).
