#!/usr/bin/env bash
# Ejecuta los tests y compila un APK listo para instalar en un dispositivo Android.
# Por defecto compila la versión release (la app real); con --debug, la de depuración.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

# La versión de la imagen es la misma que la de la app (versionName de Gradle).
APP_VERSION="$(sed -n 's/^[[:space:]]*versionName = "\(.*\)"$/\1/p' app/build.gradle.kts | head -n 1)"
if [ -z "$APP_VERSION" ]; then
  echo "Error: no se pudo leer versionName de app/build.gradle.kts." >&2
  exit 1
fi
BUILDER_IMAGE="localwatermark-builder"
export APP_VERSION

BUILD_TYPE="release"
INSTALL=0

usage() {
  cat <<'USAGE'
Uso: ./build-apk.sh [opciones]

Ejecuta los tests, compila la app Android con Docker y deja el APK en dist/.

Opciones:
  -d, --debug     Compila la versión de depuración (dist/LocalWatermark-debug.apk)
                  en lugar de la release (dist/LocalWatermark.apk, opción por defecto).
  -i, --install   Instala el APK y abre la app en el primer dispositivo conectado por ADB.
  -h, --help      Muestra esta ayuda.
USAGE
}

for arg in "$@"; do
  case "$arg" in
    -d|--debug) BUILD_TYPE="debug" ;;
    -i|--install) INSTALL=1 ;;
    -h|--help) usage; exit 0 ;;
    *)
      echo "Opción desconocida: $arg" >&2
      echo >&2
      usage >&2
      exit 1
      ;;
  esac
done

if [ "$BUILD_TYPE" = "debug" ]; then
  APK_NAME="LocalWatermark-debug.apk"
  GRADLE_TASK=":app:assembleDebug"
  APK_ARTIFACT="app/build/outputs/apk/debug/app-debug.apk"
else
  APK_NAME="LocalWatermark.apk"
  GRADLE_TASK=":app:assembleRelease"
  APK_ARTIFACT="app/build/outputs/apk/release/app-release.apk"
fi
APK_PATH="$ROOT_DIR/dist/$APK_NAME"

check_docker() {
  if ! command -v docker >/dev/null 2>&1; then
    echo "Error: Docker no está instalado." >&2
    echo "Instálalo desde https://docs.docker.com/get-docker/" >&2
    exit 1
  fi
  if ! docker compose version >/dev/null 2>&1; then
    echo "Error: se necesita Docker Compose v2 (comando 'docker compose')." >&2
    exit 1
  fi
  if ! docker info >/dev/null 2>&1; then
    echo "Error: el demonio de Docker no está en marcha." >&2
    exit 1
  fi
}

echo "==> [1/3] Preparando la imagen de compilación ($BUILDER_IMAGE:$APP_VERSION)"
check_docker
docker compose build builder
docker tag "$BUILDER_IMAGE:$APP_VERSION" "$BUILDER_IMAGE:latest"

echo "==> [2/3] Ejecutando tests y compilando el APK ($BUILD_TYPE) (la primera vez puede tardar varios minutos)"
docker compose run --rm --no-TTY --entrypoint bash builder -c "
  set -euo pipefail
  gradle :app:testDebugUnitTest $GRADLE_TASK --no-daemon --console=plain
  cp $APK_ARTIFACT /dist/$APK_NAME
"

echo "==> [3/3] Comprobando el APK"
if [ ! -f "$APK_PATH" ]; then
  echo "Error: no se generó el APK esperado en $APK_PATH" >&2
  exit 1
fi

SIZE="$(ls -lh "$APK_PATH" | awk '{print $5}')"

cat <<EOF

APK listo: $APK_PATH ($SIZE)

Instalarlo manualmente:
  1. Activa Opciones de desarrollador y Depuración USB en el móvil.
  2. Conéctalo por USB y acepta el aviso de depuración.
  3. Ejecuta: adb install -r "$APK_PATH"

O deja que el script lo instale y abra la app:
  ./build-apk.sh --install$( [ "$BUILD_TYPE" = "debug" ] && echo " --debug" )
EOF

if [ "$INSTALL" -eq 1 ]; then
  echo
  echo "==> Instalando en el dispositivo conectado"

  if ! command -v adb >/dev/null 2>&1; then
    echo "Error: adb no está instalado." >&2
    echo "Instala Android Platform Tools o usa el adb incluido en Android Studio." >&2
    exit 1
  fi

  DEVICES="$(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')"
  if [ -z "$DEVICES" ]; then
    echo "Error: no hay ningún dispositivo autorizado por ADB." >&2
    echo "Conecta el móvil por USB, activa la depuración USB y acepta el aviso." >&2
    exit 1
  fi

  SERIAL="$(printf '%s\n' "$DEVICES" | head -n 1)"
  echo "Dispositivo: $SERIAL"

  if ! adb -s "$SERIAL" install -r "$APK_PATH"; then
    echo >&2
    echo "La instalación falló. Si el móvil ya tenía la app firmada con otra clave," >&2
    echo "desinstálala y vuelve a intentarlo:" >&2
    echo "  adb -s $SERIAL uninstall com.freebuff.marcaagua" >&2
    exit 1
  fi

  adb -s "$SERIAL" shell am start -n com.freebuff.marcaagua/.MainActivity >/dev/null
  echo "App instalada y abierta en $SERIAL."
fi
