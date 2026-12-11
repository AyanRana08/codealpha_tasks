@echo off
setlocal

cd /d "%~dp0"

if not defined PORT set PORT=8002

where javac >nul 2>nul
if errorlevel 1 (
    echo Java JDK 17 or newer is required.
    pause
    exit /b 1
)

if not exist build mkdir build
if not exist data mkdir data

javac -d build src\HotelReservationSystem.java src\HotelReservationServer.java
if errorlevel 1 exit /b 1

java -cp build HotelReservationServer
