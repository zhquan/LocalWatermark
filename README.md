# Local Watermark (Android + demo web)

Local Watermark es una app Android nativa escrita en Kotlin (versión **0.0.1**) para añadir una marca de
agua de texto a una foto o a todas las páginas de un PDF. El texto se escribe en la app y se coloca directamente con los dedos:
arrastrar con un dedo, pellizcar y girar con dos. También incluye un interruptor
para pasar la imagen a escala de grises.

Para probarla sin emulador, el Docker Compose sirve además una **demo web** de la
app dentro de una ventana fija de **390 × 844 px**, con las mismas funciones y
gestos adaptados al navegador.

## Funciones de la app nativa

- Elegir una foto o un PDF sin permisos de almacenamiento; la marca se aplica a todas las páginas del PDF.
- Texto de marca de agua en directo, con contorno y sombra para que se lea sobre
  cualquier imagen.
- El texto se repite en una cuadrícula que cubre toda la foto, de arriba abajo;
  los gestos mueven, escalan y rotan el patrón completo.
- Color y opacidad del texto ajustables desde la pantalla principal.
- Arrastrar con un dedo; escalar y rotar con dos dedos (gestos simultáneos).
- Escala de grises de la foto o de las páginas del PDF (la marca de agua conserva su color).
- Guardado de fotos en `Pictures/MarcaAgua` como JPG a la resolución de trabajo
  (hasta 2560 px de lado), con la orientación EXIF corregida.
- Guardado de PDFs en `Descargas/MarcaAgua` como PDF, con todas las páginas
  rasterizadas y marcadas.
- Funciona sin conexión y sin permisos de almacenamiento (Android 10+).

## Capturas

| Foto con marca de agua | Foto en escala de grises |
| :---: | :---: |
| ![Foto de un lago con la marca de agua LOCAL WATERMARK repetida en color](docs/app.jpg) | ![La misma foto en escala de grises, con la marca de agua en color](docs/app-gris.jpg) |

A la izquierda, una foto con el patrón de la marca de agua; a la derecha, la
misma foto con la escala de grises activada (la marca conserva su color).

## Demo web (sin emulador)

La página servida en `http://localhost:8088` reproduce la pantalla de la app en un
marco de móvil de 390 × 844 px:

![Demo web de Local Watermark con la app dentro de un marco de móvil](docs/demo.jpg)

- Elegir una foto o un PDF local; si es un PDF, la marca se aplica a todas las páginas y se descarga un PDF.
- Texto repetido en toda la imagen, con selector de color y opacidad.
- Escala de grises de la foto.
- Arrastrar con el ratón o un dedo; pellizcar y girar con dos dedos o con el
  trackpad.
- En escritorio: rueda para escalar y **Mayús + rueda** para girar.
- **Guardar** descarga la foto en JPG o el PDF completo con todas las páginas marcadas.

Es una demo de navegador que replica el comportamiento de la app; el APK nativo
sigue disponible desde la misma página.

## Estructura

```
app/src/main/java/com/freebuff/marcaagua/
├── MainActivity.kt     pantalla principal y flujo de elegir/guardar
├── WatermarkView.kt    vista previa, gestos y estado de la marca
├── WatermarkRenderer.kt dibujo del patrón reutilizado en cada página
├── WatermarkSpec.kt    estilo y transformación inmutable de la marca
├── ImageLoader.kt      carga, reducción y orientación EXIF
├── PdfLoader.kt        vista previa y renderizado de páginas con PdfRenderer
├── PdfExporter.kt      genera el PDF con todas las páginas marcadas
└── GallerySaver.kt     exportación de JPG y PDF con MediaStore
tests/
├── WatermarkViewTest.kt  patrón, color, opacidad, grises, exportación y gestos
├── PdfLoaderTest.kt      detección de PDF por MIME y extensión
├── ImageLoaderTest.kt    carga de una foto JPEG desde un ContentProvider
└── PdfExporterTest.kt    conversión a grises de las páginas del PDF
docker/Dockerfile       imagen multi-stage (JDK 25 + Gradle 9.9.3 + Android SDK 37), ~800 MB
docker-compose.yml      compilación del APK + servidor de la demo
build-apk.sh            compila el APK y opcionalmente lo instala por ADB
web/index.html          demo dentro de una ventana de móvil y descarga del APK
web/demo.js             lógica de la demo: gestos, grises, PDF y exportación
web/vendor/             PDF.js y pdf-lib locales para leer y generar PDFs
docs/                   capturas de la app y de la demo usadas en este README
```

## Probar en local con Docker

