$ErrorActionPreference = "Stop"

Set-Location -LiteralPath $PSScriptRoot

if (-not $env:PORT) { $env:PORT = "8002" }

if (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    throw "Java JDK 17 or newer is required."
}

New-Item -ItemType Directory -Path build -Force | Out-Null
New-Item -ItemType Directory -Path data -Force | Out-Null

javac -d build src/HotelReservationSystem.java src/HotelReservationServer.java
java -cp build HotelReservationServer
