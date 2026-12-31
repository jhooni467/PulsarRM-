# PulsarRM+ — Reimagined

PulsarRM+ (antes PulsarRM Native) es la reinterpretación nativa de Pulsar RM para Android, construida con **Kotlin + Jetpack Compose + AndroidX Media3**. No utiliza WebView ni depende de un servicio de streaming.

La aplicación conserva la filosofía del reproductor original: música local, estética oscura, acentos lila, portadas dinámicas, personalización y controles directos. La experiencia está organizada en Inicio, Biblioteca y Ajustes; no hay pestaña de Explorar en la barra inferior.

## Versión 0.12.0

Ver `CAMBIOS-0.12.0.md`.

## Versión 0.11.0 — Listas, reproductor Inmersivo, iconos y rendimiento

Ver `CAMBIOS-0.11.0.md`.

## Versión 0.10.0 — Idiomas, listas, recomendaciones y firma

Ver `CAMBIOS-0.10.0.md` y **`docs/FIRMA-Y-MIGRACION.md`** antes de instalar.

## Versión 0.9.6 — Reproducción, biblioteca, letras, desplazamiento y temas

Ver `CAMBIOS-0.9.6.md`.

## Versión 0.9.5 — Expansión Estéreo y Expansión Speaker

Ver `CAMBIOS-0.9.5.md`: la Expansión Estéreo refuerza más los lados (150 Hz–16 kHz) y la Expansión Speaker se rehízo para ensanchar toda la mezcla (anchura + profundidad, sin tocar el centro ni subir las voces). Banco de pruebas en `tools/space-eval/`.

## Versión 0.9.3 — Fondos de reproductor

- **Fondo personalizado** (Ajustes → Reproductor → Fondo del reproductor): una imagen o un vídeo local como fondo de los reproductores Native y Original, elegidos con el selector nativo de Android. Control de opacidad de 0 a 100 %, vista previa en tiempo real, ajuste Cover, cambiar, eliminar y restaurar el predeterminado. Todo se guarda automáticamente y se conserva al reiniciar.
- **Vídeo de fondo:** en bucle, sin sonido y sin foco de audio (no interfiere con la música ni el ecualizador). En el reproductor grande solo se mueve con música sonando, animaciones y efectos visuales activados y la app visible, y el reproductor de vídeo se libera al cerrarlo. En la vista previa de Ajustes se mueve aunque no suene música (siempre en silencio, respetando «animaciones desactivadas» y «efectos visuales»); se pausa si la vista previa sale de la pantalla y se libera al salir de Ajustes, al tapar la pantalla con otra o al pasar la app a segundo plano.
- **Cambio de imagen sin parpadeos:** al elegir otra imagen se conserva la anterior hasta que la nueva está lista y se funde suavemente encima (la opacidad elegida se aplica al conjunto, sin saltos al terminar). Antes de aplicar una imagen se comprueba que se puede abrir: si no, se conserva el fondo actual y se avisa. La persistencia y los permisos URI no cambian.
- **Archivos no disponibles:** si el archivo se borra, se mueve o se pierde el permiso persistente, se vuelve al fondo predeterminado y Ajustes lo indica. Los archivos no se copian: se conserva solo el permiso de lectura y se libera al quitar o cambiar el fondo.
- El Canvas propio de una canción sigue teniendo prioridad sobre el fondo global. Las letras no cambian.
- **Reparación de Canvas y portadas animadas:** los vídeos ya no se deforman (recorte proporcional centrado, también en fondos de vídeo); el Canvas se integra en Native y Original ocupando el hueco de la portada y se expande a pantalla completa al tocarlo (Atrás o un nuevo toque lo recoge, la música no se interrumpe); el menú de tres puntos de Original usa `PulsarMenu`; el editor asocia cada vídeo a la canción y al tipo elegidos al abrir el selector; las portadas animadas se muestran tras importarlas aunque la opción global estuviera apagada.
- **Winter Header** (Inicio, del 25 de noviembre al 10 de enero): cabecera de noche invernal con aurora boreal animada (paleta que cambia suavemente cada ~42 s), nieve acumulada en los bordes y un gorrito navideño sobre la «R» de RM que se sacude de vez en cuando y suelta copos al tocarlo. Mantiene el logotipo y los botones de siempre. Usa el reloj de animación compartido: respeta «animaciones desactivadas» y «efectos visuales» y se detiene si la pantalla de Inicio queda tapada.
- **Easter Egg del gorrito** (solo durante la temporada): no hay botón ni pista visible. Cada toque en la zona decorativa del banner (todo salvo los botones de actualizar y ajustes, que no suman) sacude el encabezado, suelta una breve nevada y hace rebotar el gorrito; al quinto toque se abre «Novedades de temporada», una presentación breve (aurora y nieve sutiles) con «Explorar en Ajustes» —que usa la navegación existente— y «Cerrar». El contador es interno, se reinicia al desbloquear y no se abren ventanas duplicadas. Los toques cuentan aunque las animaciones estén desactivadas (sin efectos). La sección completa de temporada (nieve global, intensidad, temas navideños, Aurora Boreal) aún no está implementada.

