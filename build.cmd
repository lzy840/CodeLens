@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "D:\java\bin\javac.exe" set "JAVA_HOME=D:\java"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist out\classes mkdir out\classes
if not exist out\test mkdir out\test
set "FX=--module-path lib/fx --add-modules javafx.controls,javafx.swing"
javac -encoding UTF-8 --release 17 %FX% -cp "lib/*" -sourcepath src/main/java -d out\classes src/main/java/cn/codelens/Main.java
if errorlevel 1 exit /b 1
if exist src\main\resources xcopy /Y /E /I /Q src\main\resources out\classes >nul
jar -J-Djava.io.tmpdir=out --create --file out\codelens.jar --main-class cn.codelens.Main -C out\classes .
if errorlevel 1 exit /b 1
if /I "%~1" NEQ "test" exit /b 0
javac -encoding UTF-8 --release 17 %FX% -cp "out/classes;lib/*" -d out/test src\test\java\cn\codelens\*.java
if errorlevel 1 exit /b 1
java %FX% -cp "out/classes;out/test;lib/*" cn.codelens.CoreTest
exit /b %errorlevel%
