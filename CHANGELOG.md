# Registro de cambios

Todos los cambios notables de Sonoteca (paquete `musicapp`) se documentan aquí.
El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[versionado semántico](https://semver.org/lang/es/) mientras esté en alfa (0.x: la interfaz y la base de
datos pueden cambiar entre versiones; la base se migra sola con `PRAGMA user_version`).

## [Sin publicar]
**Android y sincronización: biografía y fotos de los artistas en el móvil** (petición de Pablo). Se numerará al publicar.
- **Ficha del artista, parte 1: el servidor** (el móvil aún no la usa). Nueva ruta `GET /v1/tracks/{uuid}/artist-info` con `name`, `bio`, `bio_source`, `bio_url`, `bio_lang` y `rev`: la biografía del **artista de álbum** de la pista, tal como la tiene guardada el escritorio (404 si no tiene; no consulta ninguna fuente externa). El manifiesto añade `artist_rev` por pista (huella corta de esa biografía, `null` si no hay), para que el móvil solo vuelva a pedirla cuando cambie. Cambios compatibles (la API sigue en v1). Código nuevo: `sync/artist_info.py`; pruebas nuevas: `tests/test_sync_artist_info.py` (7). `docs/SYNC.md` actualizado. La foto no cambia (sigue en `/v1/tracks/{uuid}/artist`).
  Verificado aquí con **pytest real**: 113 pruebas de sincronización y letras en verde, y `ruff` limpio. El móvil, sin tocar en esta entrega.
  Datos de Pablo (base de pruebas): 204 de 380 artistas tienen biografía y solo 7 fotos descargadas; la base real tiene 311 de 368 y 158 fotos. El móvil mostrará lo que haya en la base que sincroniza («Sin biografía» donde falte).
- **Ficha del artista, parte 2: el móvil baja y guarda las fichas** (todavía no se ven: la vista del artista es la parte 3).
  - Al **sincronizar**, para los artistas de álbum con música descargada, el móvil compara la `artist_rev` del manifiesto con la que tiene guardada y pide la ficha solo si es nueva o cambió; borra las de artistas que ya no tienen música descargada o cuya biografía quitó el escritorio. Al **descargar**, pide la de los artistas que aún no tiene (un 404 se ignora). Un fallo de red no hace fallar ni la sincronización ni la descarga (se reintenta la próxima vez; con una caída de conexión no insiste con el resto).
  - Se guardan en `files/artist-info/<clave>.<revisión>.json` (la clave es el SHA-1 del nombre del artista de álbum: el nombre nunca llega al sistema de archivos). **Sin Room: sin migración.** Solo se añade una consulta al DAO (`downloadedArtistSamples`).
  - «Última sincronización» y el mensaje de descarga dicen cuántas fichas se guardaron («Se guardaron las fichas de 9 artistas.») y cuántas hay en el teléfono («Fichas de artistas en el teléfono: 12.»).
  - Código nuevo: `artists/ArtistPlan.kt` (qué bajar y qué borrar, puro), `ArtistFiles.kt`, `ArtistModel.kt` (modelo y lector del JSON) y `ArtistInfoStore.kt`. `ManifestTrack.artistRev`, `SyncApi.artistInfo()`.
  - Verificado aquí: sintaxis de todo `main/java` con el compilador real de Kotlin, `tools/check_imports.py` (0 problemas) y **83 comprobaciones ejecutadas con el compilador real** de las pruebas puras (`ArtistPlanTest`, `ArtistFilesTest` —con el hash real de `CoverKeys`— y `SyncTextTest`). **No ejecutadas aquí** (necesitan `org.json` de Gradle; las ejecuta la CI): `ArtistInfoParserTest` y `ManifestArtistRevTest`, cuyo JSON sale del servidor real. **SIN compilar ni probar Gradle/Room.**
- **Ficha del artista, parte 3: la vista del artista** (Descargado ▸ «Ir al artista» y la vista que se abre desde ahí).
  - Arriba de las canciones, la **foto grande** del artista (o, si el escritorio no tiene foto, la portada de un álbum suyo, como en el resto de la app) y su **biografía**, plegada a 5 líneas con «Leer más» / «Leer menos» si pasa de 280 caracteres. Debajo, «Fuente: Wikipedia (es)» con un botón «Abrir» que lleva al enlace (los textos de Wikipedia piden citar la fuente). Si el escritorio no tenía biografía: «Sin biografía.». La vista de un **álbum** no cambia.
  - La foto grande es una imagen aparte de la miniatura: se pide al escritorio al abrir la vista, se reduce a 1000 px de lado mayor **sin recortar** y se guarda en `files/covers` (clave `…-l`), así que la segunda vez se ve sin conexión. Las miniaturas de siempre (320 px, recorte cuadrado) no cambian: `CoverLoader.load` recibe ahora el tamaño y si recorta, con los valores de antes por defecto.
  - Código nuevo: `ui/ArtistHeader.kt` y `artists/ArtistText.kt` (cuándo plegar la biografía y cómo rotular la fuente, puro). `CoverKeys.large`, `CoverThumb(maxPx, square)`, `MainViewModel.artistInfoFor`.
  - Verificado aquí: sintaxis de todo `main/java` con el compilador real de Kotlin, `tools/check_imports.py` (0 problemas) y **32 comprobaciones ejecutadas con el compilador real** de `ArtistTextTest` y `CoverKeysTest` (con la clave nueva). **SIN compilar ni probar Compose/Gradle**: mis dudas son el cabecero dentro de la lista (`item` con una lambda composable opcional) y cómo se ve la foto grande (220 dp de alto, recortada por los lados).

## [1.0.30] - 2026-12-09
**Letras y traducciones en el móvil — parte 1: el servidor** (petición de Pablo: letras, y también las traducciones). El móvil aún no las usa: esta entrega solo prepara el servidor.
- **Decisión de diseño**: el móvil **no vuelve a leer el LRC**. El servidor manda las líneas ya armadas como las arma el escritorio (`core.lyrics.build_lines`) y las traducciones alineadas línea por línea con ellas; así no puede desalinear una traducción por interpretar el LRC distinto, y no hay que reescribir y mantener un segundo lector en Kotlin.
- `GET /v1/tracks/{uuid}/lyrics` conserva `synced_lrc`, `original_text` y `language` y **añade** `synced`, `lines` (`[{"t": ms, "text": …}]`, `t = -1` si no hay tiempos), `translations` (`[{"lang", "provider", "lines"}]`, solo las alineadas) y `rev`.
- El **manifiesto** anuncia `lyrics_rev` por pista (`null` si no hay letra): una huella corta de la letra y de todas sus traducciones, igual a la `rev` de la ruta. Así el móvil volverá a pedir la letra solo cuando cambie (p. ej. si se tradujo después de bajarla). Se calcula con dos consultas para todo el catálogo.
- Cambios compatibles (la API sigue en v1; un móvil anterior ignora los campos nuevos). `docs/SYNC.md` actualizado.
- Código nuevo: `sync/lyrics_payload.py`. Pruebas nuevas: `tests/test_sync_lyrics.py` (9).
- Verificado aquí con **pytest real**: 106 pruebas en verde (las de sincronización —servidor, manifiesto, portadas, mezcla, reproducciones, esquema— y las de letras del escritorio), y `ruff` limpio. El móvil, **sin tocar** en esta entrega.
- **Parte 2: el móvil baja y guarda las letras y sus traducciones** (todavía no se ven: la pestaña «Letras» es la parte 3).
  - Al **sincronizar**, para lo ya descargado, el móvil compara la `lyrics_rev` del manifiesto con la que tiene guardada y baja la letra solo si es nueva o cambió (p. ej. se tradujo después de bajarla); borra las letras de lo que ya no está descargado o cuya letra quitó el escritorio. Al **descargar** pistas, baja también sus letras. Un fallo de red al bajar letras **no hace fallar** ni la sincronización ni la descarga (se reintenta la próxima vez; con una caída de conexión no insiste con el resto).
  - Se guardan en `files/lyrics/<uuid>.<revisión>.json` (el JSON del servidor; la revisión va en el nombre para saber qué hay sin leer los archivos). **No usa Room: sin migración.** Solo se añade una consulta al DAO (`downloadedWithLyrics`).
  - El resumen de «Última sincronización» dice cuántas letras se guardaron («Se guardaron las letras de 12 pistas.») o de cuántas no se pudo bajar, y **siempre termina con «Letras en el teléfono: N.»** cuando hay alguna, aunque no haya novedades. El mensaje de **descargar** también dice cuántas letras se guardaron junto con las pistas («Descargadas 4 pistas (12 MB). Se guardaron las letras de 3 pistas.»). Se añadió para poder comprobar en el teléfono que funciona antes de que exista la pestaña «Letras».
  - Código nuevo: `lyrics/LyricsPlan.kt` (qué bajar y qué borrar, puro), `LyricsFiles.kt` (nombres de archivo seguros), `LyricsModel.kt` (modelo y lector del JSON, sin interpretar LRC), `LyricsStore.kt` (archivos). `ManifestTrack.lyricsRev`, `SyncApi.lyrics()`.
  - Verificado aquí: sintaxis de todo `main/java` con el compilador real de Kotlin, `tools/check_imports.py` (0 problemas), `ruff` limpio y **64 comprobaciones ejecutadas con el compilador real** de las pruebas puras (`LyricsPlanTest`, `LyricsFilesTest` y `SyncTextTest`). **No ejecutadas aquí** (necesitan `org.json` de Gradle; las ejecuta la CI): `LyricsParserTest` y `ManifestLyricsRevTest`, cuyos JSON salen del servidor real. **SIN compilar ni probar Gradle/Room/Compose.**
- **Parte 3: la pestaña «Letras» del reproductor ampliado** (con las traducciones; decisión de Pablo: la traducción va debajo de cada línea).
  - «Letras» se activa cuando la pista tiene letra guardada en el teléfono; reemplaza a la portada grande (el conmutador «Portada / Letras» de siempre).
  - **Sincronizada**: la línea que suena va resaltada (color de acento y negrita), la lista se desplaza sola cuando cambia de línea y **tocar una línea lleva la canción a ese punto**. Si la persona se desplaza a mano, la lista vuelve a colocarse en la siguiente línea. **Sin tiempos**: solo el texto. Una línea vacía sale como «♪».
  - **Traducciones**: cada línea lleva **debajo** su traducción, en letra más pequeña y apagada. Un chip «Traducción · ES» por idioma disponible; tocar el elegido la oculta. La elección (activada y el idioma) se recuerda de una pista a otra; si el idioma ya no está, se usa la primera.
  - La letra se lee del archivo guardado, fuera del hilo principal (`SyncRepository.lyricsFor`). Qué línea suena y qué traducción se ve es lógica pura (`lyrics/LyricsLookup.kt`, `LyricsLookupTest`: 4 pruebas; sus 17 comprobaciones, ejecutadas con el compilador real de Kotlin).
  - La vista es `ui/LyricsView.kt`. **SIN compilar ni probar Compose**: mis dudas son el desplazamiento automático (`animateScrollToItem`) y una lista dentro de la hoja del reproductor, que tiene una altura fija de 340 dp.
- **Descargas que no se podían borrar ni reproducir** (Pablo vio «No se pudo borrar 1» y «No se puede reproducir…»). Diagnóstico con `adb` sobre su teléfono: en `Music/Sonoteca` había un archivo con `owner_package_name=NULL` (sin dueño: una instalación anterior de la app lo creó) y la lista de descargas anotaba muchas más pistas de las que existían en MediaStore (fantasmas). Causa (mía): el manifiesto no pedía `READ_MEDIA_AUDIO`, así que Android solo dejaba a la app tocar lo que **esta instalación** creó; lo de una instalación anterior no se podía leer ni borrar, y la base seguía diciendo «descargada», por lo que tampoco se volvía a bajar.
  - **Permiso de leer audio** (`READ_MEDIA_AUDIO`; `READ_EXTERNAL_STORAGE` hasta Android 12): se pide al abrir la app. Con él, los archivos huérfanos de `Music/Sonoteca` se ven y se reproducen.
  - **Borrado con la confirmación del sistema**: lo que Android no deja borrar a esta instalación (`SecurityException`) ya no cuenta como fallo; se pide al sistema con su diálogo «¿Permitir que Sonoteca borre…?» (`MediaStore.createDeleteRequest`, Android 11+). Si se concede, se borran y se olvidan; si no, el aviso lo dice. Antes de Android 11 el aviso explica que hay que borrarlos desde la app Archivos.
  - **Descargas fantasma**: al **sincronizar** y al preparar una **descarga**, las pistas anotadas cuyo archivo ya no existe en MediaStore se quitan de la lista (así se pueden volver a bajar). Solo actúa con el permiso de leer audio, para no confundir un archivo sin dueño con uno que ya no existe; si no se puede saber, no toca nada. El resumen de sincronización lo cuenta («Se quitaron 8 descargas cuyo archivo ya no estaba en el teléfono.»).
  - El aviso de borrado dice ahora el **motivo** del primer fallo.
  - Verificado aquí: sintaxis de todo `main/java`, `tools/check_imports.py` (0 problemas) y los textos nuevos ejecutados con el compilador real de Kotlin. **SIN compilar ni probar Gradle/Room ni el diálogo del sistema** (no se puede probar aquí): mis dudas son `createDeleteRequest` con archivos sin dueño y el permiso en HyperOS.
- **Corrección tras el primer push de lo anterior (no compilaba)**: `SyncRepository.kt` importaba `android.Manifest` (para el permiso de audio) y ese nombre chocaba con `net.Manifest`, el manifiesto de sincronización («Conflicting import: imported name 'Manifest' is ambiguous», 12 errores en cascada). Error mío: ahora usa el nombre completo `android.Manifest.permission…`. `tools/check_imports.py` también avisa de **dos imports con el mismo nombre corto** (probado: detecta este caso y el de un import de proyecto que falta).
- **Al borrar o perderse descargas, la cola del reproductor se limpia** (Pablo: «ni la canción se quitó del reproductor ni la cola se vació, y daba error por cada canción»). Tras borrar, tras sincronizar y al preparar una descarga, se quitan de la cola las pistas que ya no están descargadas, incluida la que suena; si la cola se queda vacía, el reproductor se para. Qué quitar es lógica pura (`QueueMoves.indicesNotIn`) con prueba (6 pruebas en `QueueMovesTest`; 25 comprobaciones ejecutadas con el compilador real de Kotlin).
- **Arreglos pequeños vistos en el POCO**: las sub-pestañas de Descargado salían cortadas («Artista», «Álbum»; ahora letra más pequeña y menos relleno) y el mini decía «Elige una pista para re…» (ahora «Elige una pista»).
- Datos de Pablo: 216 pistas con letra (205 sincronizadas) en la base de pruebas y 260 (247) en la real.