### Expansión estéreo 2.0 (motor de audio)

- **Causa de la bajada de volumen:** el algoritmo anterior aplicaba una compensación 1/(1+0,28·(ancho−1)) a TODA la señal, centro incluido: voz principal, bajo y bombo bajaban hasta −2,5 dB al 100 % (−1,35 dB al 50 %) mientras solo los lados subían. Al sumar a mono (bocinas Bluetooth mono, bocinas juntas) los lados se cancelan y solo queda el centro atenuado, de ahí que se notara más en bocinas. Además ensanchaba también por debajo de 150 Hz y no tenía margen de seguridad: el limitador estaba apagado por defecto y los picos se recortaban en seco.
- **Algoritmo nuevo (Mid/Side):** el centro M nunca se atenúa ni se filtra, así que voz, bajo y bombo conservan su nivel y la suma a mono es idéntica a la original. Solo se refuerza la señal lateral S filtrada (paso alto de 150 Hz, y un 70 % del refuerzo por encima de 6 kHz) con una ganancia que se adapta a la mezcla: un guardián de correlación ensancha menos cuando los lados ya dominan (mezclas muy anchas o casi en contrafase) y un límite de energía impide que la sonoridad de salida suba más de ~0,3–1,2 dB sin tocar el centro. Margen de seguridad: por encima de 0,95 los picos se redondean de forma suave y enlazada (misma ganancia en ambos canales). La entrada del efecto es gradual (suavizado del ancho y calentamiento de los promedios en ~0,25 s).
- **Orden de procesamiento:** ecualizador integrado (si el del sistema no está disponible) → expansión → balance → limitador opcional. El ecualizador del sistema actúa después, sobre la sesión de audio real de Media3 (una sola instancia compartida por los dos decks). No se usan LoudnessEnhancer ni DynamicsProcessing: no aportan nada que el procesado PCM no haga ya de forma determinista y sin depender de que el dispositivo ofrezca el efecto.
- **Control:** intensidad 0–100 % con ajuste fino de 1 % y restablecer al 50 %, y una lectura real del refuerzo lateral que está aplicando el procesador.

### Experiencias (sistema global) y Vinyl

