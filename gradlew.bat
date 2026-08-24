@echo off
setlocal enabledelayedexpansion

set "BASEDIR=%~dp0"

if exist "%JAVA_HOME%\bin\java.exe" (
  set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
) else (
  set "JAVA_EXE=java"
)

"%JAVA_EXE%" -classpath "%BASEDIR%gradle\wrapper\gradle-wrapper.jar;%BASEDIR%gradle\wrapper\gradle-wrapper-shared.jar;%BASEDIR%gradle\wrapper\gradle-cli.jar;%BASEDIR%gradle\wrapper\gradle-client-services.jar;%BASEDIR%gradle\wrapper\gradle-files.jar" org.gradle.wrapper.GradleWrapperMain %*
