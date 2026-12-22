# PulsarRM+ 0.9.6

Base: 0.9.5. No se reinicia nada ni se sustituye la arquitectura de reproducción, temas o biblioteca.

## Causas encontradas
- **Carpetas:** `loadLibrary` consultaba siempre todo MediaStore; no había caché (cada arranque releía cada archivo); «Borrar biblioteca» ocultaba por ID también las canciones de la carpeta, y al volver a elegirla seguían ocultas.
- **Letras («Ho l a»):** la pantalla insertaba un espacio entre cada fragmento sincronizado (también sílabas y letras).
- **Desplazamiento:** `captureAllTouches()` (cola, letras, ecualizador, reproductor) consumía los movimientos antes de superar el umbral de arrastre.
- **Segundo plano:** la cola no se guardaba si Android cerraba el proceso; el segundo deck del fundido no respetaba las interrupciones de audio.

## Cambios
1. **Reproducción:** cola, pista, posición, aleatorio y repetición se guardan y se recuperan en pausa; el fundido se cancela ante interrupciones; menos despertares en pausa; acceso a los ajustes de batería. El foco de audio y la atenuación siguen a cargo de ExoPlayer.
2. **Estéreo:** ancho máximo ×4,4 (antes ×3,4), más refuerzo de lo ya lateral y topes más altos. El centro no cambia.
3. **Canciones cortas:** «Ocultar canciones de menos de 1 minuto» (Ajustes › Biblioteca musical). Las de duración desconocida no se ocultan. No borra archivos.
4. **Biblioteca:** caché persistente, escaneo incremental (tamaño y fecha), solo las carpetas elegidas, sin duplicados, aviso si se pierde el permiso y nunca se borra lo conocido por un fallo. «Usar solo las carpetas elegidas» es un interruptor.
5. **Letras:** se respetan los espacios del archivo; pruebas de regresión.
6. **Desplazamiento:** el interceptor ya no consume eventos; la cola no se recalcula cada medio segundo.
7. **Temas:** degradado y efecto propio por tema (cosmos, ondas, sol, hojas, pétalos, haces rojos, chispas), vistas previas y modo «Portada»; en el reproductor grande, pulsos con los graves de la salida (`BeatSink`, sin micrófono ni permisos nuevos). Los efectos se detienen sin animaciones completas o sin efectos visuales.
- Textos «Light», «Dark» y «Top Picks for You» pasados al español.

## Verificación
- **Hecho:** 30 pruebas (audio, letras, lógica de biblioteca, detector de graves, contraste de degradados) con kotlinc 2.0.21 y un sustituto mínimo de JUnit; batería de audio (`tools/space-eval/salida_battery.txt`): sin recortes, suma mono intacta, estable.
- **No hecho:** compilar el proyecto Android (sin Android SDK ni Maven de Google aquí). Compose, el servicio, la biblioteca y `BeatSink` no se han compilado ni ejecutado.

## Pendiente de probar en un teléfono
Segundo plano con juegos y llamadas; recuperación de la cola; elegir carpeta, cerrar y abrir; permiso revocado; desplazamiento con cientos de canciones y pantalla pequeña; aspecto, fluidez y batería de los temas; sincronía de los pulsos (también por Bluetooth); cómo suena el estéreo.

## Limitaciones
- Favoritos y contadores van ligados al ID: al pasar de «toda la música» a carpetas, los de MediaStore no se trasladan (vuelven si se desactiva el interruptor).
- La primera apertura tras actualizar relee una vez las carpetas.
- El estéreo más intenso sube la sonoridad (≈ +0,7…1,3 dB al 50 %, hasta +1,8 dB al 100 %) y reduce la correlación L/R (mínimo medido 0,19). Si resulta excesivo, bajar el control.
- Si un juego pide el audio en exclusiva, la música se pausa: es el comportamiento correcto de Android.