- **Dónde:** Ajustes → Personalización → Experiencia. Interruptor general «Experiencias», catálogo con vista previa, descripción y estado de selección, y botón «Aceptar» (desactivado hasta elegir una experiencia). Solo aparecen las experiencias implementadas: hoy, Vinyl.
- **Activar:** «Aceptar» abre «¿Activar esta experiencia?»; «Cancelar» no cambia nada. Al confirmar se guarda una copia de la configuración visual principal, se guarda la experiencia y se reconstruye la interfaz una vez detrás de un velo con fundido («reinicio visual»): la actividad, el servicio y la reproducción no se tocan.
- **Desactivar:** desde el interruptor del catálogo o el de Vinyl, con «¿Estás seguro?». Se devuelve la copia guardada y se reactivan los temas originales. Los ajustes de la experiencia no se borran.
- **Ajustes de Vinyl** (Ajustes → Experiencia → Vinyl): paleta (Medianoche, Carmesí, Crema, Grafito), modo vertical/horizontal, velocidad del disco (Muy lenta, Lenta 16⅔, Normal 33⅓, Rápida 45, 78 y Libre 2–90 rpm), fondo adaptativo a la portada, etiqueta (portada/título), brazo, y «Restablecer configuración» con confirmación (solo limpia los de Vinyl).
- **Bloqueo de los ajustes visuales originales:** Apariencia y Reproductor (estilo y fondos) aparecen en gris y sin respuesta táctil; además los setters del ViewModel ignoran los cambios, el tema no aplica los temas ni los colores dinámicos originales, y el mini reproductor y la letra no usan el estilo cristal ni los colores de portada originales mientras la experiencia esté activa.
- **Almacenamiento:** archivo propio `pulsar_experiences` (separado de `pulsar_prefs`), una clave por dato: estado general, experiencia seleccionada, última utilizada, copia `snap.*` de la configuración principal y ajustes `exp.<id>.*` por experiencia.
- **Vinyl hoy:** paleta y fondo degradado en toda la app, navegación con discos, mini reproductor con disco que gira y reproductor completo reconstruido como un tocadiscos (ver «Reconstrucción visual de Vinyl» más abajo).
- **Pendiente de Vinyl:** diseños propios de Inicio, Biblioteca, Álbumes, Artistas, Listas, Cola e Historial (hoy heredan la paleta), estante de álbumes en perspectiva y transiciones propias.

### Reconstrucción visual de Vinyl (sigue siendo 0.9.3)

- **Disco protagonista:** ocupa ~1,17 veces el ancho en vertical y se sale por la izquierda, como en la referencia. Se dibuja en Canvas con 150 surcos de intensidad irregular, bandas lisas entre pistas, entrada de la púa, borde con grosor (filo claro arriba a la izquierda y oscuro abajo a la derecha), sombra proyectada, dos reflejos cónicos suaves que atraviesan los surcos y un orificio central. Los reflejos **no giran** (la luz es fija); los arañazos y el polvo **sí giran**, para que el movimiento se lea incluso a velocidades muy lentas (unos surcos concéntricos perfectos parecerían parados).
- **Etiqueta:** la portada se recorta en círculo sin deformarse (resolución grande en discos grandes), con borde fino, sombra interior, brillo de papel y fundido al cambiar de canción.
- **Brazo:** base translúcida, contrapeso, tubo metálico con brillo, cojinete, cabezal con lengüeta, cápsula y aguja, con sombra proyectada que se aleja al levantarlo. Al empezar o cambiar de canción se levanta, se coloca en el surco exterior y baja; mientras suena avanza hacia el centro según la posición real de la canción; al pausar se levanta y vuelve a su reposo (fuera del disco). Los saltos al buscar se animan; los avances pequeños son continuos.
- **Velocidades (solo visuales):** Muy lenta (6), Lenta (16⅔), Normal (33⅓), Rápida (45), 78 y Libre (2–90 rpm con deslizador). Se eligen en Ajustes o en el panel del reproductor. Cambian únicamente la animación: el reproductor de audio no se toca. El giro es uno solo para toda la app (mini reproductor y reproductor grande lo comparten), con inercia al arrancar (~1,1 s) y al parar (~2,2 s), cambio de rpm suave, integración con el tiempo real entre fotogramas y sin reinicios al cambiar de canción, velocidad u orientación. Los valores guardados «33» y «45» de versiones anteriores se migran solos.
- **Fondo adaptativo:** toma el color protagonista de la portada (tonos claros u oscuros según la paleta) con fundido al cambiar de canción, luz ambiental, viñeta y un grano de papel casi imperceptible. Se puede desactivar en Ajustes → Vinyl → «Fondo adaptativo» para usar la paleta tal cual.
- **Controles secundarios:** título y artista abajo a la izquierda, línea de progreso fina con los tiempos pequeños, anterior/reproducir/siguiente sin fondos y un acceso «⋯» que abre un panel con velocidad, aleatorio, repetir, letra, cola y ecualizador. Tocar el disco reproduce/pausa. Todo sigue conectado al reproductor real (reproducir/pausar, anterior/siguiente, búsqueda, favoritos y cola).
- **Horizontal real:** composición propia (información y controles a la izquierda, tocadiscos completo a la derecha), no una rotación de la vertical. La composición se decide solo por el tamaño real de la ventana.
- **Corrección de la salida al girar:** el modo horizontal anterior giraba un marco dentro de una pantalla vertical, dejando la barra de progreso y los controles en el borde físico de la pantalla (zona del gesto «atrás» del sistema), y además la actividad no declaraba `configChanges`, así que cualquier giro real del teléfono la **recreaba**. Ahora `MainActivity` declara `orientation|screenSize|smallestScreenSize|screenLayout`, por lo que girar solo cambia el tamaño que recibe Compose: no se reinicia la actividad, no se cierra el reproductor, no se pierde la canción ni el estado y el audio no se detiene. El botón de la esquina (o girar dos dedos) pide la orientación del modo elegido mientras el reproductor está abierto y la devuelve al sistema al cerrarlo.
- **Limitación conocida:** en dispositivos que ignoran la orientación pedida (algunas pantallas grandes o plegables) el modo no puede forzar el giro; la composición sigue la forma real de la ventana.
- Esta entrega no se pudo compilar ni probar en un dispositivo; necesita la compilación de GitHub Actions y pruebas reales (especialmente rendimiento del Canvas en gama baja y el giro real del teléfono).

