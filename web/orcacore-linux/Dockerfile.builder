FROM ubuntu:24.04

ENV DEBIAN_FRONTEND=noninteractive

RUN apt-get update && apt-get install -y --no-install-recommends \
    build-essential \
    cmake \
    ninja-build \
    git \
    python3 \
    python3-dev \
    python3-setuptools \
    m4 \
    texinfo \
    autoconf \
    automake \
    libtool \
    pkg-config \
    libssl-dev \
    libcurl4-openssl-dev \
    libegl-dev \
    libgles-dev \
    libgl-dev \
    libfontconfig1-dev \
    libfreetype-dev \
    libjpeg-turbo8-dev \
    libpng-dev \
    zlib1g-dev \
    libexpat1-dev \
    openjdk-17-jdk-headless \
    curl \
    zip \
    unzip \
    nasm \
    yasm \
    ca-certificates \
    && rm -rf /var/lib/apt/lists/*

ENV JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
RUN if [ ! -d "$JAVA_HOME" ]; then \
      ln -s "$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")" /usr/lib/jvm/java-17-openjdk-current; \
    fi

WORKDIR /work