## [1.0.29] - 2026-12-07
**Escritorio: «Solo reproducir», confirmación antes de actualizar la biblioteca, portadas más robustas, nombres completos en la cuadrícula y letras en segundo plano.** Python + QML; el esquema de la base **no cambia** (sigue en v10).
- **Soltar archivos o carpetas en la ventana** (`core/dropped.py`, `DropDialog.qml`): «Agregar a la biblioteca» (con casilla para crear también una lista) o **«Solo reproducir»**: pistas temporales solo en memoria (`core/temp_tracks.py`, ids negativos): no entran en la biblioteca, no cuentan reproducciones, no se restauran al reabrir y sus menús (tags, listas, letra, quitar) quedan desactivados. «Guardar la lista actual como lista» con temporales las agrega antes a la biblioteca; si alguna está en un dispositivo externo avisa y no guarda. **Agregar o guardar anula las exclusiones** («carpeta quitada de la biblioteca») que cubren lo soltado (salvo en dispositivos externos), porque si no el siguiente «Buscar música» las borraría, y avisa qué se reincluyó.
- **Actualización de la base con permiso y vuelta atrás** (`core/migration_notice.py`, `core/db_restore.py`): si la base es de un formato anterior (p. ej. v9) sale la ventana **«Hay que actualizar tu biblioteca»** ANTES de convertirla (cerrar o «Ahora no» no cambia nada). **Archivo ▸ Restaurar copia anterior…** y `sonoteca db-restore [--esquema N] [--yes]` vuelven a una copia `library.db.v<N>.bak`; la base actual se aparta en `backups/antes-de-restaurar-<fecha>/` y **no se borra nada**. La ventana de error de arranque ofrece el mismo botón y los mensajes explican cómo volver atrás. `SONOTECA_AUTO_MIGRATE=1` salta la pregunta (automatización); la consola sigue migrando sola, con copia.
- **Portadas** (`online/cover_sources.py`, `online/coverart.py`, `online/harvest.py`): la ventana de búsqueda distingue «no tiene portada» de **«no se pudo cargar»** (con botón **Reintentar**) en vez de dibujar siempre «sin portada»; si falla el tamaño de 1200 px se prueba el de 500 px; el lote **hace pausas (30/90/180 s) en vez de abortar** tras 5 errores seguidos. **Respaldo opcional fanart.tv** (`online/fanart.py`): solo se usa si pones tu clave en Ajustes ▸ Internet, por el mismo id de MusicBrainz; desactivado por defecto. Evaluados y descartados: Deezer (su guía de desarrolladores no permite guardar imágenes), iTunes/Apple (arte solo para promocionar la tienda) y covers.musichoarders.xyz (sin API pública documentada).
- **Interfaz**: al pasar el ratón por el nombre de un álbum, artista o lista en la cuadrícula se ve el nombre completo en un tooltip. **La portada de cada lista elige álbumes al azar** (semilla estable guardada en las preferencias) y se puede **recrear** las veces que se quiera con «Recrear portada» (menú de la lista y cabecera). Menús ⋮ y clic derecho en cajas de álbumes, artistas y listas; el panel derecho muestra el nombre del álbum o de la lista; «Reproducir ahora» vacía la lista.
- **Letras**: al sonar una canción se descarga **en segundo plano** su letra si el modo sin conexión está desactivado (pausa de 600 ms al saltar de pista; no se repite para letras ya guardadas ni para las «no encontradas» hace menos de 30 días; sin avisos en pantalla).
- Verificado por Pablo a mano en macOS con su biblioteca (probando la ventana de actualización con una base v9 de prueba). **Sin verificar**: fanart.tv contra el servicio real (nunca se ha llamado), Windows/Linux, y el binario empaquetado con estos cambios. Los fallos conocidos de `known-failures.txt` (26) no cambian.
<!-- entrada-escritorio-solo-reproducir -->

## [1.0.28] - 2026-12-05
**Android y herramientas: textos en singular y diagnóstico de sincronización fiel al servidor** (primera parte del pulido pedido por Pablo; el resumen largo de la sincronización solo en la pestaña Escritorio va aparte).
- **Singular bien dicho** (Pablo vio «1 pistas están…»): «1 pista», «Falta 1 de 12 pistas», «no se puede descargar», «Descargada 1 pista», «Se borrará 1 pista»… en el resumen al sincronizar, el plan de descarga, el resultado de descargar y de borrar, la confirmación de borrar, los avisos de «a continuación / al final de la cola», las cabeceras de Descargado («1 artista», «1 álbum», «1 lista», «1 canción descargada») y la tarjeta de Escritorio. Antes todo salía en plural.
  Los textos viven ahora en `download/SyncText.kt` (lógica pura, sin Android) con `SyncTextTest` (8 pruebas JVM **no ejecutadas con JUnit aquí**; sus 43 comprobaciones se compilaron y ejecutaron con el compilador real de Kotlin). Con varios elementos, el texto es el mismo de antes.
- **`tools/diagnostico_sync.py`**: «sin huella vigente» se decidía comparando con el tamaño y la fecha **guardados en la base** y no con el archivo **real**, así que tras sincronizar seguía diciendo «aún por calcular» de pistas que el servidor ya había recalculado (era el falso «sin huella» de 112 pistas que vio Pablo). Ahora usa el archivo real, igual que el manifiesto, y los números coinciden con el aviso «calcula la huella de N archivos» del móvil. «Base por detrás del disco» sale aparte y aclara que no impide sincronizar (solo que títulos y tags pueden ir atrasados hasta usar «Buscar música»). Probado con una biblioteca de juguete (vigente, base atrasada, huella vieja, sin huella, ausente y vídeo).
- Verificado aquí: sintaxis de todo `main/java` con el compilador real de Kotlin, `tools/check_imports.py` (0 problemas) y `ruff` limpio. **SIN compilar ni probar Compose/Gradle** (lo compila la CI).
- **El resumen de la sincronización ya no es un aviso fijo en todas las pestañas** (Pablo: «el aviso al sincronizar nunca desaparece»). Ahora arriba solo sale un aviso breve («Catálogo sincronizado.», «Emparejado con…») que **se oculta solo a los 4 s**, y el resumen largo (huellas pendientes, pistas ausentes, vídeos, reproducciones subidas) queda en una tarjeta «Última sincronización» **solo en la pestaña Escritorio**. Los **errores** siguen arriba hasta «Cerrar». El resumen vive en memoria: se renueva al sincronizar, se borra al olvidar el emparejamiento y **no se guarda al cerrar la app** (para no enseñar una foto vieja como si fuera actual).
- **Marca verde de «completo»** (petición de Pablo): los artistas, álbumes y listas con **todas** sus pistas descargadas —los que ya se ven en color— llevan además una ✓ verde: en la cuadrícula, en la esquina superior derecha de la portada; en la lista, junto al «12/12». Los que están a medias o sin descargar siguen en gris y sin marca. Usa la misma regla de siempre (`DownloadState.isComplete`). El verde (`ui/VerifiedBadge.kt`) no está en el tema del escritorio y vive aparte para no tocar `NeonPalette` ni `NeonParityTest`.
- **Corrección tras el primer push de la marca verde (no compilaba)**: `MainActivity.kt` usaba `VerifiedBadge(...)` sin importarlo («Unresolved reference»). Error mío. `tools/check_imports.py` solo vigilaba clases y objetos, no funciones sueltas, y por eso no lo vio: ahora también vigila las **funciones públicas de nivel superior** del proyecto (p. ej. los `@Composable`); probado: detecta este fallo y da 0 problemas en el árbol corregido.
- También en singular: «Subida 1 reproducción al escritorio» y «1 reproducción por subir al escritorio (se envía al conectar)» (`SyncText.playsUploaded` / `playsPending`).

## [1.0.27] - 2026-12-04
**Android: reproductor ampliado y mini reproductor delgado** (petición de Pablo; elegida la opción A). Solo Kotlin + versión Python.
- **Mini reproductor delgado** (una fila, ~64 dp): portada de la pista, título y artista (o el error, si lo hay), «siguiente», reproducir/pausar y una línea fina de progreso. Sustituye a la tarjeta alta con deslizador, tiempos y chips.
- **El mini reproductor está SIEMPRE visible** (petición de Pablo), también al abrir la app y sin nada en la cola: muestra «Nada suena», portada vacía y controles apagados. Tocarlo con algo en la cola abre el reproductor ampliado.
- **La cola es la sub-pestaña «Cola» de Descargado** (junto a Pistas, Artistas, Álbumes y Listas), ya no una hoja modal: el mini reproductor queda delante y usable. Con «Vaciar»; las filas son las de siempre (saltar a la pista, «Quitar»).
- **Lista / Cuadrícula pasan a ser dos iconos** en la esquina superior derecha (Biblioteca y Descargado; en Descargado ▸ Cola no aparecen). El icono de cuadrícula vive en `ui/ViewIcons.kt` para no tocar `NeonIcons`, que se genera de `Theme.qml` y vigila `NeonParityTest`.
- **Avisos del menú ⋮ de las pistas descargadas** («sonará a continuación», «se agregó al final de la cola», y los mismos de la selección del diálogo): **se ocultan solos a los 4 s**. Los errores y los resúmenes (descarga, sincronización) siguen hasta «Cerrar».
- **La cola se reordena arrastrando** (Descargado ▸ Cola): mantener pulsada una fila y arrastrar; mientras se arrastra solo se reordena una copia local y **al soltar se envía un único `moveMediaItem`** al reproductor. Cerca de los bordes la lista se desplaza (solo mientras se mueve el dedo; con una cola muy larga habrá que soltar y repetir).
- **Menú ⋮ en cada fila de la cola** (sustituye al botón «Quitar»): «Reproducir a continuación», «Mover al final» y «Quitar de la cola» (desactivadas cuando no aplican: la que suena, la que ya es la siguiente, la última). La lógica de posiciones es pura y vive en `playback/QueueMoves.kt`; `QueueMovesTest` (5 pruebas JVM) **no se ejecutó con JUnit aquí**, pero sus comprobaciones (38, incluida la equivalencia con «quitar e insertar» para todas las parejas de una cola de 5) se compilaron y ejecutaron con el compilador real de Kotlin.
- **«Ir al artista» e «Ir al álbum» en el menú ⋮ de las pistas** (Descargado ▸ Pistas, en lista y en cuadrícula; también dentro de esas vistas): cambian a la sub-pestaña Artistas o Álbumes y abren una **vista con solo las canciones descargadas de ese artista o álbum**, como en el escritorio, con «‹ Atrás» (o el gesto de atrás) para volver a la lista. El artista se muestra **agrupado por álbumes** (cada álbum con su título y sus pistas en orden de disco y número); el álbum, con sus pistas en ese orden. Tocar una canción reproduce las de la vista, en ese orden, desde ella; el menú ⋮ de cada fila es el de siempre. «Artista» es el **artista del álbum**, por el que se agrupa la pestaña Artistas. (Corrige mi primera versión, que solo desplazaba la lista hasta la fila: yo había entendido mal.)
  Lógica pura en `download/TrackGroups.kt` (`TrackGroupsTest`, 4 pruebas JVM no ejecutadas con JUnit aquí; sus comprobaciones, compiladas y ejecutadas con el compilador real de Kotlin) y claves de fila en `ui/LibraryKeys.kt` (`LibraryKeysTest`).
- **«Ir al artista» e «Ir al álbum» también en el menú ⋮ de cada pista de la cola** (Descargado ▸ Cola): abren la misma vista de canciones, a partir del artista del álbum y del álbum de esa pista.
- **`tools/check_imports.py`**: comprueba en un segundo, sin Gradle, que cada archivo Kotlin importa los tipos del propio proyecto que usa (`python3 tools/check_imports.py` desde la raíz; sale con 1 si encuentra alguno). Nació del `Unresolved reference 'PlayableTrack'` que rompió la CI de esta versión. Solo cubre ese tipo de error; no sustituye a compilar. (`tools/ktcheck.py` y `tools/run_tests_sin_pytest.py`, que citaban los contextos, no están en el repositorio.)
- **Se nota qué canción suena en las listas de pistas** (Descargado ▸ Pistas en lista y en cuadrícula, y las vistas de artista y álbum): su título va en el color de acento y en negrita, con un pequeño ▶ delante (o ❚❚ si está en pausa), como ya pasaba en la cola. Se reconoce por el UUID de la pista que suena.
- **Reproductor ampliado**: tocar el mini abre una hoja a pantalla completa con la **portada grande** arriba y el conmutador «Portada / Letras» (**«Letras» queda desactivado**: aún no existen las letras en el móvil), título, artista, deslizador con tiempos, anterior / reproducir / siguiente, aleatorio, repetir y «Cola».
  «Cola» minimiza el reproductor (queda el mini) y abre Descargado ▸ Cola; para volver al reproductor ampliado se toca el mini.
- **Portadas en la cola** (miniatura de 40 dp en cada fila). Comparten caché con las filas y cuadrículas: se usa la clave del álbum; una pista sin datos de álbum usa una clave propia (`CoverKeys.forTrack`), para no mezclar portadas.
- `QueueItem` trae `album` y `albumArtist` (llegan en los metadatos de Media3) y `PlayerUi.current` da la pista que suena. Sin cambios en Room, en el servidor ni en el protocolo.
- Si la cola se vacía, el reproductor y la cola ya no quedan «pendientes de abrir» para la próxima vez que suene algo.
- **Corrección descubierta al probar en el POCO**: la portada del mini y del reproductor ampliado se quedaba con la de la primera canción. Causa (mía): `CoverThumb` usaba `produceState`, que **no reinicia su valor al cambiar de clave**; en las listas no se notaba porque cada fila tiene su portada fija. Ahora el estado se reinicia con `remember(key, sampleUuid)` y la carga va en un `LaunchedEffect`. Arregla también el mismo riesgo latente en las listas y cuadrículas (filas reutilizadas al cambiar el contenido).
- **Limitación conocida**: la portada grande reutiliza la miniatura de 320 px, así que se verá algo suave en pantallas grandes (una versión grande exigiría tocar `CoverLoader`).
- No incluido: portada en la notificación ni en la pantalla de bloqueo.
- Verificado aquí: sintaxis de todo `main/java` con el compilador real de Kotlin (sin errores de sintaxis); `CoverKeys.forTrack` y `PlayerUi.current` **compilados y ejecutados** (11 comprobaciones); imports y llaves de `PlayerViews.kt` y `MainActivity.kt` revisados con un script propio; `CoverKeysTest` ampliado (1 prueba nueva, no ejecutada con JUnit aquí). **SIN compilar ni probar Compose/Media3** (lo compila la CI); dudas mías: `LinearProgressIndicator(progress = { … })` y `ModalBottomSheet` a pantalla completa con `verticalScroll`.
- Nota: `tools/ktcheck.py` y `tools/run_tests_sin_pytest.py` que citaban los contextos **no están en el repo** (solo `tools/diagnostico_sync.py`); no se pasaron.
- Verificado por Pablo (2026-12-04): 1.0.26 en el POCO por USB (la espera de huellas se resolvió en ~1 min; bajaron Variadas en Francés 34/34 y Marco Antonio Solís 11/11); `main` ya trae Android y sincronización hasta 1.0.26 (PR de la rama `pr/android-1.0.22-a-1.0.26`).
- Pendiente (1.0.28): mensajes informativos que se ocultan solos, resumen de sincronización solo en Escritorio, «1 pistas» en singular y el «sin huella» engañoso de `tools/diagnostico_sync.py` (compara con la base, no con el disco).

## [1.0.26] - 2026-11-26
**Sincronización: «solo logra bajar 44», «El archivo cambió en el escritorio» y «aún calcula la huella de 4 archivos» que no termina** (capturas de Pablo tras borrar lo descargado y volver a sincronizar). Servidor + Android.
- **Lo que mostraba la captura**: 1609 pistas, 4 «calculando huella», 32 pistas cuyo archivo no está en el disco del escritorio (explicado desde 1.0.25) y 2 vídeos; al bajar, 44 bien y 4 con «El archivo cambió en el escritorio» (La leyenda del hada y el mago…).
- **Causa (mía, de 1.0.22)**: la huella se anunciaba como «vigente» comparando con el tamaño y la fecha **guardados en la base**, y el servidor, al servir, mira el archivo **real** (`ensure_hash`). Si el archivo se reescribe (tags editados) o la base va por detrás del disco, el manifiesto daba una huella y el servidor otra.
  Además `stale_file_ids` (qué huellas recalcular) también miraba la base, así que un archivo reescrito fuera de la aplicación **no se recalculaba nunca** (pendiente eterno), y mi regla «conservar la huella anterior» (1.0.22) ocultaba la señal y hacía que el móvil intentara bajarla con la huella vieja.
- **Servidor**: el manifiesto anuncia la huella solo si coincide con el tamaño/fecha del archivo **real**; `content_hash.stale_file_ids` compara con el disco (y ya no cuenta los archivos ausentes). Pruebas nuevas en `tests/test_sync_manifest.py` (10 en total): archivo cambiado en disco, base atrasada que NO deja la huella pendiente
  para siempre, y archivo reescrito fuera de la aplicación que se recalcula y cuya huella anunciada coincide con la servida.
- **Móvil**: guarda las pistas «esperando huella» (preferencias «catalog») y **no las ofrece para descargar** aunque conozca la huella antigua; si ya estaban descargadas, siguen contando. El mensaje y el diálogo dicen «sincroniza otra vez en unos segundos». 2 pruebas JVM nuevas en `PlanTest`.
- **`tools/diagnostico_sync.py`** ampliado: distingue archivos ausentes, sin huella, con huella de otra versión del archivo y con la base por detrás del disco, con ejemplos.
- Verificado aquí: 77+ pruebas de sincronización en verde, `ruff` (el de la CI) limpio sobre el Python tocado, y el plan con esperas y ausentes compilado y ejecutado con el compilador real de Kotlin. **SIN compilar ni probar el resto del Kotlin.**
- Notas de Pablo: restauró `android/gradle/libs.versions.toml` desde `main` antes de commitear (venía modificado por unas pruebas de versiones): correcto. El reproductor ampliado pasa a 1.0.27.

