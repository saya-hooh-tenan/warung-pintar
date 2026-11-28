@echo off
REM ===== Build WarungPintar Desktop (butuh JDK 17+; untuk .exe butuh WiX Toolset v3) =====
REM 1) Kompilasi semua file .java ke folder out
if not exist out mkdir out
javac -encoding UTF-8 -d out src\com\warungpintar\desktop\*.java
REM 2) Bungkus jadi JAR yang bisa dijalankan
jar --create --file WarungPintar.jar --main-class com.warungpintar.desktop.MainDesktop -C out .
REM 3) Buat installer Windows .exe
if not exist dist mkdir dist
jpackage --type exe --name WarungPintar --input . --main-jar WarungPintar.jar --main-class com.warungpintar.desktop.MainDesktop --dest dist --win-shortcut --win-menu
REM Hanya ingin mencoba tanpa installer? jalankan: java -jar WarungPintar.jar
