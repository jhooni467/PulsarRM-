# PulsarRM+ 0.12.0

Base: 0.11.0 (compiló y se ejecutó según las capturas).

## Recuperado de la sesión interrumpida
Ya hechos y conservados: componentes propios (diálogos, menús, botones, interruptor), «¹» (era el «·» con la fuente del teléfono), Native predeterminado y «Expandido», controles duplicados, aleatorio y pausas, modo juego y reanudación, márgenes superiores, segundos fantasma de los vídeos, editor de canción con «Guardar» correcto.
Terminados ahora: cabecera de perfil, saludo navideño (sustituye al huevo de pascua), barra de progreso por estilo, separadores de artistas, ajustes de letra por estilo y «Letra por letra».

## Nuevo
- **Expansión Speaker rehecha:** cancelación de diafonía suave sobre el lado (250 Hz–4,5 kHz), cuerpo en medios y recorte de agudos; el centro no cambia; aporta menos si la Expansión estéreo está activa.
- **Biblioteca:** miniaturas guardadas en disco (80 MB), reintento en vez de «sin portada» definitivo, precarga de las filas siguientes, filas en 16 bits y sin cálculo de paleta.

## Causas corregidas
- Pausas tras unas canciones: aleatorio empezando en una pista cualquiera de un orden aleatorio, sin «repetir».
- Carátulas ausentes: un error momentáneo de lectura se trataba como «no tiene imagen».
- Hueco y portada cortada arriba: margen del sistema puesto en la propia lista y reservado con la barra oculta.
- «Guardar» desactivado: los vídeos se escribían al elegirlos y no contaban como cambio.

## Verificación
58 pruebas JUnit de la lógica sin Android y la batería de audio pasan (`tools/space-eval`). Sin errores de sintaxis. **El proyecto Android no se ha compilado ni ejecutado aquí.**

## Pendiente
- Probar en teléfono: desplazamiento y memoria con la biblioteca grande, carátulas al volver, sonido de Speaker con varios géneros, segundo plano con Minecraft/Free Fire, editor, perfil, «Letra por letra», vídeos con segundos fantasma.
- El caso de «repetir» que aparece apagado no se pudo reproducir: se resincroniza al volver a la app.
- El corte de segundos fantasma es una detección automática: enviar un vídeo afectado si sigue quieto.
- El reproductor Vinilo conserva su propia barra. Algunos deslizadores y campos de texto siguen con el aspecto de Material.
- «Modo juego»: la música no atiende otros avisos de audio mientras está activo (las llamadas sí la pausan).
