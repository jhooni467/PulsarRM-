# PulsarRM+ 0.9.5 — Expansión Estéreo más amplia y Expansión Speaker rehecha

Base: 0.9.4. El proyecto pasa a llamarse **PulsarRM+** (antes PulsarRM Native). No se tocan `PlaybackService`, la cola, el ecualizador,
las transiciones ni el resto de efectos: solo el motor de los dos efectos de expansión, sus textos y el nombre.

**Estado de verificación:** el código de audio se ha compilado y ejecutado en la JVM con el compilador de Kotlin 2.0.21 (el mismo del
proyecto) y stubs de Media3, y las 14 pruebas JUnit pasan. **No se ha ejecutado `gradle assembleDebug`** (aquí no hay Android SDK ni
Gradle) **ni se ha escuchado en un teléfono real**; ver «Qué NO está verificado».

## Archivos
- `StereoExpander.kt` — motor parametrizado por perfiles (`Profile.STEREO`, `Profile.SPEAKER`); 6 bandas hasta 16 kHz; topes nuevos.
- `PhoneSpeakerProcessor.kt` — **reescrito**: anchura + profundidad sobre toda la mezcla (antes: graves virtuales y realce de presencia sobre el centro).
- `NativeAudioProcessing.kt` — el mezclador integra la nueva Expansión Speaker (solo el lado; el centro y la suma mono no cambian).
- `ui/SettingsScreen.kt` — textos de Expansión Speaker; nombre PulsarRM+.
- Nombre PulsarRM+: `AndroidManifest.xml` (nombre bajo el icono), `settings.gradle.kts`, `.github/workflows/android.yml` (artefactos), `TrackEditorDialog.kt`, `TrackMetadataStore.kt`, `CrashDiagnostics.kt`, README.
- `app/build.gradle.kts` — versión 0.9.5 (código 14).
- Pruebas: `PhoneSpeakerProcessorTest.kt` (nueva), `NativeAudioProcessorMixTest.kt` (actualizada). Herramientas: `tools/space-eval/` (sustituye a `tools/audio-eval/`).
- **No se cambia** (a propósito): el paquete `com.pulsarrm.nativeplayer`, el repositorio de actualizaciones de `NativeUpdateChecker` (`jhooni467/PulsarRM-Native`) y la etiqueta de log: cambiarlos rompería la comprobación de actualizaciones y la instalación sobre la versión anterior.

## Qué estaba mal
- **Expansión Speaker (0.9.4):** solo procesaba el centro M y aplicaba lo mismo a L y R. Medido: refuerzo lateral **0,0 dB en todas las bandas** (no abría nada), cambiaba el centro (error relativo ≈ 0,2) y la suma mono (−13 dB), y subía los picos (0,55 → 0,65). Lo que se oía era el realce de presencia 1,5–3,5 kHz y la igualación de sonoridad, es decir, las voces.
- **Expansión Estéreo (0.9.4):** correcta pero contenida: en mezclas densas el refuerzo lateral era de +3 a +4 dB al 100 % (topes de energía y de proporción respecto al centro muy bajos, y poco refuerzo de lo ya situado a un lado).

## Expansión Estéreo (150 Hz–16 kHz)
- Más refuerzo lateral: ancho máximo ×3,4 (antes ×2,6), también para lo ya situado a un lado (`diffuseFloor` 0,20 → 0,50), tope de lado por banda 0,60 → 0,75 de la energía del centro, y tope de crecimiento de la energía total de +0,4 dB (intensidad 0) hasta +1,8 dB al 100 % (antes de +0,33 dB hasta +1,2 dB).
- Banda nueva 10–16 kHz (aire/ambiente); pesos 0,70 / 1,00 / 1,10 / 1,00 / 0,80 / 0,50.
- Sin cambios: centro M intacto, graves intactos, adaptación a la mezcla, suavizado, margen de seguridad, ecualizador.

