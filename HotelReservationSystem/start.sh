#!/usr/bin/env sh
set -eu

cd "$(dirname "$0")"

PORT="${PORT:-8002}"
export PORT

mkdir -p build data
javac -d build src/HotelReservationSystem.java src/HotelReservationServer.java
java -cp build HotelReservationServer