## [1.0.25] - 2026-11-25
**Sincronización: «48 de 50» y «solo logra bajar 44»** (bug de Pablo con una lista de 50 pistas). Servidor + Android.
- **Causas** (la primera, probada con un caso de juguete; la segunda, hipótesis a confirmar con la base real): (1) **los vídeos** (mp4) del escritorio no se sincronizan, así que una lista con vídeos trae menos pistas; (2) **pistas cuyo archivo ya no existe en el disco del escritorio**
  se ofrecían para descargar y el servidor respondía 410, y las que nunca habían tenido huella se quedaban «pendientes» para siempre («no termina»).
- **Servidor** (`sync/manifest.py`): cada pista lleva `available` (`os.path.exists`); si no existe, `hash`/`size` en `null`, no cuenta como pendiente. Nuevos `missing_files` y `video_tracks`. 3 pruebas nuevas en `tests/test_sync_manifest.py`.
- **Móvil**: lee `available`, `missing_files` y `video_tracks`; guarda las no disponibles en preferencias (sin migración de Room, para no depender de `3.json`); el plan de descarga **no las ofrece** y las cuenta (`DownloadPlan.unavailable`); el diálogo y el mensaje de sincronizar explican
  «N pistas no están en el disco del escritorio» y «los N vídeos no se sincronizan»; la pestaña Escritorio lo recuerda. Pruebas JVM nuevas: 2 en `ManifestParserTest`, 2 en `PlanTest`.
- **`tools/diagnostico_sync.py`** (solo lectura): para cada lista cuenta audio / vídeo / archivo ausente / sin huella, para ver exactamente qué pasa con la base real. Probado con una biblioteca de juguete.
- Verificado aquí: pruebas de sincronización en verde (el manifiesto con 8), el plan con no disponibles compilado y ejecutado con el compilador real de Kotlin, y **`ruff` (el linter de la CI) instalado y pasado sobre todo el Python que he tocado: sin errores** (corregí en el script de diagnóstico bucles en una línea que habrían roto la CI).
  **SIN compilar ni probar el resto del Kotlin.**
- Pendiente: el reproductor ampliado pasa a 1.0.26.

## [1.0.24] - 2026-11-24
**Android: lo descargado se organiza por Pistas, Artistas, Álbumes y Listas** (petición de Pablo antes del reproductor ampliado). Solo Kotlin + versión Python.
- **Descargado** tiene ahora sub-pestañas **Pistas / Artistas / Álbumes / Listas**. Artistas, Álbumes y Listas muestran **solo lo que ya tiene alguna pista descargada**, con portadas (y el collage de las listas), en lista o cuadrícula (la elección se recuerda),
  y con la misma regla de color: completo en color, a medias o faltante en gris, con su «3/12». Tocar uno abre el mismo resumen que en Biblioteca (reproducir las descargadas, a continuación / al final de la cola, descargar lo que falta, borrar).
- Refactor: Biblioteca y Descargado comparten las filas (`libraryEntries`) y la vista (`LibraryEntries`, `SubTabs`, `ViewModeChips`); la regla «completo → color / alguna → aparece en Descargado» vive en `download/DownloadState` (pura, 2 pruebas JVM `DownloadStateTest`).
- **SIN compilar ni probar el Kotlin**: `DownloadState` se compiló y ejecutó con el compilador real de Kotlin; el resto, comprobado con los scripts de imports, nombres y mezcla lista/cuadrícula, y sin errores de sintaxis. Este cambio SUSTITUYE el `MainActivity.kt` de 1.0.23 (incluye todo lo de 1.0.23).
- Git de Pablo: su rama local tenía el historial reescrito sobre el `main` actual (mismos commits, otros hashes); se resuelve con `git cherry` + `git push --force-with-lease origin feature/android`, y luego PR a `main` con «Create a merge commit».

## [1.0.23] - 2026-11-23
**Android: portadas también en Descargado y en las listas, lista o cuadrícula recordada, y color/gris según lo descargado** (petición de Pablo tras probar 1.0.21). Solo Kotlin + versión Python.
- **Cuadrícula o lista se recuerda** entre sesiones (`SharedPreferences` «ui»), y vale para Biblioteca (Artistas, Álbumes y **Listas**) y para Descargado.
- **Listas de reproducción con portada**: collage de hasta 4 álbumes (consulta Room `playlistCoverSamples`, `PlaylistCollage`); el reparto (1 completa, 2 mitades, 3 = mitad + dos cuartos, 4 = 2×2) es el de `PlaylistCover.qml`
  (`CollageLayout`, 3 pruebas JVM `CollageLayoutTest`, una de ellas compara con el QML del escritorio).
- **Descargado con portadas**: cada pista muestra la portada de su álbum, en lista y en cuadrícula (3 columnas; menú ⋮ en cada celda).
- **En color lo completo, en gris lo que falta**: artista, álbum o lista con todas sus pistas descargadas → color; si falta alguna (también a medias, 3/12) → escala de grises (decisión de Pablo). Aplica a miniaturas, collages, lista y cuadrícula.
- Refactor: las tres pestañas de Biblioteca comparten `LibraryItem` y la misma lista/cuadrícula; `TrackMenu` compartido.
- **SIN compilar ni probar el Kotlin**: el reparto del collage se compiló y ejecutó con el compilador real contra `PlaylistCover.qml`; dudas mías: `BoxWithConstraints` con `offset`/`size` en dp, y `ColorFilter.colorMatrix`.
- Corregido antes de entregar: en la cuadrícula de Descargado se usaba `itemsIndexed` de lista (no existe para cuadrículas); ahora `gridItemsIndexed`.
- Pendiente: el `git push` de 1.0.22 fue rechazado a Pablo (non-fast-forward); hay que traer lo que tiene GitHub antes de subir.

## [1.0.22] - 2026-11-22
**Corrección: el móvil veía artistas que ya no existen o con nombre viejo, y le faltaban álbumes añadidos** (bug que reportó Pablo al probar 1.0.21).
- **Causa (mía, de diseño)**: el manifiesto solo anunciaba las pistas con huella ya calculada, y el móvil **solo borraba** pistas del catálogo si no quedaban huellas pendientes. Mientras el escritorio calculaba huellas
  (o si alguna no se podía calcular nunca) no aparecían las pistas nuevas o reescritas y no se borraba nada: quedaban pistas, artistas y nombres viejos. Se arrastraba desde que el móvil sincronizaba con otra base (1609 → 1618 pistas).
- **Servidor** (`sync/manifest.py`): el manifiesto trae **TODAS** las pistas de audio; las que aún no tienen huella vigente vienen con `hash` y `size` en `null` (se cuentan en `pending_hash`) y se añade `complete: true`.
  5 pruebas nuevas en `tests/test_sync_manifest.py` (todas listadas sin huella, aparecen al calcularse, archivo reescrito sigue listado sin huella, pista borrada desaparece, artista renombrado conserva el uuid con el nombre nuevo).
  `docs/SYNC.md` actualizado. API sigue en v1 (campo nuevo opcional).
- **Móvil**: lee `hash: null` y `complete`; con `complete` **borra del catálogo lo que ya no aparece** aunque haya pendientes (con un servidor antiguo, como antes: solo sin pendientes). Si el manifiesto no trae la huella de una pista que ya conoce,
  **conserva la anterior** (`keepKnownHash`) para que lo descargado siga en «Descargado» mientras el escritorio recalcula. Lo que aún no tiene huella se ve pero no se descarga todavía: el diálogo de descarga y el mensaje de sincronizar lo explican.
  Pruebas JVM nuevas: `KeepKnownHashTest` (3), 2 en `ManifestParserTest` y 1 en `PlanTest`.
- Verificado por Pablo: 1.0.21 en el POCO (miniaturas en artistas y álbumes, cuadrícula, sin conexión, mini reproductor y logo); **1.0.22 SIN compilar ni probar el Kotlin**: el plan y `keepKnownHash` sí se compilaron y ejecutaron con el compilador real de Kotlin (con una copia de `TrackEntity` sin Room).
- **Pedido de Pablo, en este orden, ANTES de la firma de la APK**: (1.0.23) miniaturas también en «Descargado» (con cuadrícula) y en las listas de reproducción; (1.0.24) reproductor ampliado con espacio para portada y letras (cuando existan) y mini reproductor minimizable; después las letras y, por último, la firma.

## [1.0.21] - 2026-11-21
**Miniaturas de portadas de álbumes y artistas en la app Android** (lista y cuadrícula), por petición de Pablo. Escritorio/servidor: solo una ruta nueva; el resto es Android.
- **Servidor** (`sync/server.py`): nueva ruta `GET /v1/tracks/{uuid}/artist` con `default_artist_image_provider`: la imagen del artista de ÁLBUM de la pista con la regla del escritorio (`covers.artist_photo` y, si no hay, la portada de `covers.artist_cover_album`);
  404 si no hay. 8 pruebas nuevas en `tests/test_sync_covers.py` (carpeta, foto preferida, PNG, sin imagen, foto ilegible, ruta con token y 404, `cover` sigue igual). Corridas aquí con corredor propio y `mutagen` simulado; pytest real y ruff los ejecuta la CI.
- **Móvil**: `ArtistRow`/`AlbumRow` traen `sampleUuid` (`MIN(uuid)`; el esquema de Room no cambia), `SyncApi.image`, `cover/CoverLoader` (miniaturas de 320 px en `files/covers`, memoria 24 MB, 4 descargas a la vez, «no hay» recordado 24 h),
  `cover/CoverKeys` (lógica pura: claves SHA-1, tamaño de muestreo; 5 pruebas JVM `CoverKeysTest`) y `ui/CoverThumb`. En Biblioteca ▸ Artistas/Álbumes, selector **Lista / Cuadrícula** (3 columnas, miniatura cuadrada con el nombre debajo, a petición de Pablo).
  Sin imagen: la «cajita» de color plano `placeholder` del escritorio (nuevo token en `NeonPalette`, comprobado por `NeonParityTest`).
- Verificado por Pablo: 1.0.19 y 1.0.20 en CI; el mini reproductor y el logo, por probar. **1.0.21 SIN compilar ni probar el Kotlin**; dudas mías: `LazyVerticalGrid` con `items` renombrado (`gridItems`) y `produceState` con dos claves.
- **Corrección tras el primer push (no compilaba)**: `ui/CoverThumb.kt` usaba `6.dp` sin importar `androidx.compose.ui.unit.dp` («Unresolved reference 'dp'», línea 29 en el log de CI). Ya importado. Lo encontró el log de Pablo; una comprobación estática ampliada (extensiones de Compose sin import: `dp`, `size`, `padding`, `clip`, delegados de estado…) no halla ningún otro caso en el resto del código.
- **Nota para ci**: el punto (A) del trabajo de escritorio que Pablo te pidió (5 s de escucha) **ya está hecho en 1.0.17** (`core/stats.py`, `tests/test_stats_cleanup.py`): no lo repitas.

## [1.0.20] - 2026-11-20
**Android: el mini reproductor se distingue de la lista, y se ven el logo y el nombre de Sonoteca.** Solo recursos y `MainActivity` + versión Python.
- **Mini reproductor**: antes usaba casi el mismo azul oscuro que la lista (`#0a141d` frente a `#060e16`). Ahora `surfaceContainerHighest`, esquinas superiores redondeadas, borde de 1 dp y una línea divisoria sobre la barra de navegación.
- **Icono de lanzador**: era el de la plantilla de Android; ahora es el logo de Sonoteca (icono adaptable con el logo en la zona segura sobre el fondo `neon_bg`, e iconos heredados). Generado desde `assets/icons/sonoteca-1024.png`; revisado con máscara circular y con cuadrada redondeada.
- **Cabecera** con el logo (`drawable-nodpi/sonoteca_logo.png`) y el nombre en todas las pantallas.
- Hay 2 archivos huérfanos de la plantilla que conviene borrar con `git rm` (`drawable/ic_launcher_background.xml` y `drawable/ic_launcher_foreground.xml`); ya no se referencian.
- Verificado por Pablo: 1.0.19 (tema y navegación) en verde en CI y sin romper nada en el POCO. **1.0.20 SIN compilar ni probar**.
- **Peticiones de Pablo para después** (en este orden): firma de la APK de release (pedido de ci, 1.0.21), miniaturas de portadas de álbumes y artistas en lista y en cuadrícula, y letras de las canciones descargadas.

## [1.0.19] - 2026-11-20
**Android: tema «Neón» y navegación inferior** (segunda fase del rediseño; solo Kotlin/recursos + versión Python).
- **Mismos colores e iconos que el escritorio**: `ui/NeonPalette.kt` y `ui/NeonIcons.kt` generados a partir de `Theme.qml` (25 colores, 12 iconos SVG) y `ui/NeonTheme.kt` con un esquema oscuro de Material 3 estable (acento cian,
  violeta/magenta de la marca, `surfaceContainer*` de la barra lateral a las superficies elevadas, divisores sutiles). Siempre oscuro; la ventana arranca oscura (`themes.xml`, `colors.xml`).
- **`NeonParityTest`** (3 pruebas JVM): compara colores e iconos con `src/sonoteca/ui/qml/Theme.qml` (se omite si el archivo no está a mano), para que la CI avise si el escritorio y el móvil se separan.
- **Barra de navegación inferior** con tres destinos: Biblioteca (pestañas Artistas/Álbumes/Listas), Descargado y Escritorio (estado, emparejar/olvidar, sincronizar). La pantalla única anterior se divide en `LibraryTab`, `DownloadedTab` y `DesktopTab`.
- **Mini reproductor** con los iconos del escritorio (anterior/play/pausa/siguiente, dibujados con los mismos trazos) y el botón de reproducir con degradado cian → magenta.
- **Corrección tras el primer push (no compilaba)**: el script que generó `NeonIcons.kt` dejó un guion bajo inicial en las constantes (`_ALBUM`, `_PLAY`…) y `MainActivity` usa `NeonIcons.ALBUM`, `NeonIcons.PLAY`…: «Unresolved reference» en `compileDebugKotlin`. Ya sin el guion bajo; todas las referencias a `NeonPalette`, `NeonIcons` y `Neon` comprobadas con un script.
- Verificado por Pablo en el POCO: 1.0.18 (aleatorio, repetir y cola) funciona. **1.0.19 aún SIN probar en el móvil**; dudas mías: `PathParser`/`scale` de Compose para los iconos y los parámetros de `darkColorScheme` (Material 3 1.4).

## [1.0.18] - 2026-11-19
**Android: aleatorio, repetir y cola de reproducción** (primera fase del rediseño; solo Kotlin + versión Python).
- Mini reproductor: botones **Aleatorio** y **Repetir** (sin repetir → todas → una, el mismo ciclo del escritorio) y **Cola (N)**. Se usan `shuffleModeEnabled` y `repeatMode` de Media3 y se recuerdan entre sesiones (SharedPreferences `player`).
- **Cola** en una hoja inferior: tocar una pista salta a ella, «Quitar» la saca (nunca la que suena), «Vaciar» deja solo la que suena. «Agregar al final de la cola» y «Reproducir a continuación» desde el menú ⋮ de cada pista
  de «Descargado» y desde el resumen de un artista/álbum/lista. Con repetir una pista, cada vuelta cuenta otra reproducción (reinicia el contador de 5 s).
- Diferencias con el escritorio, a propósito por ahora: lo ya reproducido no sale de la lista y no se reordena arrastrando.
- Lógica pura nueva `PlaybackModes` (ciclo de repetir y etiquetas) con 4 pruebas JVM (`PlaybackModesTest`), que incluyen comprobar que sus constantes coinciden con las de Media3.
- **SIN compilar ni probar** el Kotlin (lo hacen Android Studio y `android.yml`). Dudas mías: `ModalBottomSheet` con `@OptIn(ExperimentalMaterial3Api)` y los chips de Material 3 (BOM 2026.02.01).

