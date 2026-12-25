#!/usr/bin/env sh
set -eu
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle is not installed. Open this project in Android Studio or install Gradle 8.9+." >&2
  exit 127
fi
if [ -z "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" ]; then
  echo "Android SDK is not configured. Set ANDROID_HOME or ANDROID_SDK_ROOT." >&2
  exit 2
fi
gradle --no-daemon :app:assembleDebug
