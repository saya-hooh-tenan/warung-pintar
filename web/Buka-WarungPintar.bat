@echo off
title WarungPintar All-in-One Launcher
cd /d "%~dp0"

echo Menyiapkan server WarungPintar...

:: 1. Bersihkan proses lama di port 3000 (Backend) dan 5179 (Web) jika masih nyangkut
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":3000 "') do (
    taskkill /F /PID %%a >nul 2>&1
)
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":5179 "') do (
    taskkill /F /PID %%a >nul 2>&1
)

:: 2. Jalankan Server Backend (Node.js + Neon DB) secara otomatis di latar belakang
if exist "%~dp0..\server\package.json" (
    where npm >nul 2>&1
    if %errorlevel%==0 (
        if not exist "%~dp0..\server\node_modules" (
            echo Menginstal paket server pertama kali, mohon tunggu...
            start /wait "Install-Server" cmd /c "cd /d "%~dp0..\server" && npm install"
        )
        start /min "WarungPintar-Backend" cmd /c "cd /d "%~dp0..\server" && npm run dev"
    ) else (
        echo [INFO] Node.js/npm tidak ditemukan, web akan berjalan di Mode Lokal.
    )
)

:: 3. Jalankan Server Web (Port 5179) dan tunggu 3 detik agar backend siap menerima login
where python >nul 2>&1
if %errorlevel%==0 (
    start /min "WarungPintar-Web" python -m http.server 5179 --bind 127.0.0.1
    timeout /t 3 /nobreak >nul
    start "" "http://127.0.0.1:5179/index.html"
) else (
    timeout /t 2 /nobreak >nul
    start "" "%~dp0index.html"
)
exit