### Expansión estéreo 3.0 (adaptativa por bandas)

- **Qué se inspeccionó:** el procesado anterior (`NativeAudioProcessing.kt`) filtraba el lado S con un paso alto de 150 Hz y un paso bajo de 6 kHz y le sumaba **una sola ganancia de banda ancha** (igual para guitarras, voces, sintetizadores y platillos), limitada por la energía total. Limitaciones: no distingue qué hay en cada banda, refuerza igual lo que ya estaba bien situado y lo que es ambiente, empuja platillos y medios graves, y no tiene un tope respecto al centro.
- **Qué hace ahora** (`StereoExpander.kt`, sin latencia, solo toca el lado; el centro y la suma L+R quedan idénticos): 5 bandas (150–400, 400–1k, 1k–2,5k, 2,5k–5k, 5k–10k Hz), cada una con su refuerzo: (1) decorrelación M/S por banda: se refuerza más lo decorrelado (ambiente, dobles, reverberación) y menos lo correlado con el centro; (2) pesos por banda (0,55 / 1,0 / 1,1 / 0,9 / 0,5) multiplicados por lo anterior, no un realce fijo; (3) el lado procesado de una banda no pasa del 60 % de la energía del centro en esa banda; (4) guardián de anchura y (5) tope de energía total como antes (+0,33 a +1,2 dB); (6) ganancias suavizadas (ataque 250 ms, relajación 120 ms). Se conservan el procesado Mid/Side, los graves intactos, el centro, la adaptación a la anchura original, la compatibilidad mono, el margen de seguridad, ambos decks, el balance y el limitador. La interfaz no cambia (solo el texto descriptivo y la lectura «150 Hz–10 kHz»).
- **Qué NO hace (resultado de las pruebas):** no identifica ni separa voces secundarias. Se probaron un detector de «afinidad vocal» (zona de formantes + co-modulación silábica de envolventes con el centro), 12 bandas en vez de 5 y un procesado espectral por bins (STFT, coherencia M/S por bin). Con mezclas sintéticas ninguno separó un coro de una guitarra que ocupa las mismas bandas: la co-modulación la dispara el ritmo común de toda la mezcla (afinidad ≈ 0,3–0,5 incluso sin coros) y una ganancia por banda no puede favorecer una fuente sobre otra. El procesado por bins deja intactas las fuentes puntuales aisladas (0,00 dB) pero en una mezcla con varias fuentes la ventaja fue marginal, y habría añadido ~46 ms de latencia y complejidad de vaciado en el hilo de audio. Por eso no se incluyó: un detector que no discrimina solo añadiría bombeo. Resaltar coros de forma real exige separación de fuentes (modelos de aprendizaje automático), que no es viable aquí sin audio real ni compilador.
- **Medido con mezclas sintéticas (no con música real), al 50 %:** compatibilidad mono exacta (error 1e-16); voz principal sin cambios en el centro (0,000 dB); refuerzo lateral de platillos/hi-hat +3,0 → +0,4 dB; guitarras laterales en mezcla muy densa +3,8 → +3,3 dB y en mezcla con pocos coros +3,4 → +1,6 dB; sonoridad de la mezcla al 100 %: +1,3 → +0,4 dB (poco coro/mucho lateral), +1,3 → +0,7 dB (densa), +1,3 → +0,5 dB (panorama extremo); saltos de refuerzo entre ventanas de 100 ms: 2,35 → 0,79 dB en armonías; picos > 0,95: 5 → 0 muestras en la mezcla densa; coste ≈ 1,3 ms de CPU por segundo de audio en C (el algoritmo anterior ≈ 0,5). En mezclas sencillas con coros el refuerzo lateral sube ~0,3–0,7 dB respecto al anterior, y los coros no suben más que las guitarras (diferencia −0,3 a +0,9 dB según la mezcla): no hay selectividad vocal. Mono y casi mono: sin cambios.
- **Límites de estas pruebas:** son señales sintéticas (voces armónicas con formantes, guitarras Karplus-Strong, pad, platillos, bombo, caja, bajo) y métricas objetivas; no hay escucha. No prueban fatiga auditiva ni pegada percibida. El código Kotlin se transcribió literalmente del prototipo en C y se verificó que da la misma salida (diferencia 0,0 sobre 4 s), pero no se compiló. Banco de pruebas reproducible en `tools/stereo-expansion-bench/` (C, Python/numpy/scipy).

