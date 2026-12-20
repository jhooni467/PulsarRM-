# Pulsar RM Native — Expansión Speaker, mejoras de expansión estéreo, textos y reproducción continua

Base: 0.9.3 con la corrección de `matchParentSize` (f38b897). Sin cambios de arquitectura ni de diseño.

**Estado de verificación: ver la sección «Qué NO está verificado».** Esta entrega no se ha compilado ni ejecutado en Android.

## Archivos
Nuevos
- `app/src/main/java/com/pulsarrm/nativeplayer/PhoneSpeakerProcessor.kt` — Expansión Speaker.
- `app/src/main/java/com/pulsarrm/nativeplayer/AudioRouteMonitor.kt` — detección de la salida que suena.
- `app/src/test/java/com/pulsarrm/nativeplayer/PhoneSpeakerProcessorTest.kt`, `NativeAudioProcessorMixTest.kt` — pruebas JUnit.
- `tools/audio-eval/` — referencia en C y batería sintética (34 comprobaciones), `LEEME.txt`.

Modificados
- `NativeAudioProcessing.kt` — ajustes de Speaker; mezclador único para los dos efectos; guardas contra NaN/Inf; se elimina la rodilla `tanh`.
- `StereoExpander.kt` — solo comentario.
- `PlaybackService.kt` — crossfade en fases, traspaso sin hueco, errores del segundo deck, cola aleatoria, monitor de salida.
- `PlayerViewModel.kt` — ajustes de Speaker; «Reproducir a continuación» / «Añadir a la cola» respetando el orden aleatorio.
- `ui/SettingsScreen.kt` (Audio nuevo; textos), `ui/EqualizerScreen.kt`, `ui/ExperiencesSettings.kt`, `ui/PlayerBackground.kt`, `ui/TrackEditorDialog.kt`, `MotionMediaStore.kt`, `MusicRepository.kt` (solo textos visibles).
- `app/build.gradle.kts` — `junit` para pruebas y `unitTests.isReturnDefaultValues`.
- `AndroidManifest.xml` — revisado; no necesitó cambios (servicio `mediaPlayback`, permisos de primer plano, notificaciones y WAKE_LOCK ya correctos).

## Expansión Speaker
Actúa solo sobre el centro de la mezcla M=(L+R)/2 y aplica lo mismo a L y R: lo que se procesa es lo que oye un altavoz mono. No usa IA ni separa fuentes.
1. Graves: recorta suavemente <90 Hz (hasta −3 dB) y genera 2.º/3.er armónico del bajo de 45–120 Hz (≈ −19 dBc con intensidad 60 %), de modo que el bajo se percibe aunque el altavoz no lo reproduzca. La fundamental sigue ahí.
2. Equilibrio tonal adaptativo y lento (0,7 s): sube la presencia (1,5–3,5 kHz, hasta +3,5 dB) si queda muy por debajo del cuerpo; baja 5–9 kHz (hasta −2,6 dB) y no sube presencia si ya suena áspero.
3. Cola/ambiente (700 Hz–7 kHz): realza las colas que ya están en la grabación (sin retardos ni reverberación añadidos).
4. Dinámica muy ligera (1:1–1:1,4) e igualación de sonoridad por encima de 150 Hz (±3 dB, lenta) para que activarla no baje ni suba el volumen (+0,3 dB·intensidad).
5. Activación y desactivación graduales (~150 ms); persistencia; valor por defecto 60 %; apagada por defecto.
Salida: Automático (solo altavoz integrado) o Siempre (manual).
Detección: Android 13+ consulta los dispositivos que el sistema usaría para reproducir música ahora mismo (`getAudioDevicesForAttributes`); en Android 7–12 no existe consulta pública equivalente y se deduce de lo conectado (cualquier salida externa ⇒ no es el altavoz). Si no se puede decidir, el modo automático no aplica el efecto y la pantalla ofrece «Siempre».

## Expansión estéreo — cambios reales
- Ya no se deforma la señal original cerca de 0 dBFS: antes una rodilla `tanh` actuaba sobre cualquier muestra >0,95 (también cuando el efecto no añadía nada); ahora se reduce solo lo añadido. Medido en una grabación mono a 0,999 de escala: la suma L+R cambiaba hasta 0,0149 con la rodilla anterior y ahora cambia 0,0000.
- Una única descomposición M/S y una única reconstrucción para los dos efectos: se evita duplicar trabajo y no se pisan (verificado: centro = el de Speaker solo, lados = los de la expansión sola).
- Entradas NaN/Inf ya no envenenan el estado del expansor (antes habrían dejado silencio o NaN hasta el siguiente flush).
- Revisión de volumen: no se encontró pérdida al activar (el expansor solo suma energía; el banco existente no mostró bajadas).
- Los dos decks usan el mismo código y los mismos ajustes (una instancia de expansor y de procesador de altavoz por deck).
- No se tocó el algoritmo multibanda ni se añadió detector vocal.

