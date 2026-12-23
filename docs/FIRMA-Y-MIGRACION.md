# Por qué no se podía actualizar PulsarRM+ y cómo arreglarlo

## Causa
El APK de depuración (`PulsarRM-Plus-debug`) se firma con una clave que GitHub Actions **crea de nuevo en cada ejecución**.
El certificado del APK revisado se generó el mismo día y hora de su compilación. Android rechaza una actualización firmada con
otra clave. La clave privada de esa compilación se perdió: **ningún APK nuevo puede instalarse encima de esa instalación**.

(Excepción: si conservas el archivo de clave con el que se firmó lo que tienes instalado, úsalo en el paso 1 y no hay que migrar.)

## Paso 1 · Crear la clave permanente (una sola vez)
En un ordenador con Java. Usa una contraseña sin acentos ni símbolos raros.

    keytool -genkeypair -v -keystore pulsarrm.jks -alias pulsarrm -keyalg RSA -keysize 2048 -validity 10000

Guarda `pulsarrm.jks` y las contraseñas en dos sitios seguros. **Si se pierden, se repite este problema.** Nunca se suben al repositorio.

## Paso 2 · Secretos de GitHub (Settings → Secrets and variables → Actions)
| Secreto | Valor |
|---|---|
| `PULSARRM_KEYSTORE_BASE64` | el .jks en Base64: `base64 -w0 pulsarrm.jks` (PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("pulsarrm.jks"))`) |
| `PULSARRM_KEYSTORE_PASSWORD` | contraseña del almacén |
| `PULSARRM_KEY_ALIAS` | `pulsarrm` |
| `PULSARRM_KEY_PASSWORD` | contraseña de la clave |

El workflow que ya tienes los usa: **no hay que modificarlo**. Instala desde ahora solo el artefacto **`PulsarRM-Plus-release-signed`**.

## Paso 3 · Pasar tus datos (una sola vez, antes de desinstalar)
Desinstalar borra los datos, así que **primero haz la copia**. Funciona porque la app instalada es de depuración. Necesitas un
ordenador con `adb` y la depuración USB activada.

1. Copia (usa el Símbolo del sistema de Windows, Git Bash, Linux o macOS; **PowerShell daña el archivo**):

       adb exec-out run-as com.pulsarrm.nativeplayer tar c shared_prefs files > PulsarRM-copia.tar

2. Comprueba que el archivo no está vacío y que `tar tf PulsarRM-copia.tar` muestra `shared_prefs/…`. Guarda otra copia.
3. Ten descargado el APK release firmado. Copia `PulsarRM-copia.tar` al teléfono.
4. Solo entonces desinstala la app anterior e instala la nueva.
5. Ajustes → Biblioteca de música → Copia de seguridad → **Importar datos**, elige el archivo y pulsa «Cerrar la app».
6. Si usabas carpetas elegidas, vuelve a elegirlas (Android no permite copiar ese permiso). Tus canciones conservan sus identificadores.

Sin ordenador no hay forma de sacar los datos de la versión anterior (no tenía función de exportar). Antes de desinstalar,
decide si puedes esperar a tener uno. Las próximas copias se hacen desde la propia app, sin ordenador.

## Comprobar una actualización
1. Instala el release firmado; crea una lista y marca un favorito.
2. Lanza otra compilación e instala el nuevo release **encima**.
3. Debe aceptarse y conservar biblioteca, listas, ajustes y favoritos.

`versionCode` es `16000 + número de ejecución de GitHub`. Si renombras o recreas el workflow, el número se reinicia: sube la base en `app/build.gradle.kts`.