### Parte 3 de la actualización navideña (sigue siendo 0.9.3)

- **Canvas a pantalla completa:** tocar el Canvas o su icono abre un visor independiente en su propia ventana (fondo negro, sin barras del sistema ni elementos del reproductor). Respeta la proporción: llena la pantalla cuando el recorte es pequeño y, si el vídeo es muy distinto (horizontal en vertical), lo muestra entero con bandas; nunca lo estira. Se cierra con Atrás, el gesto de retroceso, la «X» o tocando; la música no se interrumpe. Mientras el visor está abierto la tarjeta no decodifica (un solo reproductor de vídeo).
- **Winter Header:** el texto «RM» quedaba pegado arriba porque los lienzos de nieve y gorrito (80 × 72 dp) inflaban su contenedor; ahora son capas de solo dibujo sin tamaño en el diseño y todo queda centrado. Los toques del Easter Egg se reciben en todo el banner (no dependen del gorrito) y la ventana se abre en el quinto toque.
- **Canvas y portadas animadas siempre activos:** se eliminaron los interruptores globales (los valores antiguos se borran de las preferencias). Si la canción tiene vídeo, se usa. Por canción: «Quitar» borra el archivo (la canción y sus metadatos no se tocan; la presentación vuelve a la portada estática) y, solo en Canvas, un interruptor permite dejar de mostrarlo sin borrarlo (se guarda y persiste).
- **Portadas animadas congeladas:** el reproductor de vídeo se libera como `RememberObserver` (sin fugas), la superficie se conecta una sola vez, los fallos se reintentan 3 veces con pausa creciente (el contador se reinicia con cada fotograma renderizado) y un estado «terminado» vuelve al inicio; los vídeos marcados como no reproducibles se reintentan al cambiar de canción, reabrir el reproductor y volver a primer plano; el contenido que sale de escena no decodifica; con la portada estática siempre detrás no hay huecos. Con el Ahorro de batería del sistema los vídeos decorativos se pausan.
- **Desenfoque (Blur) del fondo del reproductor:** interruptor e intensidad 0–100 % (radio máximo 24 dp) junto a la opacidad, desactivado por defecto, guardado en preferencias y con vista previa inmediata. Solo afecta a la capa de fondo. Android 12+: desenfoque de GPU; Android 7–11: reducción y ampliación con filtrado suave (imagen y vídeo). No se aplica con los efectos visuales desactivados.

## Versión 0.9.2 — Correcciones de letras, Canvas y barras de progreso