## Reproducción continua y segundo plano
Ya funcionaba: `MediaSessionService` en primer plano (`mediaPlayback`), `onTaskRemoved` que no detiene si suena, foco de audio y `BECOMING_NOISY` en el deck principal, precarga de 5 s para continuidad, recuperación de errores del deck principal.
Corregido:
- Crossfade: el segundo deck deja lista la pista siguiente (pausada) 6 s antes; el volumen se calcula con lo que queda de la pista (termina justo con ella; antes dependía de un reloj y de la carga en el último instante). Si el usuario retrocede, se cancela el fundido.
- Traspaso: antes el deck principal hacía `seekTo` mientras el segundo deck se pausaba ⇒ hueco audible. Ahora el segundo deck sigue sonando hasta que el principal está listo y se mezclan ~100 ms.
- Sin bucle de reintentos si el segundo deck falla; el segundo deck tiene un listener de errores.
- Búsquedas del usuario durante el traspaso lo abandonan en lugar de dejar dos pistas sonando.
- Orden aleatorio: «Reproducir a continuación» y «Añadir a la cola» colocan la pista en el orden real de reproducción (antes Media3 la ponía en un sitio al azar).
- El procesamiento (incluida Expansión Speaker) funciona en segundo plano (vive en el servicio) y en ambos decks.
- Se refresca la salida de audio al empezar a reproducir.

## Textos
Reescritos con lenguaje llano (Ajustes: Audio, Reproducción, Rendimiento, Apariencia, Reproductor, Biblioteca, Acerca de; Ecualizador; Experiencias; fondo del reproductor; editor de pista). Se eliminan PCM, Mid/Side, «decks», decibelios, Media3, MediaStore/SAF, dBFS. Se conservan las advertencias de permisos, archivos, privacidad («no sube nada») y acciones irreversibles. Comentarios y documentación del código intactos. Se mantiene el valor en dB de cada banda del ecualizador (es el propio control).

## Qué NO está verificado
- **No se ha ejecutado `gradle assembleDebug` ni las pruebas JUnit**: el entorno de trabajo no tiene Gradle/Kotlin ni red. El Kotlin se ha revisado a mano y se ha contrastado con transcripciones (diferencia 0,0 frente a la referencia en C), pero puede haber errores de compilación. Puntos a mirar primero: `AudioManager.getAudioDevicesForAttributes` (API 33), `ExoPlayer.setShuffleOrder` / `DefaultShuffleOrder`, `AudioProcessor.flush()` en las pruebas.
- **La calidad sonora no está validada**: solo señales sintéticas. En ellas el efecto de Speaker en medios/agudos es deliberadamente pequeño (±0,2–0,6 dB por banda con 60 %; la diferencia respecto a la señal original queda 17–25 dB por debajo en 400 Hz–10 kHz); los cambios más claros son los graves (armónicos) y la cola. Si resulta demasiado sutil o demasiado marcado en un teléfono real, la intensidad por defecto y los topes (3,5 dB, 2,6 dB, +5 dB de cola) están en `PhoneSpeakerProcessor.kt`.
- El crossfade/traspaso no se ha probado en un dispositivo. El traspaso coloca el deck principal con una estimación del tiempo de búsqueda (150 ms al principio, se aprende); un desajuste de decenas de ms durante los ~100 ms de mezcla puede notarse como un ligero doble ataque.

## Limitaciones conocidas
- Un altavoz mono no puede crear sonido 3D ni envolvente real; la Expansión Speaker solo mejora cuerpo, claridad y sensación de espacio de forma moderada.
- Sin separación de fuentes no se puede subir las voces ni bajar los instrumentos de forma independiente; por eso no hay detector vocal.
- La suma de filtros del expansor estéreo tiene un rizado de ≈ ±1 dB entre bandas (medido): no se ha corregido porque exige rediseñar las bandas (cruces complementarios) y reevaluar con música real.
- Entre canciones con distinta frecuencia de muestreo o formato, Android reinicia la salida y puede haber un corte breve; evitarlo exigiría remuestrear todo (coste de calidad y batería), que no se hizo.
- Mientras suena el crossfade, el segundo deck no participa en el atenuado por foco de audio (aviso de navegación): solo ocurre durante el fundido.
- Los procesadores de cada deck arrancan con el análisis adaptativo vacío tras una búsqueda: el equilibrio tonal de Speaker converge en <1 s.
- Android 7–12: la detección del altavoz es una deducción.
