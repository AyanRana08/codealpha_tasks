#!/usr/bin/env sh
set -eu

cd "$(dirname "$0")"

PORT="${PORT:-8001}"
export PORT

mkdir -p build
javac -d build src/Chatbot.java src/ChatbotServer.java
java -cp build ChatbotServer
