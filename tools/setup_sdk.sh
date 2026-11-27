#!/usr/bin/env bash
# Prepare an Android SDK for building the oback Xposed module.
set -euo pipefail

SDK_ROOT="${SDK_ROOT:-$HOME/android-sdk}"
DL_DIR="${DL_DIR:-$HOME/.cache/android-dl}"
mkdir -p "$DL_DIR" "$SDK_ROOT/cmdline-tools"

log() { echo "[setup_sdk] $*"; }

log "SDK_ROOT=$SDK_ROOT"

# 1. command line tools --------------------------------------------------
have_tools=0
if [ -x "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]; then
  have_tools=1
fi
if [ "$have_tools" -eq 0 ]; then
  for url in \
    "https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip" \
    "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" \
    "https://dl.google.com/android/repository/commandlinetools-linux-9477386_latest.zip" ; do
    log "trying $url"
    if curl -fsSL --retry 2 -o "$DL_DIR/cmdline-tools.zip" "$url"; then
      have_tools=1
      break
    fi
  done
fi

if [ "$have_tools" -eq 1 ]; then
  if [ ! -x "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]; then
    rm -rf "$DL_DIR/cmdline-tools" && mkdir -p "$DL_DIR/cmdline-tools"
    unzip -q "$DL_DIR/cmdline-tools.zip" -d "$DL_DIR/cmdline-tools"
    rm -rf "$SDK_ROOT/cmdline-tools/latest"
    mv "$DL_DIR/cmdline-tools/cmdline-tools" "$SDK_ROOT/cmdline-tools/latest"
  fi
  SDKMANAGER="$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
else
  log "command line tools download failed"
  exit 1
fi

log "sdkmanager version:"
"$SDKMANAGER" --version || true

# 2. licenses -----------------------------------------------------------
yes | "$SDKMANAGER" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true

# 3. packages -----------------------------------------------------------
log "available platform packages:"
"$SDKMANAGER" --sdk_root="$SDK_ROOT" --list 2>/dev/null \
  | grep -E "^\s+(platforms;android-[0-9]+|build-tools;[0-9.]+)\s" \
  | awk '{print $1}' | sort -u | tail -40 || true

pick_platform() {
  "$SDKMANAGER" --sdk_root="$SDK_ROOT" --list 2>/dev/null \
    | grep -oE "platforms;android-[0-9]+" | sed 's/platforms;android-//' \
    | sort -n | tail -1
}

PLATFORM="$(pick_platform)"
if [ -z "$PLATFORM" ]; then
  log "no platform found in repository"
  exit 2
fi
log "selected platform: android-$PLATFORM"

# prefer the newest build-tools that the repo offers for that platform
BUILD_TOOLS="$("$SDKMANAGER" --sdk_root="$SDK_ROOT" --list 2>/dev/null \
  | grep -oE "build-tools;[0-9]+\.[0-9]+\.[0-9]+" | sed 's/build-tools;//' \
  | sort -V | tail -1)"
if [ -z "$BUILD_TOOLS" ]; then
  BUILD_TOOLS="35.0.0"
fi
log "selected build-tools: $BUILD_TOOLS"

"$SDKMANAGER" --sdk_root="$SDK_ROOT" \
  "platform-tools" \
  "platforms;android-$PLATFORM" \
  "build-tools;$BUILD_TOOLS" 2>&1 | tail -20 || true

# 4. verify ------------------------------------------------------------
ls -1 "$SDK_ROOT/platforms" 2>/dev/null || true
ls -1 "$SDK_ROOT/build-tools" 2>/dev/null || true

echo "PLATFORM=$PLATFORM" > "$HOME/.android-sdk-info"
echo "BUILD_TOOLS=$BUILD_TOOLS" >> "$HOME/.android-sdk-info"
log "done"
