# Recorrido de pruebas

Lista fija que Claude repasa cuando cambia algo, en iPhone y Android. Se marca lo tocado y lo que comparta código con ello;
antes de publicar, entera.

## Qué se puede tocar

| Color | Qué es | iPhone y app de Play (datos reales) | Emulador en debug (staging) |
|---|---|---|---|
| 🟢 | Solo mirar y navegar | Sí, sin preguntar | Sí |
| 🟡 | Cambia algo solo tuyo y se deshace | Solo avisando antes, y se deshace al momento | Sí |
| 🔴 | Lo ve otra gente o no se deshace | **Nunca** | Sí, borrando después la basura |

🔴 incluye: publicar, comentar, dar «me gusta», seguir, escribir en chats, proponer o editar piedras, enviar avisos,
apuntarse a quedadas, borrar cualquier cosa, cerrar sesión, borrar la cuenta y **todo el panel de admin**. Excepción (Álvaro, 2026-12-13): con la usuaria **Manuela** (su madre) se puede probar lo que sea entre dos personas (chat, seguir, avisos), con pocos mensajes y marcados «prueba». Nada visible para más gente.

## Pantallas

| # | Color | Qué se hace | Qué debe pasar |
|---|---|---|---|
| 1 | 🟢 | Abrir la app desde cerrada | Sale la última pestaña sin pantalla en negro |
| 2 | 🟢 | Escuelas: deslizar arriba y abajo | Sin tirones; nada cortado ni tapado |
| 3 | 🟢 | Buscar una escuela y una vía | Salen resultados y se abren |
| 4 | 🟢 | Mapa: abrirlo, moverlo, ampliarlo | Los puntos cargan y responden |
| 5 | 🟢 | Filtros: abrir, cambiar, ✕, cerrar | El mapa y la lista cambian; se limpia todo |
| 6 | 🟢 | Vías/Bloques con grado y orientación | La lista respeta el filtro |
| 7 | 🟢 | Detalle de escuela: tiempo, mapa, capas | Todo carga; volver deja la lista donde estaba |
| 8 | 🟢 | Abrir piedras con foto y líneas | Foto y líneas encajan |
| 9 | 🟢 | Radar: mover la línea de tiempo | La lluvia se anima |
| 10 | 🟢 | Feed: deslizar, cambiar filtros, abrir un perfil | Fotos cargan; sin saltos |
| 11 | 🟢 | Quedadas: lista y detalle | Carga y se puede volver |
| 12 | 🟢 | Perfil propio y ajeno, estadísticas | Nombre y botones sin taparse |
| 13 | 🟢 | Lista de chats y notificaciones, sin escribir | Cargan |
| 14 | 🟢 | Ayuda «?» en cada pantalla | La guía avanza y se cierra |
| 15 | 🟡 | Marcar y desmarcar una favorita | Se queda como estaba |
| 16 | 🟡 | Modo oscuro y volver | Textos legibles |
| 17 | 🟡 | Proponer piedra hasta antes de Enviar y descartar | La guía avanza paso a paso; no se envía nada |
| 18 | 🔴 | Publicar, comentar, chatear, apuntar ascenso, aportar | Solo en staging |
| 19 | 🟢 | Sin conexión: escuela guardada (pide ayuda para el modo avión) | Se ve sin cerrarse |

## Rendimiento

Mismos pasos siempre, para comparar entre versiones: abrir desde cerrada, deslizar Escuelas, abrir una escuela, abrir una
piedra, deslizar Feed, Perfil. Se apunta CPU y memoria (iPhone) y arranque y memoria (Android). Los tirones solo se miden
en un Android físico; en iPhone se miran a ojo.

| Fecha | Versión | Aparato | Memoria | CPU en uso | Arranque |
|---|---|---|---|---|---|
| 2026-12-13 | antes de 7.4 | iPhone 14 | 80–94 MB | 30–48 % | sin medir |
| 2026-12-13 | 7.4 (medición) | Emulador Pixel 7 | ~130 MB | — | ~0,9 s |

## Cómo se maneja cada uno

Atajo del iPhone: `bash /c/Users/rouma/ios-perf/ios.sh` (un gesto, medida y captura). Trucos en `ios-perf\MANEJO.md`.

- iPhone: `C:\Users\rouma\ios-perf\venv\Scripts\pymobiledevice3.exe` con `--userspace`. Captura `developer dvt screenshot`,
  toque `developer core-device hid tap X Y`, deslizar `hid drag X1 Y1 X2 Y2` (coordenadas de 0 a 1), CPU y memoria
  `developer dvt sysmon process single`. Hace falta cable y desbloqueado.
- Android: `adb` (capturas, toques, `dumpsys gfxinfo` y `meminfo`) y Maestro.
- Antes de cada toque en el iPhone se mira la captura; no se toca a ciegas. No se encadenan varios gestos en un
  mismo comando: un deslizamiento puede abrir algo y los toques siguientes caen en otra pantalla.