- **Canvas / portadas animadas** pasan a las opciones de edición del reproductor grande (lápiz en Native; ⋮ → «Editar información, Canvas y portada» en Original y en la vista Canvas) y salen de Ajustes. Se corrigió la causa de «No se pudo guardar el vídeo»: el archivo temporal se llamaba como el definitivo y se borraba antes de renombrarlo. Ahora acepta MP4, WebM, MKV, MOV, 3GP, AVI, TS y otros (hasta 200 MB); si el dispositivo no puede decodificar uno, se avisa y la app vuelve a la portada normal.
- **Letras sincronizadas muy abajo:** el desplazamiento restaba dos veces el relleno superior y dejaba la línea actual hacia el 70 % de la pantalla. Ahora se ancla cerca de la parte alta.
- **Una sola pantalla de ajustes de letras** (Ajustes → Letras y ⋮ → Configurar letras abren la misma): texto, visualización, fondo y pantalla, desfase por canción y fuente propia. Se elimina el formato por canción (tamaño, espaciado y alineación) del editor de letras.
- **Alineación de letras sin voces separadas:** siempre a la izquierda, sin ajuste.
- **Barras de progreso:** nueva barra que responde al tocar y arrastrar desde el primer píxel, con altura táctil de 48 dp y reserva frente al gesto «atrás» del sistema en los bordes. Se usa en Native, Original y Canvas.
- Esta entrega no se pudo compilar ni probar en un dispositivo.

## Versión 0.9.1 — Letras más fluidas, Canvas y expansión estéreo

- **Letras:** el recorrido de palabra a palabra es continuo (el relleno se estira sobre pausas cortas, arranca ligeramente antes y las palabras cantadas pasan del acento al color de «cantada» con un fundido en lugar de un salto). Al cambiar de línea el recorrido se desvanece y el desplazamiento usa un resorte, que no se corta al cambiar rápido de línea.
- **Opciones de letras sin repetir:** la hoja «Configurar letras» agrupa Texto (tipografía, tamaño, espaciado) y Visualización; Ajustes → Letras conserva solo lo global que la hoja no tiene (fuente propia, fondo, pantalla encendida). «Desenfoque de otras líneas» se renombró a «Atenuar otras líneas» porque solo baja la opacidad.
- **Canvas y portadas animadas** (Ajustes → Reproductor): vídeos MP4/WebM/MKV/MOV/3GP (máx. 48 MB) por canción, en bucle y sin sonido, guardados solo en el dispositivo. Canvas se puede activar y desactivar; con Canvas el reproductor pasa a una vista a pantalla completa. Las portadas animadas sustituyen la imagen de la portada en Native y Original.
- **Expansión estéreo** (Ajustes → Audio): ensanchado Mid/Side con intensidad 0–100 %, compensación de nivel y transición suave. No actúa con Audio mono.
- **Auditoría:** corregidos dos errores de compilación (`private set` sobre un `val` y `onOpenCollection` fuera de ámbito en `NativeInfo`) y retirado código sin uso (`ExploreScreen`, `AutomaticPlaylistCard`, `NowPlayingBars`, `AnimatedCoverFill`, `analysisFor`, `hasTimestamps`, `setUnavailable`).
- Esta entrega no se pudo compilar ni probar en un dispositivo; necesita la compilación de GitHub Actions y pruebas reales.

## Versión 0.9.0 — Paridad nativa, estabilidad y controles avanzados

