@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "D:\java\bin\java.exe" set "JAVA_HOME=D:\java"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist out\codelens.jar call build.cmd
if errorlevel 1 goto fail
java --module-path lib/fx --add-modules javafx.controls,javafx.swing -cp "out/codelens.jar;lib/*" cn.codelens.Main %*
if errorlevel 1 goto fail
exit /b 0
:fail
echo Please use a 64-bit Windows JDK 17 or newer. Check JAVA_HOME.
pause
exit /b 1
