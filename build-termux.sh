#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
echo "== Musico Termux debug build =="

# Locate a Termux Android SDK installation if the environment is not set.
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
  for d in "$PREFIX/share/android-sdk" "$PREFIX/lib/android-sdk" "$HOME/android-sdk" "$HOME/Android/Sdk"; do
    if [ -d "$d" ]; then
      export ANDROID_HOME="$d"
      export ANDROID_SDK_ROOT="$d"
      echo "Auto-set ANDROID_HOME=$d"
      break
    fi
  done
fi

if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
  echo "ERROR: Android SDK not found."
  echo "Install Android SDK packages in Termux or set ANDROID_HOME."
  exit 1
fi

export ANDROID_HOME="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"

if ! command -v java >/dev/null 2>&1; then
  echo "ERROR: Java not found. Install it with: pkg install openjdk-17"
  exit 1
fi
if ! command -v curl >/dev/null 2>&1 || ! command -v unzip >/dev/null 2>&1; then
  echo "ERROR: Install curl and unzip: pkg install curl unzip"
  exit 1
fi

echo "ANDROID_HOME=$ANDROID_HOME"
echo "Java: $(java -version 2>&1 | head -1)"

# Android Gradle Plugin 8.13.0 needs Gradle 8.13 or newer in the 8.x line.
GRADLE_VERSION="8.13"
TOOLS_DIR="$HOME/.musico-tools"
GRADLE_HOME_LOCAL="$TOOLS_DIR/gradle-$GRADLE_VERSION"
GRADLE_BIN="$GRADLE_HOME_LOCAL/bin/gradle"

if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$TOOLS_DIR"
  ARCHIVE="$TOOLS_DIR/gradle-$GRADLE_VERSION-bin.zip"
  echo "Downloading Gradle $GRADLE_VERSION..."
  curl -fL "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$ARCHIVE"
  unzip -q -o "$ARCHIVE" -d "$TOOLS_DIR"
  rm -f "$ARCHIVE"
fi

printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties

echo "Building :music-app:assembleDebug (this can take a while on a phone)..."
"$GRADLE_BIN" --no-daemon --max-workers=2 clean :music-app:assembleDebug --stacktrace

APK="music-app/build/outputs/apk/debug/music-app-debug.apk"
if [ -f "$APK" ]; then
  echo "SUCCESS: $APK"
  ls -lh "$APK"
else
  echo "ERROR: Build finished but APK was not found at $APK"
  exit 1
fi
