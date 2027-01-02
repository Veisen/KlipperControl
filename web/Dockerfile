FROM --platform=$BUILDPLATFORM gradle:8.11-jdk17 AS builder
WORKDIR /src

# Samostatný Gradle root jen pro :web (bez Android SDK a AGP)
RUN printf '%s\n' \
    'pluginManagement {' \
    '    repositories {' \
    '        gradlePluginPortal()' \
    '        mavenCentral()' \
    '    }' \
    '}' \
    'dependencyResolutionManagement {' \
    '    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)' \
    '    repositories {' \
    '        mavenCentral()' \
    '    }' \
    '}' \
    'rootProject.name = "KlipperControl"' \
    'include(":web")' > settings.gradle.kts && \
    printf '%s\n' \
    'plugins {' \
    '    kotlin("jvm") version "2.2.21" apply false' \
    '}' > build.gradle.kts

ARG APP_VERSION=1.3.8
ARG APP_BUILD=
ARG APP_COMMIT=

COPY web/build.gradle.kts ./web/build.gradle.kts
COPY web/src ./web/src
RUN APP_VERSION="$APP_VERSION" APP_BUILD="$APP_BUILD" APP_COMMIT="$APP_COMMIT" gradle :web:installDist --no-daemon

FROM eclipse-temurin:17-jre-noble
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    libegl1 \
    libgles2 \
    libegl-mesa0 \
    libgl1-mesa-dri \
    libglvnd0 \
    libpython3.12 \
    libjpeg-turbo8 \
    libfontconfig1 \
    libfreetype6 \
    libcurl4t64 \
    libssl3t64 \
    libpng16-16t64 \
    libexpat1 \
    libx11-6 \
    ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY --from=builder /src/web/build/install/web ./
COPY web/native ./native

ARG TARGETARCH
ARG REQUIRE_NATIVE=0
RUN set -eu; \
    case "${TARGETARCH:-amd64}" in \
      amd64) keep="linux-x86_64"; drop="linux-aarch64" ;; \
      arm64) keep="linux-aarch64"; drop="linux-x86_64" ;; \
      *) keep=""; drop="" ;; \
    esac; \
    if [ -n "$drop" ]; then rm -rf "./native/$drop"; fi; \
    if [ "$REQUIRE_NATIVE" = "1" ]; then \
      test -n "$keep"; \
      test -s "./native/$keep/liborcacore.so"; \
      test -s "./native/assets/resources.zip"; \
      test -s "./native/assets/settings_layout.json"; \
    fi

ENV KLIPPER_WEB_PORT=8080
ENV KLIPPER_DATA_DIR=/data
ENV KLIPPER_ORCACORE_DIR=/app/native
ENV LANG=C.UTF-8
ENV TZ=Europe/Prague
ENV JAVA_OPTS="-XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

RUN mkdir -p /data
VOLUME ["/data"]
EXPOSE 8080

ENTRYPOINT ["./bin/web"]