## Expansión Speaker (200 Hz–16 kHz) — nueva
No toca el centro (nivel, filtro ni fase): las voces no pueden subir. Todo ocurre en el lado, por toda la mezcla:
1. **Anchura multibanda adaptativa** con el perfil `SPEAKER` (más intenso que el de auriculares: dos altavoces tan juntos necesitan más lado). Cada banda se refuerza según lo que haya en ella: instrumentos, percusión, sintetizadores, efectos, ambiente y voces por igual.
2. **Profundidad por difusión:** copia del lado (600 Hz–9 kHz) por tres filtros paso todo (4,3 / 7,1 / 11,3 ms) sumada hasta ≈ −8 dB. Se apaga sola en grabaciones casi mono.
3. Sin ganancia en el centro, sin compresión; el crecimiento de energía lo limita el expansor y el mezclador solo recorta lo añadido, nunca la señal original.

Los dos efectos pueden estar activos a la vez: el de altavoz trabaja sobre el lado ya ensanchado.

## Medido con el Kotlin real (mezclas sintéticas; `tools/space-eval/salida_comparativa.txt`)
Refuerzo lateral medio por banda (dB) / correlación L/R / sonoridad total, en la mezcla muy densa, la de voz + reverberación y la instrumental:
| | antes | ahora |
|---|---|---|
| Estéreo 50 % | +2,9…+5,2 dB · corr 0,49–0,85 · +0,2…+0,6 dB | +4,0…+7,5 dB · corr 0,37–0,76 · +0,4…+0,9 dB |
| Estéreo 100 % | +3,3…+8,3 dB · corr 0,43–0,71 | +4,6…+10,6 dB · corr 0,30–0,56 · hasta +1,4 dB |
| Speaker 60 % | **0,0 dB** · corr sin cambio · picos 0,55 → 0,65 | **+4,3…+8,7 dB** · corr 0,35–0,71 · +0,6…+1,0 dB · picos 0,55 → 0,59 |

Siempre: centro M idéntico (error 1e-8), suma mono idéntica (−153 dB), grabación mono sin cambios, entrada gradual (rampa ≈ 150 ms, sin escalones), sin recortes en PCM16 con máster a 0,985 con ambos efectos al 100 %, estable de 22,05 a 96 kHz, con NaN/Inf y con silencio digital; misma salida con cualquier tamaño de buffer.

## Qué NO está verificado
- **Nada se ha escuchado.** Son señales sintéticas y métricas (lado por banda, correlación, centro, sonoridad, picos). Que el efecto «suene» envolvente en el altavoz de un teléfono real hay que comprobarlo de oído.
- **No se ha ejecutado Gradle:** compilan y se ejecutan los tres ficheros de audio con stubs de Media3 y las pruebas JUnit con un sustituto mínimo de JUnit; el resto del proyecto (Compose, servicio) no se ha recompilado. Los cambios fuera del audio son solo textos y nombres.
- Si resulta demasiado intenso o suave: los números están en `StereoExpander.Profile` (`maxExtraWidth`, `diffuseFloor`, `capRatio`, `growthBase/PerAmount`) y en `PhoneSpeakerProcessor` (`DEPTH_MAX`).

## Limitaciones conocidas
- **Ensanchar sube algo la sonoridad** (≈ +0,4…+1,0 dB con los valores por defecto, hasta +1,4 dB al 100 %): el lado añadido suma energía y el centro no se baja a propósito. Con ambos efectos a la vez, ≈ +1,1 dB en una mezcla densa.
- **Un único altavoz mono o una salida mono** no puede mostrar nada de esto: el lado se cancela al sumar. Es la consecuencia directa de no tocar el centro.
- **Por encima de ≈ 80–100 % en mezclas con pocos elementos** los instrumentos ya situados a un lado se «cuelan» en antifase en el canal contrario y la imagen se vuelve más difusa que más nítida; por eso los valores por defecto son 50 % (estéreo) y 60 % (Speaker).
- Sin separación de fuentes no se puede subir un instrumento concreto ni distinguir una voz de un sintetizador que ocupan la misma banda (igual que en 0.9.4).
- Las grabaciones casi mono no cambian: no hay lado que ensanchar y no se fabrica pseudo-estéreo.
