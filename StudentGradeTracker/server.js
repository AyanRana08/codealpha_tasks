"use strict";

const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");

const rootDirectory = __dirname;
const rootPrefix = rootDirectory.endsWith(path.sep) ? rootDirectory : rootDirectory + path.sep;
const host = process.env.HOST || "127.0.0.1";
const requestedPort = Number.parseInt(process.env.PORT || "8000", 10);
const port = Number.isInteger(requestedPort) && requestedPort >= 0 && requestedPort <= 65535
  ? requestedPort
  : 8000;

const contentTypes = {
  ".css": "text/css; charset=utf-8",
  ".html": "text/html; charset=utf-8",
  ".ico": "image/x-icon",
  ".jpeg": "image/jpeg",
  ".jpg": "image/jpeg",
  ".js": "text/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".md": "text/plain; charset=utf-8",
  ".png": "image/png",
  ".svg": "image/svg+xml",
  ".txt": "text/plain; charset=utf-8",
};

function send(res, statusCode, message) {
  const body = `${message}\n`;
  res.writeHead(statusCode, {
    "Content-Type": "text/plain; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "X-Content-Type-Options": "nosniff",
  });
  res.end(body);
}

function resolveRequestPath(rawUrl) {
  const requestUrl = new URL(rawUrl || "/", `http://${host}:${port}`);
  let pathname = decodeURIComponent(requestUrl.pathname);

  if (pathname === "/") pathname = "/index.html";
  if (pathname.endsWith("/")) pathname += "index.html";

  const requestedPath = pathname.replace(/^\/+/, "");
  const filePath = path.resolve(rootDirectory, requestedPath || "index.html");

  if (!filePath.startsWith(rootPrefix) || filePath === rootDirectory) {
    return null;
  }

  return filePath;
}

const server = http.createServer((req, res) => {
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.setHeader("Allow", "GET, HEAD");
    send(res, 405, "Method not allowed");
    return;
  }

  let filePath;
  try {
    filePath = resolveRequestPath(req.url);
  } catch {
    send(res, 400, "Bad request");
    return;
  }

  if (!filePath) {
    send(res, 403, "Forbidden");
    return;
  }

  fs.readFile(filePath, (error, contents) => {
    if (error) {
      if (error.code === "ENOENT") {
        send(res, 404, "Not found");
      } else if (error.code === "EACCES") {
        send(res, 403, "Forbidden");
      } else if (error.code === "EISDIR") {
        send(res, 404, "Not found");
      } else {
        send(res, 500, "Server error");
      }
      return;
    }

    const contentType = contentTypes[path.extname(filePath).toLowerCase()] || "application/octet-stream";
    res.writeHead(200, {
      "Content-Type": contentType,
      "Content-Length": contents.length,
      "Cache-Control": "no-cache",
      "X-Content-Type-Options": "nosniff",
    });
    res.end(req.method === "HEAD" ? undefined : contents);
  });
});

server.listen(port, host, () => {
  console.log(`Student Grade Tracker running at http://localhost:${port}`);
  console.log("Press Ctrl+C to stop.");
});
