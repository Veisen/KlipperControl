#!/bin/bash
set -euo pipefail

WORK="${WORK:-/work}"
OUT="${OUT:-/out}"
HARNESS="${HARNESS:-/harness}"
ARCH="$(uname -m)"
JOBS="${JOBS:-$(nproc)}"

ORCA_ANDROID="$WORK/orcaslicer-android"
ORCA_SRC="$WORK/orcaslicer-src"
DEPS_BUILD="$WORK/build/deps-linux-$ARCH"
DEPS_PREFIX="$WORK/deps-linux-$ARCH/usr/local"
ENGINE_BUILD="$WORK/build/engine-linux-$ARCH"
DL_CACHE="$WORK/dl-cache"

ORCA_COMMIT="1ee0b730a1e6484e55a631dd567b41c986fc1d6a"

mkdir -p "$WORK" "$DEPS_PREFIX" "$DL_CACHE" "$OUT/linux-$ARCH" "$OUT/assets"

if [ -z "${JAVA_HOME:-}" ] || [ ! -d "$JAVA_HOME" ]; then
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
    export JAVA_HOME
fi

if [ ! -d "$ORCA_ANDROID/.git" ]; then
    echo ">>> Cloning orcaslicer-android..."
    git clone --depth 1 https://github.com/LucasCoraca/orcaslicer-android.git "$ORCA_ANDROID"
fi

if [ -f "$ORCA_SRC/src/glad-gles/CMakeLists.txt" ] && [ ! -f "$ORCA_SRC/.orca-patched-$ORCA_COMMIT" ]; then
    touch "$ORCA_SRC/.orca-patched-$ORCA_COMMIT"
fi

if [ ! -f "$ORCA_SRC/.orca-patched-$ORCA_COMMIT" ]; then
    echo ">>> Fetching OrcaSlicer $ORCA_COMMIT..."
    if [ ! -d "$ORCA_SRC/.git" ]; then
        git init -q "$ORCA_SRC"
        git -C "$ORCA_SRC" remote add origin https://github.com/SoftFever/OrcaSlicer.git
    fi
    git -C "$ORCA_SRC" fetch -q --depth 1 origin "$ORCA_COMMIT"
    git -C "$ORCA_SRC" checkout -q --force "$ORCA_COMMIT"
    git -C "$ORCA_SRC" submodule update -q --init --recursive --depth 1 || true
    git -C "$ORCA_SRC" apply --index "$ORCA_ANDROID/patches/orcaslicer-android.patch"
    touch "$ORCA_SRC/.orca-patched-$ORCA_COMMIT"
fi

echo ">>> Applying Linux port patches..."
python3 "$HARNESS/apply-linux-port.py" "$ORCA_SRC" "$ORCA_ANDROID" "$HARNESS"

echo ">>> Configuring deps ($ARCH)..."
cmake -S "$ORCA_SRC/deps" -B "$DEPS_BUILD" -G Ninja \
    -DCMAKE_BUILD_TYPE=Release \
    -DFLATPAK=ON \
    -DORCA_MOBILE_CORE=ON \
    -DSLIC3R_CAD=ON \
    -DDESTDIR="$DEPS_PREFIX" \
    -DDEP_DOWNLOAD_DIR="$DL_CACHE"

echo ">>> Building engine dependencies (jobs=$JOBS)..."
cmake --build "$DEPS_BUILD" -j "$JOBS" --target \
    dep_Boost \
    dep_TBB \
    dep_Cereal \
    dep_Draco \
    dep_NLopt \
    dep_OpenVDB \
    dep_SLVS \
    dep_OpenCV \
    dep_Eigen \
    dep_CGAL \
    dep_OCCT \
    dep_libnoise \
    dep_Assimp \
    dep_Qhull

echo ">>> Configuring orcacore engine ($ARCH)..."
cmake -S "$ORCA_SRC" -B "$ENGINE_BUILD" -G Ninja \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_PREFIX_PATH="$DEPS_PREFIX" \
    -DORCA_DEPS_PREFIX="$DEPS_PREFIX" \
    -DSLIC3R_GUI=OFF \
    -DSLIC3R_STATIC=ON \
    -DSLIC3R_STATIC_EXCLUDE_CURL=ON \
    -DSLIC3R_PCH=OFF \
    -DSLIC3R_CAD=ON \
    -DSLIC3R_ENC_CHECK=OFF \
    -DBUILD_TESTS=OFF \
    -DORCA_TOOLS=OFF \
    -DORCA_BUILD_PYTHON_STUBGEN_MODULE=OFF \
    -DORCA_MOBILE_CORE=ON

echo ">>> Building liborcacore.so (jobs=$JOBS)..."
cmake --build "$ENGINE_BUILD" -j "$JOBS" --target orcacore

echo ">>> Stripping & staging liborcacore.so..."
strip --strip-unneeded -o "$OUT/linux-$ARCH/liborcacore.so" "$ENGINE_BUILD/mobile-core/liborcacore.so"

echo ">>> Packaging resources.zip & settings_layout.json..."
RES_STAGE="$WORK/build/mobile-resources-linux"
rm -rf "$RES_STAGE"
mkdir -p "$RES_STAGE"
cp -a "$ORCA_SRC/resources/." "$RES_STAGE/"
for d in "$ORCA_SRC"/localization/i18n/*/; do
    l="$(basename "$d")"
    if [ -f "$d/OrcaSlicer_${l}.po" ]; then
        mkdir -p "$RES_STAGE/i18n/$l"
        cp "$d/OrcaSlicer_${l}.po" "$RES_STAGE/i18n/$l/"
    fi
done

python3 "$ORCA_ANDROID/android/app/make_resources_zip.py" "$RES_STAGE" "$OUT/assets/resources.zip"
python3 "$ORCA_ANDROID/mobile/tools/gen_settings_layout.py" "$ORCA_SRC" "$OUT/assets/settings_layout.json" "$ORCA_ANDROID/mobile/layout/layout_overrides.json"

ls -lh "$OUT/linux-$ARCH/liborcacore.so" "$OUT/assets/resources.zip" "$OUT/assets/settings_layout.json"
echo ">>> DONE ($ARCH)"
