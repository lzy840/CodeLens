@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "D:\java\bin\javac.exe" set "JAVA_HOME=D:\java"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
call build.cmd test
if errorlevel 1 exit /b 1
java "-Duser.home=%CD%\out" -Dprism.order=sw --module-path lib/fx --add-modules javafx.controls,javafx.swing -cp "out/codelens.jar;out/test;lib/*" cn.codelens.UiTest
exit /b %errorlevel%
