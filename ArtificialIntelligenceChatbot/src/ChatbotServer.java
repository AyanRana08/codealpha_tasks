import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatbotServer {
    private static final int MAX_REQUEST_BYTES = 32 * 1024;
    private static final Pattern MESSAGE_FIELD = Pattern.compile(
        "\"message\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\""
    );

    private final Path publicDirectory;
    private final Chatbot chatbot;
    private final int port;

    public ChatbotServer(Path rootDirectory, int port) {
        this.publicDirectory = rootDirectory.resolve("public");
        this.chatbot = Chatbot.load(rootDirectory.resolve("faq.txt"));
        this.port = port;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/chat", this::handleChat);
        server.createContext("/api/faqs", this::handleFaqs);
        server.createContext("/api/health", exchange -> sendJson(exchange, 200, "{\"status\":\"ok\"}"));
        server.createContext("/", this::handleStatic);
        server.start();

        int actualPort = server.getAddress().getPort();
        System.out.println("Artificial Intelligence Chatbot running at http://localhost:" + actualPort);
        System.out.println("Rule-based NLP FAQ matching; no external AI key is required.");
        System.out.println("Press Ctrl+C to stop.");
    }

    private void handleChat(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendText(exchange, 405, "Method not allowed");
            return;
        }

        try {
            String body = readBody(exchange, MAX_REQUEST_BYTES);
            Matcher matcher = MESSAGE_FIELD.matcher(body);
            String message = matcher.find() ? unescapeJson(matcher.group(1)) : "";
            if (message.isBlank()) {
                sendJson(exchange, 400, "{\"error\":\"Provide a non-empty message.\"}");
                return;
            }
            if (message.length() > 4000) {
                sendJson(exchange, 400, "{\"error\":\"Message is too long.\"}");
                return;
            }

            Chatbot.Result result = chatbot.respond(message);
            String json = "{"
                + "\"reply\":" + jsonString(result.reply()) + ","
                + "\"matchedQuestion\":" + jsonString(result.matchedQuestion()) + ","
                + "\"confidence\":" + result.confidence() + ","
                + "\"matched\":" + result.matched() + ","
                + "\"mode\":\"rule-based-nlp\""
                + "}";
            sendJson(exchange, 200, json);
        } catch (RequestTooLargeException e) {
            sendJson(exchange, 413, "{\"error\":\"Message is too long.\"}");
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"Couldn’t process message.\"}");
        }
    }

    private void handleFaqs(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendText(exchange, 405, "Method not allowed");
            return;
        }

        List<Chatbot.Faq> faqs = chatbot.faqs();
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < faqs.size(); i++) {
            Chatbot.Faq faq = faqs.get(i);
            if (i > 0) json.append(',');
            json.append('{')
                .append("\"question\":").append(jsonString(faq.question())).append(',')
                .append("\"answer\":").append(jsonString(faq.answer())).append(',')
                .append("\"keywords\":").append(jsonStringArray(faq.keywords().stream().sorted().toList()))
                .append('}');
        }
        json.append(']');
        sendJson(exchange, 200, json.toString());
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET") && !exchange.getRequestMethod().equalsIgnoreCase("HEAD")) {
            exchange.getResponseHeaders().set("Allow", "GET, HEAD");
            sendText(exchange, 405, "Method not allowed");
            return;
        }

        String pathname = exchange.getRequestURI().getPath();
        if (pathname.equals("/")) pathname = "/index.html";
        if (pathname.contains("..")) {
            sendText(exchange, 403, "Forbidden");
            return;
        }

        String relativeName = switch (pathname) {
            case "/", "/index.html" -> "index.html";
            case "/styles.css" -> "styles.css";
            case "/app.js" -> "app.js";
            case "/favicon.svg" -> "favicon.svg";
            default -> null;
        };

        if (relativeName == null) {
            sendText(exchange, 404, "Not found");
            return;
        }

        Path file = publicDirectory.resolve(relativeName).normalize();
        if (!file.startsWith(publicDirectory) || !Files.isRegularFile(file)) {
            sendText(exchange, 404, "Not found");
            return;
        }

        byte[] bytes = Files.readAllBytes(file);
        String contentType = switch (relativeName) {
            case "styles.css" -> "text/css; charset=utf-8";
            case "app.js" -> "text/javascript; charset=utf-8";
            case "favicon.svg" -> "image/svg+xml";
            default -> "text/html; charset=utf-8";
        };
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        if (exchange.getRequestMethod().equalsIgnoreCase("HEAD")) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static String readBody(HttpExchange exchange, int maxBytes) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) throw new RequestTooLargeException();
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public static String jsonString(String value) {
        if (value == null) return "\"\"";
        StringBuilder json = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) json.append(String.format("\\u%04x", (int) character));
                    else json.append(character);
                }
            }
        }
        return json.append('"').toString();
    }

    public static String jsonStringArray(List<String> values) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) json.append(',');
            json.append(jsonString(values.get(i)));
        }
        return json.append(']').toString();
    }

    private static String unescapeJson(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character != '\\') {
                result.append(character);
                continue;
            }
            if (++i >= value.length()) break;
            char escaped = value.charAt(i);
            switch (escaped) {
                case '"' -> result.append('"');
                case '\\' -> result.append('\\');
                case '/' -> result.append('/');
                case 'b' -> result.append('\b');
                case 'f' -> result.append('\f');
                case 'n' -> result.append('\n');
                case 'r' -> result.append('\r');
                case 't' -> result.append('\t');
                case 'u' -> {
                    if (i + 4 < value.length()) {
                        String hex = value.substring(i + 1, i + 5);
                        try {
                            result.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        } catch (NumberFormatException ignored) {
                            result.append("\\u").append(hex);
                            i += 4;
                        }
                    }
                }
                default -> result.append(escaped);
            }
        }
        return result.toString();
    }

    private static final class RequestTooLargeException extends IOException {}

    public static void main(String[] args) throws IOException {
        Path rootDirectory = Path.of("").toAbsolutePath();
        int port = 8001;
        String portValue = System.getenv("PORT");
        if (portValue != null && !portValue.isBlank()) {
            try {
                port = Integer.parseInt(portValue);
            } catch (NumberFormatException e) {
                System.err.println("Invalid PORT; using 8001.");
            }
        }
        new ChatbotServer(rootDirectory, port).start();
    }
}
