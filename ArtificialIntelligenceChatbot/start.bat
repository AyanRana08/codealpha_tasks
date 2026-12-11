@echo off
setlocal

cd /d "%~dp0"

if not defined PORT set PORT=8001

where javac >nul 2>nul
if errorlevel 1 (
    echo Java JDK 17 or newer is required.
    pause
    exit /b 1
)

if not exist build mkdir build

javac -d build src\Chatbot.java src\ChatbotServer.java
if errorlevel 1 exit /b 1

java -cp build ChatbotServer
