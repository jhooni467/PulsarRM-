# PulsarRM+ 0.10.0

Base: 0.9.6. Se mantienen la arquitectura, el `applicationId` y el paquete.

## Cambios
1. **Idiomas:** español (inicial), inglés de EE. UU. y del Reino Unido, portugués de Brasil y de Portugal. Selector en Ajustes → Apariencia. `tr("texto en español")` + un catálogo completo por variante en `assets/i18n`, sin red. Al cambiar se recrea la pantalla; la música no se interrumpe. Para añadir textos: `tools/i18n/extra.txt` y `generar.py`.
2. **Instalación:** ver `docs/FIRMA-Y-MIGRACION.md`. Debug y release usan la clave permanente si está disponible; `versionCode` automático; copia de seguridad (exportar/importar).
3. **Estéreo:** «Ganancia lateral» por canal, 0 a +12 dB, +4,5 dB de inicio, vinculados por defecto. Solo el lado por encima de ~120 Hz; el margen baja L y R a la vez.
4. **Reproductor:** carátula que late y flota, atmósfera del tema o de la portada con los graves de la salida (sin micrófono). Respeta efectos visuales y nivel de animaciones.
5. **Iconos:** toda la biblioteca de Material pasa a la variante redondeada. Los dibujos propios hechos con Canvas no se rediseñan.
6. **Inicio:** hasta 5 recomendaciones locales, tarjetas grandes sin marco; al principio, recientes y añadidas.
7. **Borde:** no se encontró ningún borde dibujado por la app. Se igualó el color de la ventana y se quitaron velos de barras y el resalte de foco. **Sin confirmar.**
8. **Listas propias:** crear, portada recortada, ordenar arrastrando, añadir varias, quitar, renombrar, eliminar.
9. **Más escuchadas:** 4 escuchas o más; una escucha = 30 s reales (o media canción si es corta). Los contadores antiguos, que contaban inicios, se conservan.

## Verificación
- 46 pruebas JUnit de la lógica sin Android, con kotlinc 2.0.21 y un sustituto mínimo de JUnit (`tools/space-eval/run_tests.sh`).
- Batería de audio en `tools/space-eval/salida_battery.txt`. Sus criterios se actualizaron: ahora se admite hasta +4 dB de sonoridad y una ligera bajada del centro en másteres muy fuertes.
- **No se compiló el proyecto Android** (sin SDK ni librerías): Compose, servicio, listas, copia de seguridad en el teléfono y carátulas no se han ejecutado.

## Audio: lo medido (mezclas sintéticas, estéreo al 50 %)
- Lado ≈ +4,2 dB sobre 0.9.6; centro igual (−0,2 dB en máster muy fuerte).
- Sonoridad ≈ +3 dB en mezclas densas; correlación L/R hasta −0,23. Si suena hueco, baja la ganancia lateral.
- Con +12 dB: sin recortes, pero correlación −0,81, sonoridad +7 a +9 dB y centro hasta −2,8 dB. Sonará muy abierto y poco compatible con mono.

## Limitaciones
- Las traducciones no las ha revisado ningún hablante nativo.
- Textos guardados antes de cambiar de idioma (nombres de carpetas, notificación ya creada) pueden seguir en el anterior. Algunos plurales usan una sola forma («1 songs»). Mensajes técnicos internos siguen en español.
- Las listas y el selector de canciones se abren a pantalla completa, sin mini reproductor encima.
- El encargo termina en «11. Testing» sin contenido, y no llegaron las capturas citadas.