- **Inicio:** Top Picks, playlists automáticas, Álbumes, Artistas, colecciones por mood y canciones recientes.
- **Playlists automáticas locales:** Reproducidas recientemente, Más escuchadas, Me gusta y Añadidas. El historial, los conteos y favoritos se guardan en el dispositivo.
- **Navegación:** Inicio / Biblioteca, búsqueda flotante y transiciones entre pantallas.
- **Mini reproductor:** estilo Material You minimalista predeterminado o Glassy translúcido; texto limitado correctamente para mantener los controles centrados.
- **Estilos de reproductor:** Native continúa predeterminado; **Original** se reconstruyó con portada cuadrada grande, metadatos centrados, progreso con tiempos, aleatorio/anterior/pausa/siguiente/repetición y accesos inferiores a Letras/Cola/Ecualizador, siguiendo la distribución del ZIP original.
- **Pantalla de letras:** cabecera compacta con portada, canción y artista; las letras ocupan el espacio principal. Opciones en el menú de tres puntos, fondo de portada difuminada, fuentes importadas TTF/OTF y preferencia para mantener la pantalla encendida mientras se leen. Los archivos de letras importados tienen un límite de 2 MB para evitar cargas de memoria excesivas.
- **Doble voz:** las líneas de letras que comiencen con `{L}` o `{R}` se muestran en carriles izquierdo y derecho si comparten la misma marca de tiempo.
- **Fuentes de letras:** Pulsar, Serif, Mono, Cursiva y fuentes personalizadas TTF/OTF importadas desde almacenamiento privado (hasta 10 MB por archivo).
- **Ecualizador:** conectado al efecto nativo `android.media.audiofx.Equalizer` usando la sesión de audio del reproductor Media3. Los controles y número de bandas disponibles dependen del efecto que exponga el dispositivo.
- **Ajustes organizados:** Apariencia, Letras, Rendimiento y pantalla, Audio, Biblioteca musical y Acerca de, cada uno en su propia sección.
- **Temas de color:** siete acentos (Pulsar, Océano, Atardecer, Bosque, Rosa, Carmesí y Dorado) compatibles con Light / Dark / AMOLED. El icono de la aplicación permanece sin cambios. La paleta dinámica de portada se superpone cuando está activada y el tema manual se restaura al desactivarla.
- **Personalización de letras:** fuentes Pulsar, Serif, Mono y Cursiva; tamaños; estilos Fluida, Palabra y Escala; duetos, desenfoque, vista sincronizada o normal y espaciado. Las preferencias se guardan localmente.
- **Movimiento global:** perfiles de animación Completas, Reducidas o Desactivadas; transiciones configurables en navegación, carpetas de Ajustes y reproductor; efectos visuales configurables.
- **Cambios de canción:** transición animada de portada, título y artista en el reproductor completo.
- **Cola:** la lista de siguientes y anteriores sigue el orden de reproducción de Media3, también cuando el modo aleatorio está activo.
- **Historial:** las repeticiones consecutivas de una canción también se registran al producirse una transición real de pista.
- **Colores dinámicos de portada:** configurable en Apariencia y desactivado por defecto; extrae el color protagonista de la portada local y lo aplica a fondos, superficies, tarjetas y acentos de Native/Original, mini reproductor, letras e Inicio.
- **Mezcla de reproducción:** reproducción continua configurable y crossfade real entre dos decks Media3 con duración de 1 a 12 segundos.
- **Temporizador:** temporizador por minutos (1–480), modo al terminar la canción, extensión de +5 minutos, fundido de volumen de 8 segundos y estado persistido en el servicio.
- **Fondo de letras:** opción de fondo con portada difuminada o fondo del tema.
- **Biblioteca y mini reproductor:** se respeta el espacio inferior del Scaffold para que las canciones no queden bajo la barra flotante; se corrigió la distribución del texto y controles del mini reproductor y se separaron mejor los filtros.
- **Apariencia:** se eliminaron las tarjetas duplicadas de mini reproductor y colores de portada.
- **Navegación de letras:** el botón de regreso restaura el reproductor completo si Letras se abrió desde el reproductor.
- **Procesamiento de audio:** mono, balance izquierda/derecha y limitador suave de picos aplicados a PCM de ambos decks de Media3; se evitan asignaciones temporales por cada frame de audio. El limitador no sustituye la protección del volumen físico.
- **Biblioteca avanzada:** carpetas SAF con permisos persistentes, lectura recursiva manual, importación de varios archivos, exclusión individual, restauración de elementos excluidos, detección de archivos SAF/importados no disponibles y limpieza de referencias sin borrar los archivos originales.
- **Pantalla:** selección entre los modos de refresco que informa el dispositivo, conservando la resolución actual, y ocultamiento de la barra de estado.
- **Diagnóstico:** captura persistente del último cierre inesperado con Android/dispositivo/stack trace, copia y limpieza del informe.
- **Actualizaciones:** consulta de la última publicación estable en GitHub y enlace a sus notas; no instala APK en segundo plano.
- **Comportamiento original:** el botón Anterior reinicia la canción si ya pasaron más de 3 segundos; de lo contrario vuelve a la pista anterior.
- **Versión Android:** `0.9.0` (`versionCode` 10).