Requisitos: Docker con Compose v2. La primera compilación tarda unos minutos
porque descarga el SDK de Android y las dependencias de Gradle; luego se cachean
en el volumen `gradle-cache`. Antes de copiar el APK se ejecutan los tests
unitarios; si alguno falla, la compilación se detiene.

`./build-apk.sh` etiqueta la imagen de compilación con la versión de la app
(`localwatermark-builder:0.0.1`) además de `latest`, así que se puede volver a una
compilación concreta; `docker compose` a secas usa `latest`. La imagen ocupa unos
**800 MB** y se construye en varias etapas,
así que no arrastra a la imagen final las herramientas que solo hacen falta para
instalar el SDK (`cmdline-tools`, `curl`, `unzip`). El APK release que produce
ronda los **12 MB** (la versión `--debug`, unos 15 MB).

```bash
docker compose up -d --build
```

Cuando termine:

- Demo en <http://localhost:8088> (ventana de móvil de 390 × 844 px).
- APK release en `dist/LocalWatermark.apk`.

El puerto se puede cambiar con `WEB_PORT` (por defecto 8088). La demo escucha
solo en `127.0.0.1` por defecto:

```bash
WEB_PORT=9090 docker compose up -d --build   # http://localhost:9090
```

Para probarla desde otro dispositivo de una red de confianza:

```bash
WEB_BIND=0.0.0.0 docker compose up -d --build
```

La demo no tiene autenticación ni TLS, así que no la expongas a Internet.

### Si Docker Compose no arranca

La primera ejecución ejecuta los tests y compila el APK antes de levantar la
web, así que puede tardar unos minutos. Para ver el error real:

```bash
docker compose ps
docker compose logs builder
docker compose logs web
```

El fallo más habitual es que el puerto esté ocupado. Cambia `WEB_PORT` como se
indica arriba o libera el puerto. Si quieres volver a empezar:

```bash
docker compose down
docker compose up -d --build
```

Instala el APK real en un móvil Android por USB:

```bash
adb install -r dist/LocalWatermark.apk
```

El contenedor `web` sigue en marcha para servir la demo y el APK. Para
recompilar tras un cambio de código (reconstruye la imagen, ejecuta los tests y
regenera el APK y la demo):

```bash
docker compose up -d --build
```

## Seguridad

- La app Android no declara permisos ni acceso a red; las fotos y PDFs se
  procesan localmente. `allowBackup` y el tráfico HTTP sin cifrar están
desactivados.
- No se guardan permisos persistentes sobre los archivos elegidos: el acceso
  que concede el selector dura lo que dura la edición, no sobrevive a reinicios.
- La exportación de PDF está limitada a **200 páginas** para no agotar CPU,
  memoria ni disco con documentos enormes.
- La demo escucha en `127.0.0.1` por defecto y solo sirve archivos estáticos. No
  hay backend, subida de archivos ni autenticación; si se expone en red, es una
  decisión explícita (`WEB_BIND=0.0.0.0`) y debe hacerse solo en una red de
  confianza.
- PDF.js se actualizó a **6.5.438**, que corrige CVE-2024-4367 y
  CVE-2026-16633. Además se abren los PDFs con `isEvalSupported: false` y
  `enableScripting: false`, y la página aplica una Política de Seguridad de
  Contenido (CSP) y cabeceras `nosniff`, `X-Frame-Options: DENY` y
  `Referrer-Policy: no-referrer`.
- Se revisaron las dependencias con OSV: PDF.js 6.5.438, pdf-lib 1.17.1 y las
  dependencias Android declaradas no tienen vulnerabilidades conocidas en la
  consulta realizada.
- La app se compila con `compileSdk`/`targetSdk` **37** (Android 17), por encima
  del mínimo que exige Google Play para apps nuevas y actualizaciones desde el
  31 de agosto de 2026 (API 36). Las dependencias AndroidX, Robolectric y las
  herramientas de compilación están en sus últimas versiones estables.
- El APK que genera el proyecto es **release**, firmado con la clave pública de
  depuración de Android para poder instalarlo sin configurar una clave propia.
  Es válido para usar y probar, pero no debe distribuirse como producción: para
  eso hay que definir un `signingConfig` con una clave privada propia en
  `app/build.gradle.kts`.

No existe una garantía absoluta de ausencia de vulnerabilidades: también
influyen el sistema Android del dispositivo, los visores externos y posibles
fallos futuros en las dependencias. Esta revisión cubre el código y las
dependencias del proyecto en el momento actual.

## Tests

