@echo off
taskkill /FI "WINDOWTITLE eq WarungPintar-Backend*" /F >nul 2>&1
taskkill /FI "WINDOWTITLE eq WarungPintar-Web*" /F >nul 2>&1
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":3000 "') do taskkill /F /PID %%a >nul 2>&1
for /f "tokens=5" %%a in ('netstat -aon ^| findstr ":5179 "') do taskkill /F /PID %%a >nul 2>&1
echo Semua server WarungPintar berhasil dihentikan.
timeout /t 2 /nobreak >nul
