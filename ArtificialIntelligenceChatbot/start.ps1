$ErrorActionPreference = "Stop"

Set-Location -LiteralPath $PSScriptRoot

if (-not $env:PORT) { $env:PORT = "8001" }

if (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    throw "Java JDK 17 or newer is required."
}

New-Item -ItemType Directory -Path build -Force | Out-Null

javac -d build src/Chatbot.java src/ChatbotServer.java
java -cp build ChatbotServer
