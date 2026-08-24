#!/usr/bin/env sh
set -eu

BASEDIR=$(cd "$(dirname "$0")" && pwd)

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA_EXE="$JAVA_HOME/bin/java"
else
  JAVA_EXE="java"
fi

exec "$JAVA_EXE" -classpath "$BASEDIR/gradle/wrapper/gradle-wrapper.jar:$BASEDIR/gradle/wrapper/gradle-wrapper-shared.jar:$BASEDIR/gradle/wrapper/gradle-cli.jar:$BASEDIR/gradle/wrapper/gradle-client-services.jar:$BASEDIR/gradle/wrapper/gradle-files.jar" org.gradle.wrapper.GradleWrapperMain "$@"