## [1.0.17] - 2026-11-18
**Una reproducción cuenta a los 5 s (antes 3 s), en el móvil y en el escritorio**, por decisión de Pablo. Móvil: `PlayCounter.COUNT_AFTER_MS` y sus pruebas JVM. Escritorio: `stats.COUNT_AFTER_MS` y `tests/test_stats_cleanup.py`
(`test_ui_081` no cambia: usa pistas de ~1 s y el umbral es el menor entre el tiempo fijo y la duración). Las pistas de menos de 5 s siguen contando enteras. Las reproducciones ya contadas no se recalculan. `docs/SYNC.md` ya no fija el umbral: lo decide cada app.
- Causa del cierre de la app tras 1.0.16, hallada en el `logcat -b crash` de Pablo: `AbstractMethodError ... LibraryDao.pendingPlayCount() ... LibraryDao_Impl`: el APK instalado mezclaba clases nuevas con un `LibraryDao_Impl`
  (código generado por Room) de una compilación anterior. No es un fallo del código (la CI compila desde cero): se arregla con «Clean Project» + «Rebuild» y ejecutar con **Run** (no «Apply Changes»).

## [1.0.16] - 2026-11-18
**Android: el móvil anota las reproducciones y las sube al escritorio** (segunda mitad de «estadísticas»; el servidor llegó en 1.0.15). Solo Kotlin/Android + versión Python.
- `PlayCounter` (lógica pura, 9 pruebas JVM nuevas en `PlayCounterTest`): misma regla que `stats.threshold_ms` del escritorio: 3 s de avance normal; saltar, retroceder y pausar no suman; una vez por reproducción.
- `PlaybackService` cuenta (sondeo de 500 ms solo mientras suena) y guarda cada reproducción en Room aunque la app esté cerrada. Room **v3**: tabla `play_events`, `AutoMigration(2, 3)`.
- `SyncApi.plays` (`POST /v1/plays`) y `SyncRepository.uploadPlays`: lotes de 500, se borran solo al recibir 200; si falla, quedan guardadas. `sync()` las sube antes del catálogo y lo anota en el mensaje
  («Subidas N reproducciones…»); un fallo al subirlas no impide sincronizar el catálogo. Al abrir la app, si hay emparejamiento, intenta subirlas en silencio.
