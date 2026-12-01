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
    'include(":web", ":slicer-profiles")' > settings.gradle.kts && \
    printf '%s\n' \
    'plugins {' \
    '    kotlin("jvm") version "2.2.21" apply false' \
    '}' > build.gradle.kts

COPY slicer-profiles/build.gradle.kts ./slicer-profiles/build.gradle.kts
COPY slicer-profiles/src ./slicer-profiles/src
COPY web/build.gradle.kts ./web/build.gradle.kts
COPY web/src ./web/src
RUN gradle :web:installDist --no-daemon

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*
COPY --from=builder /src/web/build/install/web ./

ENV KLIPPER_WEB_PORT=8080
ENV KLIPPER_DATA_DIR=/data
ENV LANG=C.UTF-8
ENV TZ=Europe/Prague

RUN mkdir -p /data
VOLUME ["/data"]
EXPOSE 8080

ENTRYPOINT ["./bin/web"]