La app incluye 21 tests unitarios locales (JUnit + Robolectric), sin necesidad
de emulador. Los archivos están en `tests/`, en la raíz del proyecto:

- `WatermarkViewTest` (12): patrón en todas las franjas, color, opacidad,
  límites de opacidad, escala de grises en la vista y al exportar la foto,
  exportación, gestos de uno y dos dedos y normalización del desplazamiento.
- `PdfLoaderTest` (7): detección de PDF por MIME (`application/pdf`,
  `application/x-pdf` o genérico) y por extensión, sin confundirlo con imágenes.
- `ImageLoaderTest` (1): carga una foto JPEG real servida por un
  `ContentProvider` y comprueba que `ImageLoader` devuelve el bitmap con sus
dimensiones (cubre el caso de que una imagen válida se descartara al leerla).
- `PdfExporterTest` (1): la copia a grises de una página del PDF elimina el
  color antes de dibujar la marca de agua.

Se ejecutan automáticamente antes de copiar el APK:

```bash
docker compose up -d --build
```

Para ejecutar solo los tests con la imagen ya construida:

```bash
docker compose build builder
docker compose run --rm --entrypoint gradle builder :app:testDebugUnitTest --no-daemon
```

Con Gradle local:

```bash
gradle :app:testDebugUnitTest
```

El informe HTML queda en
`app/build/reports/tests/testDebugUnitTest/index.html` y los resultados XML en
`app/build/test-results/testDebugUnitTest/`.

## Crear un APK instalable con el script

```bash
./build-apk.sh            # APK release en dist/LocalWatermark.apk
./build-apk.sh --debug    # versión de depuración en dist/LocalWatermark-debug.apk
./build-apk.sh --install  # además lo instala y abre en el móvil conectado
```

Sin opciones compila la versión **release** (la app real); con `--debug` compila
la de depuración. El script compila con Docker, deja el APK en `dist/` y muestra
las instrucciones de instalación. Para `--install` necesitas `adb` (Android
Platform Tools), el móvil conectado por USB, la depuración USB activada y el
aviso de autorización aceptado.

El APK release (versión **0.0.1**, ~12 MB) está firmado con la clave local de
depuración de Android: se instala y funciona en cualquier móvil, pero no está
pensado para publicarse en Google Play. Si el teléfono ya tenía instalada una versión firmada con otra
clave, desinstálala antes de instalar esta.

## Compilar la app sin Docker

Abre el proyecto en Android Studio con JDK 25 y SDK 37, o usa Gradle 9.9.3:

```bash
gradle :app:testDebugUnitTest :app:assembleDebug     # APK de depuración
gradle :app:testDebugUnitTest :app:assembleRelease   # APK release (0.0.1)
```

Los APKs se generan en `app/build/outputs/apk/debug/app-debug.apk` y
`app/build/outputs/apk/release/app-release.apk`.

## Cómo se usa la app

1. Pulsa **Elegir archivo** (o el área central) y selecciona una foto o un PDF.
2. Escribe el texto en el campo: se repite por toda la foto, de arriba abajo.
3. Arrastra con un dedo. Con dos dedos, pellizca para escalar y gira para rotar.
4. Activa **Escala de grises** si quieres la foto (o las páginas del PDF) en
   blanco y negro.
5. Pulsa **Guardar**: las fotos se guardan como JPG en `Pictures/MarcaAgua` y
   los PDFs como PDF en `Descargas/MarcaAgua`, con todas las páginas marcadas.

## Notas técnicas

- `minSdk 29` permite guardar con `MediaStore` sin pedir permisos de
  almacenamiento.
- La vista previa usa `fitCenter`; al exportar se traduce la transformación de la
  vista a la resolución de trabajo de la foto, así que el resultado coincide con
  lo que se ve.
- La rotación y la escala de la marca de agua no alteran la foto original.
- La app usa `PdfRenderer` para renderizar cada página y `PdfDocument` para
  crear un PDF nuevo con la marca en todas las páginas; el PDF original no se
  modifica.
- La demo web usa Canvas 2D y `pointer events`; no necesita backend. Para los
  PDF carga PDF.js 6.5.438 y pdf-lib en local (`web/vendor/`), rasteriza todas
  las páginas y genera un PDF nuevo con la marca en cada una.
- La escala de grises de la demo se calcula píxel a píxel, así que también
  funciona al guardar en navegadores sin soporte de `ctx.filter`.
- Los PDFs se guardan como PDF en `Descargas/MarcaAgua`; las fotos se guardan
  como JPG en `Pictures/MarcaAgua`.
