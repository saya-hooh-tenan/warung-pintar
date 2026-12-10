@echo off
title WarungPintar Launcher
cd /d "%~dp0"

:: Bersihkan proses lama di port 5179 jika ada
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":5179 "') do (
    taskkill /F /PID %%a >nul 2>&1
)

:: Jalankan server lokal dan buka browser
where python >nul 2>&1
if %errorlevel%==0 (
    start /min "WarungPintar-Server" python -m http.server 5179 --bind 127.0.0.1
    timeout /t 1 /nobreak >nul
    start "" "http://127.0.0.1:5179/index.html"
) else (
    start "" "%~dp0index.html"
)
exit