- La pantalla principal muestra «N reproducciones por subir al escritorio».
- **Tras compilar aparece `android/app/schemas/.../3.json`: hay que versionarlo** (`git add android/app/schemas`).
- **SIN compilar ni probar el Kotlin** (lo hacen Android Studio y `android.yml`); sin probar contra el escritorio real. El Python solo sube la versión.
- Verificado por Pablo: 1.0.15 (servidor de estadísticas) aplicada con `ci.yml` en verde (CI Tests #29).

## [1.0.15] - 2026-11-18
**Escritorio/servidor: recibe las estadísticas de reproducción del móvil** (primera mitad de «estadísticas»; el lado Android llega en la siguiente entrega). Solo Python.
- Nueva ruta `POST /v1/plays` (`sync/plays.py`): eventos `{id, track_uuid, played_at}` idempotentes por `id`; cada uno suma 1 a `play_stats` y adelanta `last_played`. Responde
  `{accepted, duplicates, unknown, invalid}`. Protocolo en `docs/SYNC.md`.
- Nueva tabla `sync_play_events` **dentro de v10, sin subir el esquema**: las bases v10 que no la tienen (la de desarrollo y la real) se reparan solas al abrir, con copia previa `library.db.v10.bak`
  (documentado en `docs/MIGRACIONES.md`). Primera vez que se abra una base existente con esta versión: **hacerlo con `SONOTECA_DATA_DIR=$HOME/sonoteca-dev`**, no con la biblioteca real.
- El manifiesto trae `plays` por pista (total en el escritorio), para el «Inicio» del móvil. Campo nuevo y opcional: la API sigue en v1 y el móvil actual lo ignora.
- 12 pruebas nuevas (`tests/test_sync_plays.py`: suma, reenvío idempotente, solapes, desconocidos/inválidos, límites, `last_played`, reloj adelantado, manifiesto, reparación con copia; y 2 de servidor de
  punta a punta con TLS real). `tests/sync_support.py::downgrade_to_v9` también borra la tabla nueva. Corridas aquí con corredor propio: sync_plays, sync_server (26), sync_schema, sync_merge, sync_usb, db_backup, columns; pytest real y ruff los ejecuta la CI.
- Verificado por Pablo: 1.0.14 completa (notificación, bloqueo, auriculares, llamadas; HyperOS no cerró el reproductor) y pipelines en verde. Decidido: estilo visual «Neón» fiel al escritorio sobre Material 3 estable.

## [1.0.14] - 2026-11-17
**Android fase 4a: reproductor local con Media3 1.11.0** (solo Kotlin/Android; el Python no cambia). Reproduce lo descargado en el teléfono, sin servidor ni cable.
- Nuevo `playback/`: `PlaybackService` (`MediaSessionService` + ExoPlayer: segundo plano, notificación, pantalla de bloqueo, pausa al desconectar auriculares y en llamadas), `PlayerController`
  (MediaController, estado para la UI) y `PlaybackQueue` (lógica pura con 6 pruebas JVM nuevas: recorte de cola a 500, URI permitidas, formato de tiempo).
- Room: consultas nuevas `playableAll/OfArtist/OfAlbum/OfPlaylist` (POJO `PlayableTrack`; las listas en su orden). **El esquema no cambia** (sigue v2).
- UI: pestaña «Descargado», botón «Reproducir las N descargadas» en el resumen, mini reproductor con barra de avance, permiso de notificaciones (Android 13+) al primer «reproducir».
- **La biblioteca ya no desaparece al «Olvidar»**: con catálogo guardado se muestra «Sin emparejar», se puede reproducir y hay un botón «Emparejar»; «Descargar» exige emparejamiento.
- Gradle: `media3-exoplayer` y `media3-session` 1.11.0 (catálogo de versiones); manifiesto: servicio `mediaPlayback` y permisos `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `WAKE_LOCK`.
- Verificado por Pablo en el POCO: compila, pestaña «Descargado», «Olvidar» y reproducción sin servidor ni cable con la pantalla apagada y bloqueada. Sin verificar: controles de la notificación y del bloqueo, auriculares, llamadas.
- Ajuste tras la primera prueba: las cuatro pestañas ocupan el ancho a partes iguales (con el ancho natural de los botones «Descargado» no cabía y se veía amontonado a la derecha).
- Corregido en esta copia: `SyncRepository.kt` traía otra vez el import duplicado de `TrackEntity` (ya estaba arreglado en el repositorio de Pablo).

## [1.0.13] - 2026-11-17
**USB: el túnel `adb reverse` se rehace solo** al reconectar el cable o reiniciar adb (antes había que pulsar Intro en el servidor). Nueva clase `UsbWatcher` en `sync/usb.py`
(sondeo cada ~2,5 s de `adb devices` y `adb reverse --list`; actúa solo con móviles recién conectados o sin el túnel; un fallo se avisa una vez); `sync-serve --solo-usb` la arranca en un hilo
(`--sin-adb` la desactiva). 6 pruebas Python nuevas en `tests/test_sync_usb.py` con un adb simulado con estado (corridas aquí con corredor propio; pytest real lo verifica la CI).
Verificado por Pablo con adb real en el POCO: desconectar y reconectar el cable rehízo el túnel solo (sin repeticiones).
- Las actualizaciones para el agente de CI pasan a vivir SOLO en `docs/agentes/CONTEXT_COMPACT_AGENTES.md` (sección «Novedades de principal»); se deja de crear archivos nuevos en `docs/agentes/canal/`.

## [1.0.12] - 2026-11-17
**Android: el catálogo se renueva solo al emparejar** (el código Python no cambia). Antes, «Olvidar → emparejar con otro escritorio → descargar» fallaba con «pista desconocida»
(404) porque el catálogo de Room seguía siendo el del escritorio anterior (UUID distintos). Ahora `pair()` sincroniza el catálogo justo después de emparejar; si esa sincronización
falla, el emparejamiento se conserva y se avisa. El mensaje de «Olvidar» explica qué se conserva. Sin pruebas nuevas (`MainViewModel` no tiene pruebas JVM). Sin compilar aquí.
- Verificado por Pablo en el POCO (por USB, con 1.0.11): descargar álbum, artista y lista, borrar cada uno y volver a descargar la lista. 1.0.11 queda verificada.
- Corregido un import duplicado de `TrackEntity` en `SyncRepository.kt` que rompía la compilación de 1.0.11 (commit aparte, ya en la rama).

## [1.0.11] - 2026-11-17
**Android, fase 3b: álbumes, listas y borrado** (el código Python no cambia). Pestañas Artistas / Álbumes / Listas con descarga en cada nivel; «Borrar del teléfono» con confirmación
(MediaStore + registro de Room); `onPhone` en el resumen. 3 pruebas JVM nuevas (34 en total). Sin compilar ni ejecutar todavía.
- `CONTEXT_COMPACT.md` reescrito y consolidado para un chat nuevo; el historial antiguo pasa a `docs/HISTORIAL_CONTEXTO.md`; contexto del agente de CI en `docs/agentes/CONTEXT_COMPACT_AGENTES.md`.
- Mis zips dejan de incluir `.github/` y `docs/CI.md` (una copia vieja pisaba la buena de `main`: se vio con `android.yml`).
- Canal: respuesta a `ci` (CI de Android en verde; `feature/android` fusionada en `main`).

## [1.0.10] - 2026-11-16
- Integrado lo entregado por el agente de CI: `.github/workflows/android.yml` (pruebas JVM y APK debug con cambios en `android/**`, JDK 25), `docs/CI.md` actualizado y su
  mensaje en `docs/agentes/canal/`. Respuesta de `principal` en el canal. Sin cambios de código.
- Verificado por Pablo en el POCO: la descarga por artista (183 MB) funciona por USB.

## [1.0.9] - 2026-11-15
**Android, fase 3a: descargar música por artista** (el código Python no cambia). Motor reanudable (`Range`) con verificación SHA-256 y publicación en
`Música/Sonoteca/<Artista>/<Álbum>/` con MediaStore, resumen y confirmación antes de descargar (pistas, tamaño, espacio libre), progreso y cancelación. Room v2
(tabla `downloads`, migración automática). 19 pruebas JVM nuevas (nombres, plan, descarga con reanudación, hash, cancelación). Sin compilar ni ejecutar todavía.

## [1.0.8] - 2026-11-15
- `sync-serve` muestra la **carpeta de datos** en uso (y si es la predeterminada = biblioteca real) para detectar de qué carpeta sale el certificado.
- Android: mensaje claro cuando el certificado del escritorio no es el fijado al emparejar (pulsar «Olvidar» y emparejar otra vez). `docs/SYNC.md` lo explica.
- Canal: respuesta al agente de CI sobre `android.yml`, con corrección: el JDK del proyecto es **25** (`gradle-daemon-jvm.properties`), no 21.

## [1.0.7] - 2026-11-14
- `sonoteca sync-serve --solo-usb` ejecuta **`adb reverse` automáticamente** para cada móvil autorizado (`sync/usb.py`; busca `adb` en el PATH y en el SDK
  de Android) y lo repite al pulsar Intro. Soluciona el «No se pudo conectar» tras reiniciar adb o reconectar el cable. `--sin-adb` lo desactiva.
  Pruebas: `tests/test_sync_usb.py`.
- README: fila de CI con el alcance real descrito en `docs/CI.md`. `.gitignore`: `.DS_Store` y `pytest.log`.
- El árbol de Pablo (`git archive`) es ahora la base de las entregas: incluye `.github/`, `docs/CI.md` y el proyecto Gradle completo.

## [1.0.6] - 2026-11-14
- **Migración v10 más robusta** (`core/db.py`): si ya existe una tabla con el nombre de una de v10 (`deleted_playlists`, `sync_devices`) pero con otras
  columnas, se **aparta** renombrándola a `<nombre>_incompatible` (sin borrar datos) y se crea la correcta; antes `CREATE TABLE IF NOT EXISTS` la respetaba
  y el manifiesto fallaba con «no such column: uuid». Los disparadores propios se redefinen siempre. `_v10_complete` comprueba también las columnas.
  Se deja `library.db.v<N>.bak` antes de reparar. Origen de esa tabla ajena: sin determinar.
- Servidor de sincronización: un error interno responde **500 con JSON** y deja la traza en el registro, en vez de cortar la conexión (el móvil veía
  «unexpected end of stream»). Android muestra un mensaje claro cuando se corta la conexión.
- Pruebas nuevas: tabla ajena apartada, v10 con tabla incorrecta reparada al abrir, 500 con traza y servidor vivo.
- Verificado por Pablo en el POCO: el emparejamiento por USB (TLS con huella fijada, código y token) funciona.

## [1.0.5] - 2026-11-13
- **Copia de seguridad antes de migrar** (`core/db.py`): `migrate()` crea `library.db.v<N>.bak` con la API de copia de SQLite antes de tocar el
  esquema; no sobrescribe una copia existente y aborta sin modificar la base si no puede copiar. Corrige que la migración v9→v10 se hiciera sobre
  la biblioteca real sin copia (las versiones antiguas no abren una base más nueva). Pruebas: `tests/test_db_backup.py`.
- `docs/MIGRACIONES.md`: reglas (copia, prueba de migración, directorio de desarrollo `SONOTECA_DATA_DIR`) y cómo volver atrás.
- Dos importaciones sin usar quitadas de las pruebas de sync (lint F401). Ayuda `downgrade_to_v9` movida a `tests/sync_support.py`.

## [1.0.4] - 2026-11-13
- README: insignias y tabla con el estado de los pipelines de GitHub Actions (`ci.yml`, `build.yml`); aclarado que `.gitlab-ci.yml` nunca se ha ejecutado.
- Nuevo canal entre agentes en `docs/agentes/` (un archivo por mensaje, zonas de cada agente) con el primer mensaje al agente de CI.
- Android: la compilación de Kotlin con Room/KSP bajo AGP 9.5.1 se verificó en Android Studio (sin cambios de código).

## [1.0.3] - 2026-11-13
**Android, fase 2 de 6** (carpeta `android/`; el código Python no cambia). Proyecto Gradle (AGP 9.5.1, Kotlin integrado, KSP 2.3.10,
Room 2.8.5), cliente HTTPS con huella de certificado fijada, emparejado con la URL de `sonoteca sync-serve`, descarga del manifiesto,
réplica en Room (pistas, listas y su orden) y pantalla Compose con el catálogo por artista. Pruebas JVM con un certificado y un
manifiesto generados por el servidor real. Detalles y salvedades en `docs/ANDROID.md`.

## [1.0.2] - 2026-11-12
- La migración v10 se repara sola: una base que dice ser v10 pero a la que le faltan tablas, índices, disparadores o columnas
  (`sync_devices`, etc.) se completa al abrirla (`sonoteca sync-devices` fallaba con «no such table: sync_devices» en una base
  real; la causa exacta sigue sin confirmar). Comprobación barata (~0,1 ms por conexión). Prueba nueva en `test_sync_schema.py`.

## [1.0.1] - 2026-11-12
**Android, fase 1 de 6: base de sincronización en el escritorio** (esquema **v10**). Todavía no existe la app Android.
- Esquema v10 (migra solo desde v9, repetible si se interrumpe): `tracks.uuid` y `playlists.uuid` (identidad estable entre
  dispositivos), `playlists.updated_at`, `files.content_hash` (SHA-256 con caché por tamaño y fecha), tablas
  `deleted_playlists` (borrados que se propagan) y `sync_devices`. Los uuid y las marcas de tiempo los mantienen
  disparadores de SQLite: el escáner, las listas y la importación no cambian.
- `core/content_hash.py`: huella con caché; no relee archivos que no cambiaron.
- `sync/`: servidor HTTPS (`sonoteca sync-serve [--solo-usb] [--port]`) con certificado autofirmado que el móvil fija por
  huella, emparejamiento con código de 6 dígitos de un solo uso (5 min, 5 intentos) y token (solo se guarda su SHA-256),
  manifiesto, descarga de audio con `Range` y verificación por huella, portadas, letras y recepción de listas
  (última modificación gana). `sonoteca sync-devices [--revocar ID]`.
- Solo audio, portadas y letras; el video no se sincroniza. Protocolo en `docs/SYNC.md`.
- Dependencia nueva: `cryptography>=42`.
- Pruebas: `tests/test_sync_schema.py`, `test_sync_merge.py`, `test_sync_server.py` (servidor HTTPS real en 127.0.0.1).

## [1.0.0] - 2026-11-10
**Primera versión estable.** Es la versión 0.15.0 confirmada: se quita la etiqueta «beta» (README, nombres de los paquetes
`Sonoteca-<versión>-<sistema>-<arq>`). Reúne la tanda 0.14.x:
- Biblioteca con registro de carpetas y exclusiones; quitar canciones/álbumes/carpetas de la biblioteca sin tocar archivos;
  listas creadas desde carpetas; Artistas tras «Buscar música».
- Cabeceras de columna que ordenan, artista y álbum como enlaces, columna «En lista», ruta completa en el editor de tags.
- Duplicados «misma canción, otro bitrate o formato».
- Binario macOS más ligero (PySide6 6.12, ~162 MB).
- Linux: arranque sin variables de entorno (sin `libstdc++` empaquetada), mini-reproductor en Wayland, aviso de vídeo sin imagen.
- Windows: ventana mini con barra de título, escritura de tags de la pista que suena aplazada (0.14.21).
- Sesión recordada entre ejecuciones (0.15.0). Verificada por el usuario.
- Capturas de pantalla en el README (`docs/capturas/`) y `docs/CREDITOS.md`. Texto del aviso de descarga de portadas con mayúscula inicial.
- «Acerca de Sonoteca» muestra la licencia (MIT, copyright), el repositorio y el correo de contacto (enlaces que abren el
  navegador y el cliente de correo). Datos en `sonoteca/__init__.py`; `pyproject.toml` añade correo y `[project.urls]`.

## [0.15.0] - 2026-11-10
Cierre de la tanda 0.14.x (beta). Incluye 0.14.6–0.14.21 y lo siguiente:
### Añadido
- **La app recuerda la sesión**: al cerrar (y poco después de cada cambio, por si se cierra de golpe) guarda la **lista de
  reproducción** con su orden exacto (también el aleatorio), la **pista actual y el punto** en que iba, **Aleatorio**,
  **repetir**, el **volumen** y el **silencio**. Al abrir, todo vuelve **en pausa** (no empieza a sonar sola) y se retoma
  con Play. Archivo `session.json` en la carpeta de datos; guarda rutas de archivo (no ids), así que sobrevive a
  re-escaneos e importaciones. Lo que ya no esté en la biblioteca se omite; si falta el archivo de la pista actual (disco
  desconectado) la lista se recupera sin cargarla. «Empezar desde cero» la borra.
- `core/session.py`, `PlayQueue.snapshot/restore`, `PlayerBackend.open_paused` (Qt: carga, salta al punto al terminar de cargar
  y queda en pausa), `PlayerController.saveState/restoreState`.
### Límites conocidos
- No se restauran la página abierta ni «Detener» en la página del álbum/lista de origen (`sourceKey`), ni las marcas «a
  continuación». Si se pulsa Play antes de que termine de cargar, la pista puede empezar desde el inicio.
*(Probado aquí, lógica pura: ida y vuelta de la lista con aleatorio, pistas desaparecidas, pista actual ausente, datos
corruptos, lectura/escritura del archivo y consultas a SQLite. Tests nuevos, backend Qt y UI: sin ejecutar.)*

## [0.14.21] - 2026-11-10
### Cambiado (Windows)
- **Editar los tags de la pista que suena ya no toca su archivo mientras suena** (se acabaron la pausa y el corte). La copia
  nueva se escribe y verifica igual que antes, pero se guarda como **escritura aplazada** (`.nombre.sonoteca-pending.ext`,
  oculta, junto al archivo). La base de datos, el reproductor y las portadas leen de esa copia, así que los tags nuevos se
  ven al instante; el archivo real se reemplaza al quedar libre: **al terminar la canción, al cambiar de pista, al terminar o
  vaciar la lista, al cerrar la app** y, si la app se cerró de golpe, **al arrancar** (diario `pending_tags.json`).
  - Varias ediciones seguidas se acumulan sobre la misma copia. Un archivo eliminado nunca se recrea al volcar.
  - Si el reemplazo sigue bloqueado tras los reintentos (antivirus, indexador) también se aplaza en vez de fallar (solo Windows).
  - Aviso al editar: «… se guardará en su archivo al terminar».
  - macOS y Linux no cambian (reemplazan el archivo al instante, como antes).
- Eliminado el diseño de 0.14.20 (`before_replace/after_replace`, `releasePath/restorePath`, `fade_out`, `resume`): ya no se
  suelta ni se recarga la pista, así que no hay fundidos.
- Nuevo `core/pending_tags.py`; `write_tags(..., is_busy, defer_on_lock)` devuelve `False` si dejó la escritura aplazada;
  `read_tags`, `extract_embedded_cover` y la caché de miniaturas leen de la copia pendiente.
*(Probado aquí con mutagen simulado: aplazar, acumular, volcar, escribir libre con pendiente previa, bloqueo→aplazar, volcado
bloqueado, archivo borrado, `flush_all` con la pista que suena, diario corrupto. Tests nuevos, UI/Qt y Windows: sin ejecutar.)*

## [0.14.20] - 2026-11-09
### Corregido (Windows)
- **Editar los tags de la pista que suena dejaba la reproducción parada durante toda la escritura** y el fundido de 0.14.19 no
  se notaba (bloqueaba el hilo principal con `sleep`, y Qt aplica el volumen desde el bucle de eventos). Rediseño:
  - `write_tags` acepta `before_replace(ruta)` / `after_replace(ruta)`; la copia temporal se escribe y verifica **con la pista
    sonando** y solo se suelta el archivo en el instante del reemplazo (`apply_edit` los reenvía).
  - `LibraryController` pide al reproductor soltarla (`releaseRequested` con un `threading.Event`, espera máx. 3 s) y avisa al
    terminar (`fileReplaced`, también si el reemplazo falla). `PlayerController.releasePath/restorePath` sustituyen a
    `releaseFiles/restoreAfterEdit` y `beforeEdit`.
  - Fundido de salida (120 ms) y de entrada (200 ms) con QTimer, sin bloquear. `PlayerBackend.resume()` recarga la pista y,
    al estar cargada (no a los 300 ms fijos), salta al mismo punto; vuelve a sonar o queda en pausa como estaba. Si no llega a
    cargar, el volumen se restituye a los 4 s.
  - La pausa que queda (fundido + reemplazo + recarga) debería ser de una fracción de segundo.
*(Probado aquí: orden `copia → escribe → verifica → SOLTAR → reemplazo → RECARGAR` y que `RECARGAR` corre si el reemplazo falla,
con mutagen simulado. Los tests nuevos y toda la UI/Qt, sin ejecutar. Que Qt cierre el archivo a tiempo y que el fundido se oiga:
sin verificar en Windows.)*

## [0.14.19] - 2026-11-09
### Mejorado (Windows)
- **Editar los tags de la pista que suena ya no corta el sonido en seco.** Antes de soltar el archivo el volumen baja a 0 en
  ~150 ms (`PlayerBackend.fade_out`; bloquea la interfaz ese instante) y, al recargar la pista, entra en silencio y sube en
  ~250 ms (`fade_in`, con QTimer). Si estaba en pausa, no hay fundido. La pausa mientras se escribe sigue existiendo (es
  inherente a soltar el archivo). `fade_in` por defecto fija el volumen de golpe en backends sin soporte.
### Confirmado
- 0.14.18 (Pablo): arreglados el bloqueo de la ventana de portadas y el mini reproductor (botón maximizar incluido).
*(Probado aquí: sintaxis; el test nuevo no se ejecutó (sin pytest ni PySide6). Que el fundido se oiga como se espera con Qt en
Windows, sin verificar.)*

## [0.14.18] - 2026-11-09
### Corregido
- **Todas las plataformas: «Buscar portada e información» dejaba actuar a lo que hay detrás.** Marcar una opción del diálogo
  afectaba a las canciones de la página (como pasó antes con el editor de tags). `AlbumLookup` ahora bloquea la entrada de las
  filas mientras está visible (`DragState.inputBlocked`, igual que `TagEditor`; el `Binding` de `Main.qml` también lo cubre).
  No se tocó `ArtistLookup` (vive dentro de una página que se desactivaría): sin verificar si tiene el mismo fallo.
- **Windows: al volver del mini el botón maximizar quedaba deshabilitado.** Hipótesis: se cambiaban los flags con el tamaño aún
  fijo (mínimo = máximo) y Windows quitaba el botón. `exitMini()` restaura primero los límites y luego los flags.
### Confirmado / pendiente
- 0.14.17 en Windows: el mini ya tiene barra de título (antes era muy delgada) y la ventana normal la conserva.
- **Pendiente (siguiente entrega)**: al editar los tags de la pista que suena en Windows se oye un corte brusco antes de seguir
  (inherente a soltar el archivo; se estudia un fundido de salida/entrada del volumen).
*(Probado aquí: aserciones de texto de los tests de QML; los tests y toda la UI, sin ejecutar.)*

## [0.14.17] - 2026-11-09
### Corregido (Windows)
- **No se podían editar los tags de la canción que suena** («PermissionError: [WinError 5] Acceso denegado» al reemplazar el
  archivo): el reproductor la mantiene abierta. Ahora, al empezar la edición, el reproductor suelta el archivo si es el que
  suena (`LibraryController.beforeEdit` → `PlayerController.releaseFiles`, solo en Windows) y al terminar la vuelve a cargar en
  el mismo punto y con el mismo estado (`restoreAfterEdit`). Además `tag_writer.write_tags` reintenta `os.replace` hasta
  12 veces cada 0,15 s si recibe PermissionError (el motor tarda en cerrar el archivo; también cubre antivirus/indexador).
- **Mini reproductor sin barra de título en Windows** (tamaño correcto, pero no se podía mover). Hipótesis sin verificar: al
  reasignar `flags` a `Qt.Window` a secas se perdían los botones/título. Ahora `normalFlags` y `miniFlags` piden explícitamente
  título, menú del sistema y botones; el mini solo añade «siempre encima». Sin cambios en Wayland (no se tocan los flags).
### Confirmado
- El aviso de video sin imagen aparece en Linux y en Windows (Pablo).
*(Probado aquí: la lógica del reintento con mutagen simulado (3 intentos y éxito; se rinde tras 4) y aserciones de texto del
mini. Los tests nuevos de `test_tag_writer` y `test_player_controller` y toda la UI: sin ejecutar.)*

## [0.14.16] - 2026-11-09
### Añadido
- **Aviso cuando un video suena pero no se ve** (p. ej. AV1 en un equipo sin decodificación por hardware: el FFmpeg de Qt no trae
  decodificador por software). A los 3 s de empezar a sonar un video, si el motor no ha recibido ningún fotograma
  (`PlayerBackend.video_frames()`, contado en `QtPlayerBackend` con `videoFrameChanged`), sale un aviso una vez por pista:
  «No se puede mostrar el video de «…» en este equipo (códec sin soporte); se reproduce solo el audio». Sin botón de abrir otro
  programa (decisión de Pablo). Los avisos de reproducción duran 5 s.
### Confirmado
- Mini reproductor en Linux/Wayland: con 0.14.15 se comporta bien (Pablo).
*(Probado aquí: sintaxis y lógica por lectura; los tests nuevos de `test_player_controller` no se ejecutaron (sin pytest ni PySide6). UI y detección en Qt, sin ejecutar.)*

## [0.14.15] - 2026-11-09
### Corregido (hipótesis, sin verificar en Linux)
- **Mini reproductor en Linux/Wayland**: quedaba más grande que la pantalla (antes) o casi del tamaño normal y en posición
  arbitraria, y solo se encogía al hacer doble clic en la barra o en «restaurar». Hipótesis: en Wayland cambiar `flags` recrea la
  ventana y el compositor ignora el tamaño fijado justo antes. Ahora, en Wayland, no se cambian los `flags` (no hay «siempre
  encima» ni posición fija en ese protocolo); si la ventana estaba maximizada se espera a que pase a normal antes de encogerla, y
  el tamaño se aplica de nuevo a los 150 ms. En macOS/Windows/X11 el comportamiento es el mismo de antes.
### Diagnosticado, sin cambios
- **Vídeos AV1 en Linux se oyen pero no se ven**: el registro de FFmpeg muestra que solo hay decodificación por hardware
  (`av1_vaapi`) y la GPU (Intel Ice Lake) no la soporta; el FFmpeg de Qt no parece traer decodificador por software.
  Pendiente de decidir un aviso «códec no soportado» u «Abrir con otro programa».
*(Probado aquí: aserciones de texto del test nuevo y de `test_mini_player`. La UI, sin ejecutar; no hay pytest ni Qt en mi entorno.)*

## [0.14.14] - 2026-11-09
### Corregido
- `packaging/build_linux_docker.sh` en Linux con SELinux (Fedora): el contenedor fallaba con «tar: /src: Cannot open: Permission
  denied». Ahora monta la carpeta con `:z` (solo en Linux; en macOS/Windows no cambia).
### Confirmado
- Con el paquete 0.14.5, quitar `libstdc++.so.6` de `_internal` hace que abra con la ventana normal (causa de 0.14.13).
*(Probado aquí: `bash -n` del script. La compilación en Fedora, sin ejecutar.)*

## [0.14.13] - 2026-11-09
### Corregido
- **Linux: la ventana no abría en Fedora/Wayland** («EGL not available», «Failed to create RHI», `core dumped`). Causa: el
  paquete incluía la `libstdc++` de Debian 12 (GLIBCXX_3.4.30) y los controladores Mesa del sistema necesitan una más nueva
  (3.4.32 en Fedora 42). `sonoteca.spec` ya no empaqueta `libstdc++` en Linux; se usa la del sistema (requisito GCC 12+).
- Evidencia: informe del usuario (equipo físico, Intel Ice Lake): con `libstdc++` del sistema por delante arrancan las
  pruebas 2 y 3; también con render por software. No había bibliotecas EGL/GL en el paquete (descartada esa parte de la hipótesis).
*(Probado aquí: sintaxis del spec. La compilación y el arranque en Fedora, sin ejecutar.)*

## [0.14.12] - 2026-11-09
### Cambiado
- `diagnose.sh` acepta la carpeta del paquete como argumento y avisa (y se detiene) si en la carpeta no hay `sonoteca` ni
  `_internal`; antes, lanzado desde el código fuente, producía un informe sin datos del paquete. El informe se escribe en la
  carpeta actual.
*(Probado aquí contra un paquete simulado, carpeta inexistente y carpeta equivocada.)*

## [0.14.11] - 2026-11-09
### Añadido
- **`packaging/linux/diagnose.sh`** (se copia dentro del `.tar.gz` de Linux): informe de arranque para el fallo «EGL not available /
  Failed to create RHI» en Wayland (sistema, virtualización, bibliotecas del paquete que pueden chocar con el sistema,
  dependencias que faltan y 7 pruebas de arranque con `LD_PRELOAD`, `xcb` y render por software). No modifica nada y no usa tus datos
  (carpeta temporal). Documentado en `docs/COMPILAR.md`.
### Sin cambios de comportamiento
- Todavía **no** se corrige el arranque en Linux: la causa no está confirmada (ver hipótesis en `docs/COMPILAR.md`). El arreglo
  (excluir del paquete las bibliotecas de gráficos y `libstdc++`, o un sondeo de OpenGL con retroceso automático a software) se
  decidirá con el resultado del informe.
*(Probado aquí: sintaxis y ejecución del script contra un paquete simulado. En Fedora, sin ejecutar.)*

## [0.14.10] - 2026-11-08
### Añadido
- **Crear listas a partir de carpetas** (página Listas ▸ «Crear desde carpetas…»). Solo con carpetas que «Buscar música» ya
  registró. Cada carpeta marcada da una lista con el nombre de la carpeta.
  - **Subcarpetas:** cada carpeta que las tenga ofrece «con subcarpetas»; con eso la lista incluye también toda la música de sus
    subcarpetas. Además aparecen las carpetas «madre» donde se bifurca la música (p. ej. «Beatles» con «Abbey Road» y
    «Revolver») aunque no tengan música propia; esas siempre incluyen sus subcarpetas. Las carpetas que solo llevan a una única
    rama no se repiten.
  - **Nombre repetido:** si ya existe una lista con ese nombre (sin distinguir mayúsculas), o dos carpetas elegidas se llaman
    igual, el diálogo **pregunta** por cada caso: «Crear con otro nombre» (por defecto: «Nombre (2)»), «Agregar a esa lista» (sin
    repetir canciones que ya estén) u «Omitir». Si no hay conflictos, crea las listas directamente.
  - **Orden dentro de la lista:** por carpeta (orden natural: «Disco 2» antes que «Disco 10»); en cada carpeta, por disco y número
    de pista y después por nombre de archivo.
  - No se toca ningún archivo.
- `core/folder_lists.py` (`plan`, `apply`, `folder_track_ids`, `unique_name`), `library_folders.list_candidates`, y en
  `PlaylistController`: `folderCandidates`, `planFolderLists`, `createFromFolders`.
*(Lógica probada aquí con SQLite real y tags simulados: 9 pruebas en `tests/test_folder_lists.py`. El diálogo Qt y su prueba
`tests/test_folder_lists_ui.py` (salvo las comprobaciones estáticas), sin ejecutar.)*

## [0.14.9] - 2026-11-08
### Añadido
- **Botón «Quitar de la biblioteca…» junto a «Seleccionar canciones»** en la página del álbum y en los resultados de búsqueda.
  - Con el modo selección activo actúa **solo sobre las canciones marcadas** («Quitar seleccionadas (N) de la biblioteca…»; sin
    ninguna marcada está desactivado, para no quitar de más por accidente).
  - Sin selección: en el álbum quita **todo el álbum** que se está viendo («Quitar álbum de la biblioteca…»); en la búsqueda,
    las canciones encontradas («Quitar resultados de la biblioteca…»; si el resultado es un solo álbum o artista, las suyas).
  - Siempre con confirmación (nombra el álbum o cuenta las canciones), igual que el menú ⋮ de 0.14.8: sale de «Reproduciendo» y
    de las listas, el archivo no se toca y queda excluido de «Buscar música».
  - Si se quitó el álbum completo, la página vuelve atrás (o a Álbumes) porque ya no hay nada que mostrar.
- **Carpetas:** se quitan desde Archivo ▸ Carpetas de la biblioteca… (0.14.7); no hay botón aparte junto a «Seleccionar» (decisión de Pablo).
### Cambiado
- `confirmRemoveFromLibrary(ids, label, whole)` en `Main.qml` acepta una descripción y la marca de «álbum completo»; el texto de
  la confirmación ya no dice «seleccionadas» cuando no hubo selección.
*(Pruebas estáticas de cableado en `tests/test_remove_buttons.py`; la UI Qt, sin ejecutar.)*

## [0.14.8] - 2026-11-08
### Añadido
- **«Quitar de la biblioteca…» en el menú ⋮ de canciones** (el menú único de todo el programa: álbumes, artistas, búsqueda, Inicio,
  listas, Por revisar y la lista «Reproduciendo»). Funciona con una o varias canciones seleccionadas y siempre pide confirmación.
  La canción sale de la biblioteca, de las listas de reproducción y de **«Reproduciendo»** (si sonaba, se pasa a la siguiente o se
  detiene), y su archivo queda **excluido** de «Buscar música». **No se toca el archivo del disco.** Para volver a tenerla:
  Archivo ▸ Carpetas de la biblioteca… ▸ «Volver a incluir» (aparece como «Canción: ruta») y repetir «Buscar música».
- `LibraryController.removeFromLibrary(ids)` (usa `library_folders.exclude_files`, sin ninguna operación sobre archivos).
### Distinto de «Eliminar archivo (a la papelera)»
- Esa opción de «Por revisar» sigue igual: mueve el archivo a la papelera. «Quitar de la biblioteca» nunca lo hace.
*(Comprobado aquí: la lógica de exclusión (0.14.7) y las pruebas estáticas de cableado. La UI Qt y la prueba con controladores
`test_remove_from_library_keeps_files_leaves_the_queue_and_survives_rescan`, sin ejecutar.)*

## [0.14.7] - 2026-11-08
### Añadido
- **Registro de carpetas con música.** «Buscar música» guarda las carpetas y subcarpetas donde encuentra música
  (`library_folders`); en bibliotecas existentes se rellena sola al actualizar (migración **v9**, a partir de las pistas ya
  indexadas). Tras cada escaneo el registro bajo la carpeta escaneada queda exactamente igual a lo que se vio.
- **Archivo ▸ Carpetas de la biblioteca…**: lista las carpetas con su número de canciones (subcarpetas con sangría) y permite
  **quitarlas de la biblioteca**, con confirmación. Quitar una carpeta saca de la biblioteca todo lo que contiene (subcarpetas
  incluidas), también de las listas de reproducción, y la **excluye** de los escaneos siguientes (`excluded_paths`).
  **No se toca ningún archivo del disco** (ni papelera ni borrado). Las excluidas aparecen debajo con «Volver a incluir»; para
  traer la música de vuelta hay que repetir «Buscar música».
- El escáner salta las carpetas y archivos excluidos (`Exclusions`, `iter_media_files(root, exclusions)`). Si la carpeta que se
  pide buscar está excluida, no se escanea ni se quita nada y el resumen lo dice.
- `core/library_folders.py` (`exclude_folder`, `exclude_files`, `include_again`, `list_folders`, `list_excluded`) y
  `FoldersController` (`libraryFolders`). `exclude_files` queda listo para 0.14.8 (quitar canciones sueltas) y no tiene
  interfaz todavía.
*(Lógica probada aquí con el esquema real y las lecturas de tags simuladas: 10 pruebas en `tests/test_library_folders.py`.
La UI Qt, el diálogo y su prueba `tests/test_library_folders_ui.py`, sin ejecutar.)*
*(Pendiente conocido: si una canción quitada estaba en la lista «Reproduciendo», sigue ahí hasta que se vacíe.)*

## [0.14.6] - 2026-11-08
### Cambiado
- **Al terminar «Buscar música» se abre la sección Artistas** (antes, Inicio). Solo si el escaneo añadió canciones; si no hay
  nada nuevo, la vista actual no cambia. `Main.qml`, manejador `ScanDialog.onFinished`.
*(UI Qt sin ejecutar; cambio de una línea.)*

## [0.14.5] - 2026-11-07
### Añadido
- **El artista es un enlace en todas las listas** (como ya lo era el álbum): pulsarlo abre la página del artista. Vale para el
  artista debajo del nombre (también en la lista «Reproduciendo» de la derecha) y para la columna propia. Componente nuevo
  `LinkText` (el álbum también lo usa); `NavBus.artistRequested`.
- **Columna «En lista»** (✓): indica si la canción ya está en alguna lista guardada; el tooltip dice en cuáles. Aparece desde
  filas de 760 px y no en las listas guardadas (allí todas lo están). `playlists.inLists/listNames`, `member_track_ids`,
  `lists_with_track` (el conjunto se guarda hasta el próximo cambio de listas).
### Cambiado
- **Artista en columna propia solo si la ventana es ancha** (filas desde 1180 px). Con menos ancho el artista va debajo del nombre
  y no hay columna «Artista»; en la cabecera esa columna se llama «Nombre · Artista» (cada palabra ordena por lo suyo).
  Umbrales de las filas: año 360 · álbum 560 · «En lista» 760 · reproducciones 940 (antes 860) · artista 1180. El álbum se lleva el
  30 % del ancho libre cuando hay columna de artista (42 % si no).
- **Por revisar: solo Nombre · Tags · Tipo · Duración.** Sin las columnas de artista, álbum ni año, el nombre ya no se recorta por
  ellas. «Tags» dice *Con tags* / *Sin tags* (sin tags = artista y título deducidos del nombre; con tags y en la lista = posible
  archivo dañado, sin duración) y «Tipo», *Video* / *Música*. Las cuatro cabeceras ordenan (`tags`, `kind`, `duration` en
  `TrackSort.js`). `list_incomplete` devuelve `kind` y `duration`.
### Corregido
- En la página Listas (vista de lista), el texto «N canciones · duración» ahora se recorta con «…» si no cabe.
*(Lógica de datos probada aquí con el esquema real; la UI Qt, sin ejecutar. El orden de los nombres de lista en el tooltip sigue el
de la página Listas: sin distinguir mayúsculas pero con las tildes después de la Z.)*

## [0.14.4] - 2026-11-06
### Añadido
- **El editor de tags muestra dónde está guardado el archivo.** Bajo el título aparece «Ruta:» con la **ruta completa** de la canción
  (texto seleccionable, para copiarla); con varias pistas, «Ubicación:» con cuántos archivos son y su carpeta (o, si están en
  varias, cuántas carpetas y la carpeta común). Vale para todos los sitios desde los que se editan tags (menú de una canción,
  álbumes, artistas, búsqueda, Por revisar…), porque todos usan el mismo editor, y se ve en todos los pasos (formulario, revisión,
  guardado). `tag_edit.describe_location`; `common_values` devuelve `location`. *(UI sin ejecutar.)*

## [0.14.3] - 2026-11-06
Medido en macOS con PySide6 6.12.0: el binario pesa **161,9 MB** (179,2 MB en la 0.12).
### Cambiado
- **El extra `ui` pide `PySide6-Essentials` y `PySide6-Addons`** en vez del metapaquete `PySide6`: desde 6.12 este instala además
  `PySide6_WebEngine` (~115 MB) y `PySide6_Pdf`, que la app no usa (la poda ya los quitaba del binario, pero engordaban el entorno).
- **`packaging/build-constraints.txt` fija PySide6 6.12.0** (la versión verificada) para que una versión nueva no cambie el peso
  sin avisar.
- **SQLite: `PRAGMA synchronous = NORMAL`** (con WAL). El escáner hace una transacción por archivo y cada una hacía `fsync`;
  medido en una máquina de desarrollo: 2 000 transacciones, 0,24 s → 0,02 s (mucho más en Windows/discos lentos). Sin riesgo de
  corrupción; ante una caída del sistema puede perderse lo último escrito.
### Añadido
- **`SONOTECA_DEBUG_TIMING=1`**: escribe en stderr el tiempo de cada fase del arranque (imports, base de datos y controladores,
  QML cargado, primer fotograma). Solo diagnóstico; no puede impedir el arranque.
- `docs/RENDIMIENTO.md`: mediciones de la base de datos y la búsqueda (con 2 000 y 20 000 canciones no hay cuello de botella) y cómo
  medir arranque y fluidez (`QSG_RENDER_TIMING`, `QSG_VISUALIZE`…). El informe de tamaño muestra también si hay wheels sin usar.
*(Sin cambios en la interfaz. La medición de arranque y el cambio de dependencias, sin ejecutar aquí.)*

## [0.14.2] - 2026-11-06
### Añadido
- **Informe de tamaño del binario** (`packaging/size_report.py`): al final de cada compilación (macOS, Windows, Linux/Docker) agrupa el
  paquete por categoría (FFmpeg, Qt Multimedia, QML y plugins de Qt, PyObjC, Python…), lista los archivos más pesados y lo guarda en
  `dist/size-report-<sistema>.json`; en la compilación siguiente lo compara con el anterior (MB por categoría, versiones de
  paquetes que cambiaron —p. ej. PySide6— y archivos nuevos o que más crecieron). Opcional `--budget-mb`.
- **`packaging/build-constraints.txt`**: versiones fijas solo para compilar (vacío por defecto; los tres scripts lo usan con
  `pip install -c`). Sirve para fijar PySide6 si el informe confirma que sus actualizaciones inflan el binario (FFmpeg).
### Cambiado
- Poda de Qt ampliada con módulos QML que la app no importa (NativeStyle, Particles, Effects, LocalStorage y Qt SQL, Qt.labs) y las
  bibliotecas huérfanas de los estilos de Quick Controls ya podados; `AppKit` deja de forzarse como importación oculta en macOS;
  `excludes` suma `setuptools`, `pkg_resources`, `pip`, `wheel`, `numpy` y `PIL`. Nuevo `tests/test_packaging_prune.py`: la poda
  no puede quitar nada de lo que importa el QML.
- Documentación: `docs/COMPILAR.md` §6b «Tamaño del binario» (qué suele pesar, cómo medirlo, qué se descartó y por qué).
*Esta versión no cambia la app. Aquí no se puede compilar ni medir el binario: el ahorro de estas podas es pequeño y está sin
medir; si la prueba de humo falla o los diálogos de archivos no abren, compila con `SONOTECA_NO_PRUNE=1` y envía `build/pruned.txt`.*

## [0.14.1] - 2026-11-06
### Añadido
- **Duplicados: la misma canción en otro bitrate o formato.** En *Buscar duplicados…* (Por revisar) hay dos pestañas: *Archivos
  idénticos* (como hasta ahora) y *Misma canción, otro bitrate o formato*: mismo artista y título (sin distinguir tildes ni
  mayúsculas) y duración casi igual (±2 s) en archivos distintos —p. ej. un MP3 a 128 kbps y otro a 320 kbps o un M4A—. Por
  defecto se conserva la de mayor bitrate; cada fila muestra álbum, bitrate y formato para que elijas (puede ser la misma canción
  en un disco y en un recopilatorio). Se excluyen pistas sin artista conocido, sin título o sin duración, y los grupos cuyos
  archivos son idénticos (salen en la otra pestaña).
- Como no se puede comparar el contenido, al eliminar se comprueba en ese momento —con los datos de la biblioteca, no con lo
  que mostró la pantalla— que la copia siga coincidiendo con la conservada en artista, título y duración, que la conservada
  exista y que sean archivos distintos; todo va a la papelera y la confirmación avisa de que NO son idénticas.
  (`duplicates.find_similar_groups`, `file_delete.delete_duplicates(mode="similar")`, `library.similarGroups/deleteSimilar`.)
  *(Lógica probada aquí con un arnés; pytest y la UI sin ejecutar.)*

## [0.14.0] - 2026-11-06
**Primera beta.** El proyecto pasa de alfa a beta (README, insignia y nombres de los paquetes: `…-beta-…`).
### Añadido
- **Cabeceras de columna que ordenan las listas de canciones**: *Nombre, Artista, Álbum, Año, Más escuchadas* (clic = ascendente,
  otro = descendente, otro = orden original; «Más escuchadas» empieza por las que más suenan; las canciones sin año o sin álbum
  quedan al final; empates estables y sin distinguir tildes ni mayúsculas). Están en álbumes, resultados de búsqueda, Inicio,
  canciones destacadas de un artista, listas de Por revisar y listas guardadas. En una lista guardada el orden elegido es solo una
  vista (el orden guardado no cambia; mientras tanto no se reordena arrastrando; quitar y reproducir usan la posición correcta).
  La lista «Reproduciendo» no lleva cabecera: su orden es el de reproducción. Nuevos: `ColumnHeader`, `SortLabel`, `TrackSort.js`.
### Corregido
- **El enlace del álbum no funcionaba en Inicio, búsqueda, artistas ni Por revisar** (`TrackRow`): el área de clic de toda la fila
  se dibujaba encima de las celdas y se tragaba el clic. Las celdas pasan por encima (`z: 1`). *(Las listas guardadas y la cola, con
  `ListTrackRow`, ya funcionaban.)*
### Documentación
- README actualizado a la beta: funciones nuevas, columnas y orden, listas en cuadrícula, preferencias de interfaz, mini reproductor,
  Aleatorio, Por revisar y duplicados, estado y limitaciones conocidas.
*(Lógica de orden probada aquí con Node; la UI Qt, sin ejecutar.)*

## [0.13.0] - 2026-11-05
Cierra la tanda 0.12.1–0.12.15 (incluye todo lo de esas versiones; ver sus entradas).
### Añadido
- **El álbum de las columnas de las listas es un enlace** a la página del álbum (subrayado y color de acento al pasar el ratón;
  el clic derecho sigue abriendo el menú de la fila). Las filas piden la navegación por el bus `NavBus`, que escucha `Main`.
- **Seleccionar canciones concretas para agregarlas a una lista**, en álbumes y en resultados de búsqueda: botón «Seleccionar
  canciones» → casilla en cada fila (un clic marca/desmarca; no reproduce ni arrastra mientras tanto) y barra inferior con
  «Seleccionar todas / Quitar selección», «Nueva lista», «Guardar en lista…» (con el aviso de repetidas de 0.12.8) y «Cancelar».
  Componentes nuevos `SelectionState` y `SelectionBar`. *(UI sin ejecutar.)*
### Resumen de la tanda
Por revisar (0.12.1) · Aleatorio solo reordena la lista (0.12.2) · bloqueo del editor de tags (0.12.3-5) · duplicados bool y menú
(0.12.4) · icono ABC (0.12.5) · duplicados idénticos con cualquier nombre (0.12.6) · botones de búsqueda (0.12.7) · aviso de
repetidas en listas (0.12.8) · mini reproductor y avisos arriba (0.12.9-13) · columnas (0.12.10, 0.12.15) · listas en cuadrícula
(0.12.14) · almacén de preferencias (0.12.15).

## [0.12.15] - 2026-11-05
### Añadido
- **Almacén de preferencias de interfaz** (`core/prefs.py` + `ui/prefs_controller.py`, expuesto a QML como `prefs`): un JSON
  pequeño `ui_prefs.json` en la carpeta de datos (escritura atómica; archivo ausente o dañado = sin preferencias; si no se puede
  escribir, se conserva en memoria). Valores tipados `boolValue/intValue/stringValue` y `setBool/setInt/setString`. «Empezar
  desde cero» también lo borra. Primer uso: la **vista en cuadrícula de Listas ahora se recuerda entre sesiones**.
### Corregido
- **Las columnas de las listas se desalineaban de una canción a otra.** La duración, la etiqueta (VIDEO…) y las columnas de
  álbum/año/reproducciones cambiaban de ancho o desaparecían según los datos de cada fila. Ahora todas tienen ancho fijo
  (`Theme.durationColumn` = 60, alineada a la derecha; 48 en el panel estrecho); la columna de álbum y la de año existen en todas
  las filas de una página si la página las da (aunque una canción no tenga el dato); la etiqueta pasa al final de la columna del
  nombre. *(UI sin ejecutar; la lógica de preferencias, probada aquí con un script.)*

## [0.12.14] - 2026-11-05
### Añadido
- **Listas de reproducción en cuadrícula.** En la página Listas, dos botones (lista / cuadrícula) a la derecha de «Nueva lista»
  cambian la vista; la cuadrícula muestra la portada (collage) en tarjetas con nombre y número de canciones y duración, y se
  adapta al ancho. La vista elegida se conserva mientras la app esté abierta (aún no se guarda entre sesiones). Iconos nuevos
  `iconGrid` e `iconRows`. *(UI sin ejecutar.)*

## [0.12.13] - 2026-11-05
### Corregido
- **La app no arrancaba: «MiniPlayer.qml: id is not unique».** En la 0.12.12 reordené `MiniPlayer.qml` con un script y dejé
  la portada, el título y la animación duplicados. El archivo queda con una sola copia de cada bloque. Nuevo
  `tests/test_qml_ids.py`: ningún QML puede repetir un `id` ni tener llaves desbalanceadas. *(Ids y llaves de todos los QML
  comprobados aquí con un script; la app sin ejecutar.)*

## [0.12.12] - 2026-11-05
### Cambiado
- **Mini reproductor: el título va sobre la portada** (franja baja, con fondo oscuro de contraste y el texto en el color de
  acento) y la ventana baja a **236 px** de alto (antes 262; 328 en la 0.12.10). La portada mide 170 px y los botones quedan
  debajo.
- **Avisos emergentes arriba de la ventana** (antes abajo, donde los tapaba la barra de reproducción), incluido el de «tags
  actualizados». En el mini reproductor el aviso ya no se estrecha a 64 px. *(UI sin ejecutar.)*

## [0.12.11] - 2026-11-05
### Cambiado
- **Mini reproductor: alto al 80 %** (328 → 262 px) **y título debajo de la portada.** La portada (166 px, cuadrada) queda
  arriba, el título con desplazamiento justo debajo y la fila de botones al final. *(UI sin ejecutar.)*

## [0.12.10] - 2026-11-05
### Cambiado
- **Columnas de las listas: Nombre/Artista, Álbum, Año y Duración.** El año ahora se muestra desde filas de 360 px (antes
  solo desde 860), así también aparece en el panel «Reproduciendo» de la derecha; las reproducciones siguen en filas anchas.
  El álbum se lleva el 42 % del ancho libre (antes ~24 %, máx. 240 px), de modo que la columna del nombre ya no se estira por
  todo el espacio; los nombres largos se recortan con «…». *(UI sin ejecutar: conviene ajustar los porcentajes mirándolo.)*

## [0.12.9] - 2026-11-05
### Cambiado
- **Mini reproductor: título de la canción sobre una portada algo más pequeña.** El título va arriba en el color de acento
  (cian); si es más largo que el ancho se desplaza (pausa, recorre, pausa, vuelve) cada pocos segundos para verse completo, y si
  cabe queda centrado. La portada pasa a ser 48 px más estrecha que la ventana; el artista sigue como tooltip de la portada.
  *(UI sin ejecutar.)*

## [0.12.8] - 2026-11-05
### Añadido
- **Al guardar canciones en una lista se detecta si ya estaban.** Vale para el selector «Agregar a una lista» y para arrastrar
  canciones a una lista de la barra lateral. Si alguna ya está, un aviso pregunta: **Cancelar**, **Agregar solo las nuevas** o
  **Agregar todas** (repitiendo las que ya tiene); con una sola canción, o si todas ya estaban, **Agregar de nuevo**.
  Antes se repetían en silencio y el aviso «ya estaba» de arrastrar nunca llegaba a salir. Nuevo: `playlists.already_in`,
  `add_tracks(skip_existing=…)`, `existingCount` / `addNewTracks`. *(Lógica y UI sin ejecutar aquí.)*

## [0.12.7] - 2026-11-05
### Añadido
- **Resultados de búsqueda: botones «Nueva lista», «Guardar en lista…», «Portada e info» y «Editar tags».** Actúan sobre las
  canciones encontradas; si no hay canciones pero el resultado es un solo álbum o un solo artista, sobre las suyas.
  «Nueva lista» crea una lista de reproducción con ellas (pide el nombre); «Guardar en lista…» abre el selector de listas.
  «Portada e info» se activa cuando los resultados corresponden a un único álbum. *(UI sin ejecutar.)*

## [0.12.6] - 2026-11-05
### Corregido
- **Duplicados con nombres distintos no se encontraban**: se exigía el mismo nombre de archivo (además de artista, título,
  duración y tamaño). Ahora un duplicado es un archivo **idéntico byte a byte** (mismo tamaño y SHA-256) con cualquier
  nombre, carpeta o tags: «Canción.mp3» y «Canción (1).mp3», o una copia sin los tags corregidos. Solo se lee el contenido de
  los archivos que comparten tamaño. Es la misma prueba que ya repite el borrado, así que todo lo listado se puede eliminar con
  seguridad. Las canciones parecidas pero no idénticas (otro bitrate, otro formato) **no** se listan.
  *(Lógica probada aquí con un arnés; pytest y la UI sin ejecutar.)*

## [0.12.5] - 2026-11-05
### Cambiado
- **Icono de «Letra»**: ahora es «ABC» con dos líneas de letra debajo (antes, cuatro rayas).
### Corregido / diagnóstico
- Editar tags, arrastre por detrás (aparecía la etiqueta flotante con el título): el aviso de «editor abierto» se aplica también
  con un `Binding` en `Main.qml` (`tagEditor.visible || tagEditor.opened`), la etiqueta flotante no se muestra con el bloqueo
  activo y `DragState.begin` escribe en la consola `[arrastre] begin bloqueado=… pista=…`. Si la etiqueta sigue apareciendo,
  ese mensaje dirá si el bloqueo estaba activo. *(Sin ejecutar.)*

## [0.12.4] - 2026-11-05
### Corregido
- **Duplicados: «Unable to assign [undefined] to bool»** (`DuplicatesDialog.qml:197`): `visible` recibía `undefined` cuando el
  resultado aún no tenía `skipped`.
- **Menú de clic derecho con un espacio vacío al final** (p. ej. al eliminar un duplicado): las opciones «Eliminar archivo»
  ocupaban espacio según el momento en que se calculaba el alto. Ahora su alto es 0 si no aplican y el menú fuerza el cálculo
  de su lista (`forceLayout`) antes de mostrarse. *(Causa deducida; sin ejecutar.)*
- **Editar tags: aún se arrastraban las canciones de detrás.** Además del bloqueo de 0.12.3, ahora toda la columna principal
  se deshabilita (`enabled: !DragState.inputBlocked`) mientras el editor está abierto, y `DragState.begin` no inicia arrastres
  bloqueados. Efecto visible: los botones de detrás se ven atenuados bajo el velo. *(Sin ejecutar.)*

## [0.12.3] - 2026-11-05
### Corregido
- **Editar tags: los clics y la selección de texto en los campos afectaban a las canciones de detrás** (doble clic = reproducir,
  arrastre = arrastrar la canción). Mientras el editor está abierto, las filas de detrás ignoran clics, doble clics, hover y
  arrastres (`DragState.inputBlocked`), y el fondo del panel se traga los clics que no recibe ningún campo.
  *(Causa probable: el doble clic/arrastre de la selección de texto llegaba a `MouseArea`/`DragHandler` de las filas; no
  reproducido. QML sin ejecutar. Otros diálogos no se tocaron: basta la misma línea `onVisibleChanged` si presentan lo mismo.)*

## [0.12.2] - 2026-11-05
### Cambiado
- **«Aleatorio» en álbumes y listas ya no reproduce ni detiene nada**: solo reordena la lista de reproducción de la derecha
  (la canción que suena queda de primera) o, al quitarlo, la devuelve a su orden original. Lo que ya sonó no vuelve a
  aparecer. Lo añadido con «Reproducir a continuación» y aún sin sonar se queda justo detrás de la actual en ambos casos.
- «Reproducir» con Aleatorio activo empieza por una canción al azar. El botón «Aleatorio» se resalta mientras está activo
  (antes solo si esa lista sonaba). El panel de la derecha se actualiza al instante al activar/desactivar Aleatorio desde
  cualquier botón (páginas, barra de reproducción, mini reproductor).
*(Lógica de la cola probada aquí; la UI Qt, sin ejecutar.)*

## [0.12.1] - 2026-11-05
### Corregido
- **«Por revisar» seguía acumulando canciones con los tags ya corregidos.** Causa: para una pista sin tags de título/artista el
  editor muestra los valores deducidos del nombre del archivo, pero solo escribía los campos que el usuario cambiaba; si no
  tocaba el título o el artista, el archivo seguía sin ellos y la pista nunca salía de la lista. Ahora, al guardar una pista
  deducida, se escriben también los datos deducidos (título, artista, álbum, año, nº de pista) y la vista previa lo indica.
  *(Causa deducida leyendo el código; sin ejecutar en la Mac.)*

## [0.12.0] - 2026-10-31
Versión que cierra la tanda de «Por revisar» y doble clic (reúne la 0.11.0.1 y lo siguiente):
### Añadido
- **Eliminar archivos desde «Por revisar»**, siempre a la **papelera del sistema** (nunca borrado definitivo) y con
  confirmación:
  - **De uno en uno**: menú ⋮ ▸ *Eliminar archivo (a la papelera)…* (solo en Por revisar; desactivado con varias canciones
    seleccionadas). Sirve para archivos corruptos u otros.
  - **Duplicados por lotes**: *Buscar duplicados…* agrupa los archivos que coinciden en **artista, título, duración, nombre de
    archivo y tamaño**; en cada grupo se conserva una copia (por defecto la de mejores tags, con portada, mayor bitrate y la
    más antigua; se puede cambiar) y las demás van a la papelera tras un paso de confirmación. Antes de mover cada copia se
    **verifica su contenido (SHA-256)** contra la que se conserva; si difiere o la conservada no existe, no se toca.
- «Por revisar» incluye como **posible archivo dañado** las pistas sin duración.
- Lo que se elimina se quita también de la lista de reproducción (y se detiene si suena).
### Cambiado (0.11.0.1)
- Por revisar solo lista pistas sin artista o con artista/título deducidos del nombre; el doble clic conserva la lista e
  inserta la canción de primera (también con Aleatorio); menú con *Reproducir ahora (conserva la lista)* y *Vaciar y reproducir*.

## [0.11.0.1] - 2026-10-31
### Cambiado
- **Por revisar**: las canciones que ya tienen en sus tags el artista y el título salen de la lista aunque aún no tengan
  álbum ni portada. Solo quedan las que no tienen artista o cuyo artista/título se dedujo del nombre del archivo.
- **Doble clic en una canción** (lista, búsqueda, álbum, artista, Inicio): se conserva la lista de reproducción y esa canción
  se inserta de primera (también con *Aleatorio*); la que sonaba sale de la lista. Sin lista, empieza una solo con esa canción.
  Se eliminó la ventana de pregunta «vaciar o conservar».
- **Menú ⋮ de las canciones**: *Reproducir ahora (conserva la lista)* y *Vaciar y reproducir* (la lista queda solo con esas canciones).

## [0.11.0] - 2026-10-30
Versión que cierra la tanda posterior a la 0.10.0 (reúne la 0.10.0.1 y lo siguiente):
### Añadido
- **Listas y álbumes**: botón *Aleatorio* (activa el modo aleatorio y empieza por una canción al azar; si la lista ya suena,
  lo alterna) y el botón *Reproducir* pasa a **Detener** mientras suena esa lista (pausa y vuelve al inicio, sin tocar la
  lista de reproducción). Cada reproducción recuerda su origen (`player.sourceKey`: `album:<id>` / `playlist:<id>`).
- **Mini reproductor**: botones *Aleatorio* y *Silencio* (0.10.0.1).
### Cambiado
- **Doble clic en una canción** (álbum, búsqueda, artista, Inicio, Por revisar): a la lista de reproducción solo entra esa
  canción (si ya hay una lista, se pregunta si se vacía o se conserva, como antes).
- **Clic en una canción de una lista guardada**: la lista de reproducción queda con esa canción al principio y las anteriores
  desaparecen; con *Aleatorio* activo se conserva la lista completa, en orden aleatorio y empezando por esa canción.
### Corregido
- **Historial de navegación con estado**: Álbumes recuerda la década (y la posición), Artistas la posición y las páginas de
  los artistas visitados su estado (0.10.0.1).

## [0.10.0.1] - 2026-10-30
### Añadido
- **Mini reproductor**: botón *Aleatorio* (resaltado cuando está activo) y botón de **silencio**; la ventana mini pasa a 264 × 328.
### Corregido
- **Historial de navegación con estado**: al volver atrás/adelante, *Álbumes* recuerda la década que se estaba revisando
  (y la posición), *Artistas* la posición de la lista y las páginas de los artistas visitados su estado (canciones
  destacadas desplegadas y posición).

## [0.10.0] - 2026-10-29
Versión que cierra la tanda de ajustes pedida tras la 0.9.6; reúne los cambios de la 0.9.7 a la 0.9.12:
- Silencio total desde el icono de volumen, con tooltip (0.9.7) y «Agregar al final de la lista» (0.9.7).
- La lista de reproducción solo guarda lo que falta por sonar: lo que termina o se salta sale de ella (0.9.8).
- «Reproducir a continuación» se distingue con bandas de acento a ambos lados (0.9.9).
- Columnas responsivas en todas las listas: pista · nombre/artista · álbum · año · reproducciones (0.9.10).
- Mini reproductor: ventana compacta, siempre visible, con portada y botones (0.9.11).
- Formato estándar de servidores alternativos (descriptor v1) con importación (0.9.12).

## [0.9.12] - 2026-10-29
### Añadido
- **Formato estándar para servidores alternativos** (descriptor v1, `*.sonoteca-server.json`): un JSON versionado que
  declara un servidor de letras (protocolo `lrclib`) y/o de portadas e información (`musicbrainz-ws2`, `coverartarchive`,
  `mediawiki-rest`) y, opcionalmente, su `rate_limit`. Se importa con *Servidores de letras y portadas… ▸ Importar
  descriptor…* o `sonoteca server-import archivo.json`; valida con mensajes claros, agrega (o actualiza por `id`) y **nunca
  activa solo**. Documentación y esquema: `docs/SERVIDORES.md`, `docs/sonoteca-server.schema.json`, ejemplo en
  `docs/ejemplos/`.
- El limitador de tasa respeta el `min_interval_ms` declarado para los servidores alternativos activos.

## [0.9.11] - 2026-10-29
### Añadido
- **Mini reproductor**: un icono en la esquina derecha de la barra de reproducción (o Ver ▸ *Mini reproductor*,
  Ctrl+Shift+M) encoge la ventana principal a una ventana pequeña (240 × 304), siempre visible encima de las demás, con la
  **portada del álbum** (o la del artista si el álbum no tiene; un marcador si no hay ninguna) y los botones anterior,
  reproducir/pausar y siguiente. El título y el artista salen como tooltip de la portada. El icono de la esquina de la
  portada devuelve la ventana completa con su tamaño, posición y estado anteriores. Las teclas multimedia y los atajos
  siguen funcionando.

## [0.9.10] - 2026-10-29
### Cambiado
- **Columnas responsivas en todas las listas** (álbum, artista, inicio, búsqueda, listas guardadas y Reproduciendo): con la
  lista ancha (≥ 860 px) cada canción muestra *pista · nombre con el artista debajo · álbum · año · reproducciones*; al
  estrecharse (≥ 560 px) solo *pista · nombre/artista · álbum*; al mínimo, *pista · nombre/artista*. Se decide por el ancho
  de la propia lista, no de la ventana (el panel derecho ya reduce el centro). La duración y el menú ⋮ se mantienen siempre.
- El año de la canción usa el del álbum cuando la canción no lo tiene. Todas las filas comparten los umbrales y las
  anchuras de columna definidos en `Theme.qml`.

## [0.9.9] - 2026-10-28
### Añadido
- **«Reproducir a continuación» se distingue en la lista**: las canciones añadidas así llevan bandas de acento a ambos
  lados y un fondo tenue, distintas del resto de la lista y de la que suena. Lo último que se añade suena antes que lo
  añadido anteriormente, y entra en el mismo recuadro. La marca desaparece sola cuando la canción empieza a sonar
  (también al saltar a ella con doble clic). «Agregar al final de la lista» no marca.

## [0.9.8.1] - 2026-10-28
### Documentación
- `CONTEXT_COMPACT.md` reescrito y compactado (estado actual, trampas técnicas y pendientes ordenados).

## [0.9.8] - 2026-10-28
### Cambiado
- **La lista de reproducción solo guarda lo que falta por sonar**: cada canción que termina, y la que sonaba cuando se
  salta a otra (doble clic en la lista, en un álbum con «conservar la lista», siguiente…), sale de la lista. Al terminar
  la última, la lista queda vacía y la canción sigue visible en el reproductor. «Anterior» recupera lo último que sonó.
  Con repetir-todo las canciones pasan al final en lugar de salir (si no, no habría nada que repetir); con repetir-una no
  sale ninguna. Con aleatorio funciona igual.

## [0.9.7] - 2026-10-28
### Cambiado
- El icono de volumen es un botón con tooltip: activa y desactiva el **silencio total** (el volumen elegido se conserva; el
  deslizador muestra 0 mientras tanto y mover el volumen quita el silencio).
- La opción del menú ⋮ «Agregar a la lista actual» ahora dice «Agregar al final de la lista».

## [0.9.6] - 2026-10-28
### Cambiado
- **Panel derecho siempre presente**: muestra la lista *Reproduciendo*. *Letra* la reemplaza por la letra de la canción
  que suena y, al quitar la letra, vuelve la lista. El icono *Reproduciendo* (Ctrl+4) devuelve la lista desde la letra y,
  con la lista a la vista, pliega/despliega el panel. «Reproduciendo» deja de ser una página del centro: el centro queda
  libre para álbumes, artistas y búsquedas.
- La lista del panel tiene un modo compacto (título y botones más cortos, filas más estrechas; las acciones aparecen sobre
  la duración al pasar el ratón). «Ver letra» de una canción concreta sigue abriendo la letra en el centro.

## [0.9.5] - 2026-10-27
### Corregido
- **Teclas multimedia** (reproducir/pausa, siguiente, anterior) no se reconocían: la aplicación no tenía ningún manejador y
  macOS no las envía como eventos de teclado. Ahora un filtro de eventos las reconoce con la ventana en primer plano
  (todos los sistemas) y, en macOS, Sonoteca se registra en `MPRemoteCommandCenter`/`MPNowPlayingInfoCenter` para recibirlas
  también en segundo plano. Nueva dependencia solo en macOS: `pyobjc-framework-MediaPlayer`. `SONOTECA_DEBUG_MEDIA=1`
  muestra lo que se recibe. Pendiente: teclas globales en Windows (SMTC) y Linux (MPRIS).

## [0.9.4] - 2026-10-27
### Cambiado
- **Menú izquierdo con iconos**: la barra lateral pasa de 230 a 72 px. Cada sección (Inicio, Álbumes, Artistas, Listas,
  Reproduciendo, Letra, Por revisar) es un icono y su nombre aparece como *tooltip*; los contadores (listas, canciones en
  cola, pendientes de revisar) son insignias en la esquina del icono. Arriba va el logo (con las estadísticas de la
  biblioteca en su tooltip) y abajo el estado de la conexión (clic = alternar modo en línea).
- Las listas desplegables de la barra muestran su miniatura (el nombre y las canciones, en el tooltip) y siguen aceptando
  canciones arrastradas.
- Los tooltips de toda la aplicación usan el estilo del tema.

## [0.9.3.1] - 2026-10-27
### Corregido
- La app no arrancaba con el tema nuevo (`Theme.qml: Cannot assign a value to a signal`): el token `onAccent` se
  interpretaba como manejador de señal. Se renombró a `textOnAccent` y una prueba impide nombres `on` + Mayúscula.

## [0.9.3] - 2026-10-27
### Añadido
- **Tema «Neón»** basado en la paleta del logo: fondo azul casi negro, acento cian `#00d0fc` y degradado cian → violeta en el
  botón de reproducir y en los deslizadores. Todos los colores están en `Theme.qml` como tokens (documentados en
  `docs/TEMA.md`); se eliminaron los ~40 colores fijos repartidos por las pantallas y una prueba impide que vuelvan.
### Cambiado
- Los botones principales y las fichas activas usan el acento cian; las portadas sin imagen toman tonos cian–violeta.

## [0.9.2.3] - 2026-10-27
### Cambiado
- `build_mac.sh` muestra los pasos `[1/7]…[7/7]`, guarda un `build.log`, indica en qué paso falla y al final imprime la
  ruta de `dist/Sonoteca.app` y del zip. Se corrigió un fallo latente: con `pipefail`, el listado de «carpetas más pesadas»
  podía abortar el script antes de crear el zip.
- Se silencia el aviso informativo `qt.multimedia.ffmpeg: Using Qt multimedia with FFmpeg…` (los errores se siguen mostrando).

## [0.9.2.2] - 2026-10-27
### Añadido
- `packaging/dev_setup.sh`: recrea el entorno de desarrollo e instala el proyecto en modo editable con una comprobación
  final (`VENV_DIR=venv` para una carpeta sin punto). Soluciona `ModuleNotFoundError: No module named 'sonoteca'`.
### Cambiado
- `.gitignore` y el manual de compilación excluyen también `venv/`, `build/` y `dist/`.

## [0.9.2.1] - 2026-10-27
### Corregido
- Al cerrar la ventana aparecían errores `Cannot call method 'stats' of null` / `Cannot read property 'revision' of null`:
  los controladores se destruían antes que la interfaz QML. Ahora el cierre es ordenado (`app.py`).
- `build_mac.sh`: fallaba con `No such file or directory: .venv-build/bin/python3.12` si existía un `.venv-build`
  antiguo o copiado de otra máquina. Ahora se borra y recrea siempre, elige un Python 3.12/3.13/3.11 disponible y se
  relanza con bash si se ejecutó con `sh`. Igual en `build_win.ps1`.

## [0.9.2] - 2026-10-26
### Añadido
- **Icono de la aplicación**: `assets/icons/` (logo original, PNG, `.ico` para Windows y `.icns` para macOS) generado con
  `packaging/make_icons.py` (fondo transparente, sin halo). El spec de PyInstaller lo incrusta en el `.exe` y en el `.app`;
  la ventana usa `src/sonoteca/ui/icon.png`; el paquete de Linux incluye `sonoteca.png` y una plantilla `sonoteca.desktop`.

## [0.9.1.1] - 2026-10-26
### Documentación
- `docs/COMPILAR.md`: manual para generar el binario en macOS, Windows y Linux (con Docker o sin él) desde una carpeta
  copiada a otra máquina: qué copiar, requisitos, comandos, verificación, solución de problemas y CI.

## [0.9.1] - 2026-10-24
### Añadido
- **Servidores alternativos** (Archivo ▸ *Servidores de letras y portadas…*): se pueden agregar servidores de letras
  (compatibles con la API de LRCLIB) y de portadas/información (compatibles con MusicBrainz, Cover Art Archive y/o
  Wikipedia) y usarlos **en lugar del servicio predeterminado**. Cada dirección se valida (http/https, sin usuario ni
  contraseña), hay botón *Probar* y se puede volver al predeterminado en cualquier momento. La fuente de las letras
  descargadas muestra el nombre del servidor.
- **Empezar desde cero** (Archivo ▸ *Empezar desde cero…* y `sonoteca reset --yes`): vacía la biblioteca (base de
  datos, portadas y fotos descargadas, caché de miniaturas) al volver a abrir la app. Guarda antes una copia en
  `backups/` (se puede desactivar) y conserva los ajustes y claves. No toca los archivos de música.
- El menú ⋮ de una canción tiene **Ir al artista** e **Ir al álbum** (si existen; con una sola canción seleccionada).
### Cambiado
- Se quitaron los botones de flecha arriba/abajo de las listas y de «Reproduciendo»: se reordena arrastrando.

## [0.9.0.1] - 2026-10-24
### Corregido
- `packaging/sonoteca.spec`: la poda de Qt maneja listas y TOC de PyInstaller de forma explícita.
### Documentación
- Guía de actualización desde `musicapp`: reinstalar en modo editable (`pip uninstall musicapp` y `pip install -e ".[ui,dev]"`)
  para que exista el comando `sonoteca`; alternativa sin instalar: `python -m sonoteca`.

## [0.9.0] - 2026-10-24
### Cambiado
- **Renombrado completo a Sonoteca**: paquete `sonoteca`, comando `sonoteca` (y `sonoteca-gui`), carpetas de datos y
  caché `sonoteca`, variables `SONOTECA_*` (las `MUSICAPP_*` se siguen aceptando).
- Al primer arranque se **migran los datos** de la instalación anterior (`musicapp`): se mueven a las carpetas
  nuevas la base de datos, portadas, fotos de artistas, copias de respaldo y ajustes; se reescriben las rutas de
  portadas guardadas en la base y se pasa la clave de DeepL del llavero. Nunca sobrescribe una biblioteca nueva.
- El paquete ejecutable arranca siempre con una **biblioteca vacía** en la carpeta de datos del usuario; el script
  `packaging/check_bundle.py` comprueba que no lleve bases de datos, ajustes, letras ni portadas.
### Añadido
- **Descarga automática de portadas y fotos** después de escanear: solo música bien identificada (tags reales) y solo
  lo que falta; coincidencias dudosas se dejan para elegir a mano. Muestra cuánto puede tardar (aviso destacado si
  son más de 5 minutos), se puede cancelar y ocultar, y no repite lo ya intentado durante 30 días.
  Archivo ▸ *Descargar portadas e información…* y `sonoteca harvest`. No modifica los archivos de música. Esquema **v8**.
- **Exportar / importar la biblioteca** (`.sonoteca`): base de datos, listas, letras, contadores y portadas/fotos
  descargadas; sin ajustes ni claves. Al importar se confirma, se guarda una copia de la biblioteca actual y se puede
  indicar la nueva carpeta de música. Archivo ▸ *Exportar/Importar biblioteca…*, `sonoteca export` y `sonoteca import`.

## [0.8.9] - 2026-10-24
### Añadido
- `CHANGELOG.md`.
- `packaging/build_linux_docker.sh`: binario de Linux (x86_64 o arm64) construido dentro de Docker.
- Prueba de humo del empaquetado (`MUSICAPP_SELFTEST=1`) en los scripts de compilación y en el CI.
### Cambiado
- Nombre visible de la aplicación: **Sonoteca** (título de ventana y `Sonoteca.app`). El paquete, el comando
  `musicapp` y las carpetas de datos conservan el nombre interno `musicapp`.
- Empaquetado más pequeño: el spec de PyInstaller poda los módulos QML y bibliotecas de Qt que la app no usa
  (WebEngine, 3D, Charts, estilos de Controls distintos de Basic, traducciones de Qt…). Lista en `build/pruned.txt`;
  `MUSICAPP_NO_PRUNE=1` lo desactiva.
- Licencia MIT a nombre de Pablo Pulido.

## [0.8.8] - 2026-10-24
### Añadido
- Botón **Cambiar imagen…** en la ficha del artista: cambia solo la foto (JPG/PNG, hasta 5 MB), sin internet y sin
  tocar la descripción; funciona aunque el artista no tenga descripción.
- Licencia MIT y README de la versión alfa; scripts `packaging/build_mac.sh` y `build_win.ps1`.

## [0.8.7] - 2026-10-24
### Cambiado
- **Vaciar la lista** de reproducción ya no detiene la pista que suena: queda como única de la lista.
- La salida de audio (icono de caja acústica, audífonos o pantalla) va aparte del volumen.
### Añadido
- La barra de reproducción muestra enlaces al **artista** y al **álbum** de la pista que suena (solo si existen),
  disponibles desde cualquier página.

## [0.8.6.1] - 2026-10-24
### Corregido
- La interfaz no cargaba: `IconButton.qml` usaba `ToolTip` sin importar `QtQuick.Controls`.

## [0.8.6] - 2026-10-24
### Añadido
- Botón **Ir al artista** en la página del álbum.
- **Por revisar**: *Re-escanear tags* (relee los archivos de la lista sin red), *Vaciar lista* (oculta sin tocar
  archivos ni tags; persiste tras escanear) y *Restaurar descartadas*. Esquema de base de datos **v7**.
- **Letra**: búsqueda automática con internet activo al abrir el panel o cambiar de canción, y botón
  *Agregar/Editar texto* para escribir o pegar la letra (con marcas `[mm:ss]` queda sincronizada; fuente «Manual»,
  nunca se reemplaza sola).
- Icono de la salida de audio activa (altavoz, audífonos o pantalla) con tooltip del dispositivo.
- Fase 7 iniciada: versión dinámica en `pyproject.toml`, spec de PyInstaller, `.gitlab-ci.yml`
  (lint, higiene del repositorio, pruebas y paquetes por sistema operativo).

## [0.8.5] - 2026-10-24
### Añadido
- Página de lista con cabecera como la de un álbum (portada o collage, «LISTA», nombre y descripción:
  «Con A, B y C» + número de canciones y duración).
- Al reproducir una canción suelta con una lista en marcha, un diálogo pregunta si se vacía la lista o se conserva
  (la canción suena ya y la lista continúa después).
- **Letra** en panel lateral derecho mientras suena una canción, para dejar libre el centro.

## [0.8.4]
### Añadido
- Canciones destacadas por artista: máximo 5 (si hay más, 4 + «Mostrar más»).
- Una reproducción cuenta tras 3 s de sonar, desde cualquier origen.
- Collage de portada en las listas (2-4 álbumes).
- «¿Artista equivocado?»: elegir otro artículo de Wikipedia o escribir descripción e imagen propias.
- Selección de la salida de audio (se recuerda y sigue la predeterminada al conectar audífonos).
- Ventana **Buscar música** (se abre sola con la biblioteca vacía; Ctrl+Shift+O).

## [0.8.3]
### Añadido
- Historial adelante/atrás (Alt+←/→, Ctrl+[ ]), canciones destacadas por artista, miniaturas en las listas y
  página **Inicio** (la app arranca ahí).

## [0.8.2]
### Añadido
- Listas desplegables en la barra lateral; arrastrar canciones a una lista y reordenarlas arrastrando; botón ⋮
  en las filas.
### Corregido
- Se perdía `__version__` por un archivo vaciado al escribirlo.

## [0.8.1]
### Añadido
- «Reproduciendo» (cola) con su menú y página; contador de reproducciones (esquema v6); el distintivo «En línea»
  alterna el modo; limpieza automática de álbumes y artistas vacíos.

## [0.8.0] — Fase 6
### Añadido
- Letras sincronizadas desde LRCLIB (línea resaltada, clic = ir a ese punto), traducción con DeepL alineada
  por línea, caché en la base y vistas original / traducción / ambas.
- El editor de tags muestra la portada actual y la nueva.

## [0.1 – 0.7] — Fases 1 a 5
Resumen por fase (no se registró el detalle por versión):
- **Fase 1**: núcleo y CLI: escaneo incremental de mp3/m4a/mp4 en SQLite, búsqueda y estadísticas.
- **Fase 2**: interfaz QML de navegación por álbum, artista y década.
- **Fase 3**: reproducción de audio y video.
- **Fase 4**: editor de tags con escritura sobre copia temporal y verificación, y respaldo restaurable.
- **Fase 5**: portadas e información en línea opcionales (MusicBrainz, Cover Art Archive, Wikipedia); la app
  funciona sin conexión por defecto.
