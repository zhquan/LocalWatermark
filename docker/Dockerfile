# Imagen de compilación del APK: JDK 25 + Gradle 9.9.3 + Android SDK 37.
# Se arma en varias etapas para no arrastrar a la imagen final lo que solo
# hace falta durante la instalación (curl/unzip, cmdline-tools, jmods...).

# Distribución oficial de Gradle, solo como origen de los archivos.
FROM gradle:9.9.3-jdk25 AS gradle-dist

# JDK sin jmods/man: jmods solo se usa para jlink y no hace falta para compilar.
FROM eclipse-temurin:25-jdk-jammy AS jdk
RUN rm -rf /opt/java/openjdk/jmods /opt/java/openjdk/man

# SDK de Android: plataforma 37 (compileSdk) y build-tools 37.
FROM eclipse-temurin:25-jdk-jammy AS android-sdk

ENV ANDROID_HOME=/opt/android-sdk
ENV ANDROID_SDK_ROOT=/opt/android-sdk

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl unzip \
    && rm -rf /var/lib/apt/lists/*

RUN mkdir -p "$ANDROID_HOME/cmdline-tools" \
    && curl -fsSL -o /tmp/cmdline-tools.zip \
        https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "$ANDROID_HOME/cmdline-tools" \
    && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" \
    && rm /tmp/cmdline-tools.zip

RUN yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null \
    && "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
        "platforms;android-37.0" \
        "build-tools;37.0.0" > /dev/null \
    && find "$ANDROID_HOME" -type f -perm -u+x -exec chmod a+x {} + \
    && chmod -R a+rX "$ANDROID_HOME" \
    && rm -rf "$ANDROID_HOME/cmdline-tools" \
        "$ANDROID_HOME/.temp" \
        "$ANDROID_HOME/.downloadIntermediates"

# Imagen final mínima.
FROM debian:bookworm-slim

# ca-certificates para que Gradle descargue dependencias por HTTPS; las
# librerías de fuentes/gráficos las usa el JDK (AWT en modo headless).
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates \
        libstdc++6 \
        libfreetype6 \
        libfontconfig1 \
        fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*

COPY --from=jdk /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH=$JAVA_HOME/bin:$PATH

COPY --from=gradle-dist /opt/gradle /opt/gradle
ENV GRADLE_HOME=/opt/gradle
ENV PATH=$PATH:/opt/gradle/bin

COPY --from=android-sdk /opt/android-sdk /opt/android-sdk
ENV ANDROID_HOME=/opt/android-sdk
ENV ANDROID_SDK_ROOT=/opt/android-sdk

# El directorio existe en la imagen para que un volumen nuevo herede el dueño
# correcto (Docker copia el contenido y los permisos del punto de montaje).
RUN groupadd -g 1000 gradle \
    && useradd -u 1000 -g 1000 -m -d /home/gradle -s /bin/bash gradle \
    && mkdir -p /home/gradle/.gradle \
    && chown -R gradle:gradle /home/gradle

WORKDIR /workspace
RUN chown -R gradle:gradle /workspace
USER gradle

COPY --chown=gradle:gradle . .