## Funciones nativas conservadas

- Reproducción de archivos locales con AndroidX Media3, audio en segundo plano y controles multimedia del sistema.
- Biblioteca consultada mediante MediaStore.
- Portadas y extracción del color principal de portada.
- Cola básica, aleatorio, repetición y búsqueda.
- Modos Light / Dark / AMOLED.
- Datos de historial, reproducciones y favoritos guardados localmente.

## Diferencias y trabajo pendiente frente al Pulsar RM original

Esta entrega ya recupera varias experiencias originales, pero todavía no es una paridad completa. Queda por portar y validar:

- **FPS cap fijo de 30/60:** no se expone como control hasta tener un limitador de cuadros validado para Compose; la tasa de refresco de pantalla (Hz) es un ajuste diferente. Mostrar un selector que no limite realmente los cuadros sería engañoso.
- Fuentes WOFF/WOFF2: Android/Compose usa Typeface nativo; el importador acepta TTF/OTF.
- Lectura automática de letras embebidas en metadatos y editor avanzado de sincronización de letras.
- Ecualizador DSP propio de 10 bandas independiente del efecto nativo que exponga el dispositivo.
- Estadísticas musicales avanzadas por género.
- Funciones de Nova Intelligence: se mantienen fuera de Native por ser un módulo experimental separado del reproductor.

## Compilar y descargar APK

GitHub Actions siempre construye, verifica y sube el APK de depuración antes de intentar la firma de producción. Un problema en el certificado de producción no debe eliminar el APK debug.

1. Abre la pestaña **Actions**.
2. Entra al workflow **Android APKs**.
3. Descarga el artefacto `PulsarRM-Native-debug`.
4. Para actualizar una instalación existente, el APK debe tener la misma firma que la app instalada. Si la firma difiere, Android puede pedir desinstalar la instalación anterior.


## Paleta dinámica de portada

- Color protagonista analizado localmente a partir de una muestra reducida de la portada actual.
- Intensidad configurable: Baja, Media y Fuerte.
- Transición global coordinada al cambiar de canción.
- Light, Dark y AMOLED mantienen sus reglas de legibilidad; AMOLED conserva negro puro como fondo.
- Las portadas monocromáticas conservan su carácter gris.
- No se suben audio ni portadas a servicios externos.

 
## Biblioteca interactiva y Find Your Mood (v0.9.0)
 
- Álbumes y artistas se agrupan desde la biblioteca local; los álbumes se identifican por `albumId` y se ordenan por número de pista cuando MediaStore lo proporciona.
- Tocar una tarjeta de álbum, artista, playlist automática o mood abre su página. La reproducción comienza solo al elegir una canción o usar los botones de reproducir/aleatorio.
- Las páginas permiten consultar las canciones locales y seleccionar varias con pulsación larga para reproducirlas o añadirlas a la cola.
- Las portadas se cargan en resoluciones según el tamaño de visualización. Se prioriza la imagen embebida; después se consultan miniaturas locales de MediaStore y el proveedor clásico. No se descargan portadas.
- Find Your Mood utiliza BPM estimado, energía RMS, rango dinámico y distribución espectral calculados en el dispositivo. Los resultados se guardan en caché y el análisis se procesa gradualmente solo cuando la app está en primer plano.
- Los moods no se completan con canciones aleatorias que no cumplan los criterios. Los resultados son orientativos; no se realiza una clasificación emocional automática de la persona.
- Las portadas abstractas animadas de playlists y moods utilizan Canvas y un reloj compartido que respeta el perfil de animaciones.
- Al iniciar una colección, la repetición comienza desactivada y la cola queda limitada a esa colección; el usuario puede cambiar manualmente el modo de repetición.
- Las pruebas de lógica y estáticas entregadas con el ZIP son las pruebas reportadas por Claude; esta integración necesita además una compilación Android de GitHub Actions y pruebas reales en dispositivo.
