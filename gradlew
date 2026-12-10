#!/bin/sh
set -e
APP_HOME="$(cd "$(dirname "$0")" && pwd -P)"
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ ! -f "$CLASSPATH" ]; then
  if command -v gradle >/dev/null 2>&1; then
    exec gradle "$@"
  else
    echo "gradle-wrapper.jar not found. Run 'gradle wrapper --gradle-version 8.9' or open in Android Studio." >&2
    exit 1
  fi
fi
exec "${JAVA_HOME:-/usr}/bin/java" -Xmx64m -Xms64m -cp "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
