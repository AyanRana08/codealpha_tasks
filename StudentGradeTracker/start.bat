@echo off
setlocal

cd /d "%~dp0"

if not defined PORT set PORT=8000

where node >nul 2>nul
if errorlevel 1 (
    echo Node.js 18 or newer is required.
    echo Install Node.js, or run: python -m http.server 8000
    pause
    exit /b 1
)

node server.js
