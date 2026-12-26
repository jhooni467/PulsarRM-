# PulsarRM+ 0.11.0

**Punto de partida:** 0.10.0 terminada. Del rediseño de listas solo se habían anotado los requisitos; no había código.
**Ya estaba hecho antes:** idiomas, ganancia lateral, firma y copia de seguridad, listas básicas, recomendaciones.

## Hecho ahora
- **Borde derecho:** las filas horizontales de Inicio se recortaban en el margen de 20 dp de la lista (en la captura, el botón de reproducir queda cortado en esa línea). Ahora llegan al borde de la pantalla.
- **Carátulas:** un fallo puntual ya no las marca como «sin portada»; los tamaños grandes usan el original y no la miniatura; la notificación y la pantalla de bloqueo leen la imagen del propio archivo (`SystemArtwork`).
- **Listas:** pantalla propia en la navegación (con mini reproductor), portada grande, búsqueda, numeración, menú por canción, ordenar y quitar; «Agregar canciones» rediseñada; fondo por lista (predeterminado, color, degradado, imagen o vídeo sin sonido). La portada va encima de los datos (en la referencia va al lado) para poder ser grande; en horizontal, dos columnas.
- **Reproductor «Inmersivo»** según la referencia; se estrena como predeterminado una vez. Native y Original siguen en Ajustes.
- **Barra de progreso clásica** y continua en los tres reproductores.
- **Iconos:** familia propia de 54 (`tools/icons/generar.py`, lámina en `lamina.png`).
- **Ajuste «Carátula reactiva al audio»** (Ajustes → Reproducción).
- **Pantalla completa:** márgenes calculados contando las barras ocultas, para que nada se mueva.

## Problemas de rendimiento encontrados (por lectura del código)
1. La biblioteca se filtraba, ordenaba y agrupaba en el hilo principal.
2. El fondo animado invalidaba la capa de las listas que tenía encima.
3. La cola completa se escribía a disco en el hilo principal.
4. En el hilo de audio: dos potencias por muestra (ganancia lateral) y un cerrojo compartido con la interfaz (detector de graves).
5. Análisis: espera de hasta 10 ms por vuelta del decodificador, audio completo en memoria, una canción cada vez.

## Análisis
30 s en lugar de 45, reducción mientras se decodifica, hasta dos a la vez (una con música sonando), hilos de baja prioridad, y se repite si cambia el tamaño del archivo. Los análisis guardados se conservan.

## Medido (ordenador, no teléfono)
| | 0.10.0 | 0.11.0 |
|---|---|---|
| Audio, solo estéreo (ms de CPU por s) | 4,64 | 3,12 |
| Audio, estéreo + Speaker | 7,01 | 5,91 |
| Análisis de una canción, sin decodificar (ms) | 60 | 32 |

50 pruebas JUnit de la lógica sin Android pasan. **El proyecto Android no se ha compilado aquí** (sin SDK ni librerías).

## Sin verificar o pendiente
- **Cortes de audio:** no se han reproducido ni medido en un teléfono; no está confirmado que se resuelvan.
- No se hizo perfilado en dispositivo (tirones, memoria, batería).
- Borde, pantallas nuevas, vídeo de fondo, carátula en la notificación y pantalla completa: sin ver en un teléfono.
- El desenfoque de vídeo requiere Android 12. El encuadre del vídeo solo se nota al ampliarlo.
- Los fondos se copian dentro de la app (máximo 200 MB cada uno) y entran en la copia de seguridad.
- Los diálogos y menús usan el estilo de Material; los botones de texto no se han rediseñado.
