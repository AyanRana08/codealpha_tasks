import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HotelReservationServer {
    private static final int MAX_REQUEST_BYTES = 32 * 1024;

    private final Path publicDirectory;
    private final HotelReservationSystem hotel;
    private final int port;

    public HotelReservationServer(Path rootDirectory, Path dataFile, int port) {
        this.publicDirectory = rootDirectory.resolve("public").toAbsolutePath().normalize();
        this.hotel = new HotelReservationSystem(dataFile);
        this.port = port;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/rooms", this::handleRooms);
        server.createContext("/api/search", this::handleSearch);
        server.createContext("/api/bookings", this::handleBookings);
        server.createContext("/api/reservations", this::handleBookings);
        server.createContext("/api/cancel", this::handleCancelAlias);
        server.createContext("/api/health", exchange -> sendJson(exchange, 200, "{\"status\":\"ok\"}"));
        server.createContext("/", this::handleStatic);
        server.start();

        int actualPort = server.getAddress().getPort();
        System.out.println("Hotel Reservation System running at http://localhost:" + actualPort);
        System.out.println("Reservations saved to data/reservations.csv");
        System.out.println("Press Ctrl+C to stop.");
    }

    private void handleRooms(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendText(exchange, 405, "Method not allowed");
            return;
        }

        if (exchange.getRequestURI().getPath().equals("/api/rooms/available")) {
            handleSearch(exchange);
            return;
        }

        StringBuilder json = new StringBuilder("[");
        List<HotelReservationSystem.Room> rooms = hotel.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            if (i > 0) json.append(',');
            json.append(roomJson(rooms.get(i), null));
        }
        json.append(']');
        sendJson(exchange, 200, json.toString());
    }

    private void handleSearch(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendText(exchange, 405, "Method not allowed");
            return;
        }

        try {
            Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
            LocalDate checkIn = parseDate(param(params, "checkIn", "check-in"), "checkIn");
            LocalDate checkOut = parseDate(param(params, "checkOut", "check-out"), "checkOut");
            int guests = parsePositiveInt(param(params, "guests", "guestCount"), 1, "guests");
            String categoryValue = param(params, "category", "roomCategory");
            HotelReservationSystem.RoomCategory category = null;
            if (!categoryValue.isBlank()) {
                category = HotelReservationSystem.RoomCategory.fromString(categoryValue)
                    .orElseThrow(() -> new IllegalArgumentException("Category must be Standard, Deluxe, or Suite."));
            }
            String query = param(params, "query", "search");

            List<HotelReservationSystem.Room> rooms = hotel.searchRooms(checkIn, checkOut, guests, category, query);
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < rooms.size(); i++) {
                if (i > 0) json.append(',');
                json.append(roomJson(rooms.get(i), true));
            }
            json.append(']');
            sendJson(exchange, 200, json.toString());
        } catch (IllegalArgumentException | DateTimeParseException e) {
            sendJson(exchange, 400, errorJson(message(e, "Invalid search dates or filters.")));
        }
    }

    private void handleBookings(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod().toUpperCase();

        if (method.equals("GET")) {
            if (path.matches(".*/[^/]+") && !path.endsWith("/bookings") && !path.endsWith("/reservations")) {
                String reservationId = path.substring(path.lastIndexOf('/') + 1);
                var reservation = hotel.reservation(URLDecoder.decode(reservationId, StandardCharsets.UTF_8));
                if (reservation.isEmpty()) {
                    sendJson(exchange, 404, errorJson("No reservation found."));
                } else {
                    sendJson(exchange, 200, reservationJson(reservation.get()));
                }
                return;
            }

            Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
            String reservationId = param(params, "id", "reservationId");
            if (!reservationId.isBlank()) {
                var reservation = hotel.reservation(reservationId);
                if (reservation.isEmpty()) sendJson(exchange, 404, errorJson("No reservation found."));
                else sendJson(exchange, 200, reservationJson(reservation.get()));
                return;
            }

            List<HotelReservationSystem.Reservation> reservations = hotel.reservations();
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < reservations.size(); i++) {
                if (i > 0) json.append(',');
                json.append(reservationJson(reservations.get(i)));
            }
            json.append(']');
            sendJson(exchange, 200, json.toString());
            return;
        }

        if (method.equals("POST")) {
            try {
                Map<String, String> form = readForm(exchange);
                String roomId = param(form, "roomId", "room");
                String guestName = param(form, "guestName", "name");
                String email = param(form, "email", "guestEmail");
                LocalDate checkIn = parseDate(param(form, "checkIn", "check-in"), "checkIn");
                LocalDate checkOut = parseDate(param(form, "checkOut", "check-out"), "checkOut");
                int guests = parsePositiveInt(param(form, "guests", "guestCount"), 1, "guests");
                String paymentMethod = param(form, "paymentMethod", "payment");

                HotelReservationSystem.Reservation reservation = hotel.createReservation(
                    roomId, guestName, email, checkIn, checkOut, guests, paymentMethod
                );
                sendJson(exchange, 201, reservationJson(reservation));
            } catch (HotelReservationSystem.ReservationException | IllegalArgumentException | DateTimeParseException e) {
                sendJson(exchange, 400, errorJson(message(e, "Couldn’t create reservation.")));
            }
            return;
        }

        if (method.equals("DELETE")) {
            handleCancellation(exchange);
            return;
        }

        exchange.getResponseHeaders().set("Allow", "GET, POST, DELETE");
        sendText(exchange, 405, "Method not allowed");
    }

    private void handleCancelAlias(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendText(exchange, 405, "Method not allowed");
            return;
        }
        handleCancellation(exchange);
    }

    private void handleCancellation(HttpExchange exchange) throws IOException {
        try {
            Map<String, String> form = readForm(exchange);
            Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
            String id = param(form, "id", "reservationId");
            if (id.isBlank()) id = param(params, "id", "reservationId");
            if (id.isBlank()) {
                String path = exchange.getRequestURI().getPath();
                if (path.contains("/bookings/")) id = path.substring(path.lastIndexOf('/') + 1).replace("cancel", "").replace(":", "");
            }
            HotelReservationSystem.Reservation cancelled = hotel.cancelReservation(id.trim());
            sendJson(exchange, 200, reservationJson(cancelled));
        } catch (HotelReservationSystem.ReservationException e) {
            sendJson(exchange, 400, errorJson(e.getMessage()));
        }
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
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private String roomJson(HotelReservationSystem.Room room, Boolean available) {
        String json = "{"
            + "\"id\":" + jsonString(room.id()) + ","
            + "\"roomId\":" + jsonString(room.id()) + ","
            + "\"number\":" + jsonString(room.number()) + ","
            + "\"category\":" + jsonString(room.category().label()) + ","
            + "\"floor\":" + room.floor() + ","
            + "\"capacity\":" + room.capacity() + ","
            + "\"pricePerNight\":" + room.pricePerNight() + ","
            + "\"description\":" + jsonString(room.description());
        if (available != null) json += ",\"available\":" + available;
        return json + "}";
    }

    private String reservationJson(HotelReservationSystem.Reservation reservation) {
        HotelReservationSystem.Room room = hotel.room(reservation.roomId()).orElse(null);
        String roomNumber = room == null ? "" : room.number();
        String roomCategory = room == null ? "" : room.category().label();
        return "{"
            + "\"id\":" + jsonString(reservation.id()) + ","
            + "\"reservationId\":" + jsonString(reservation.id()) + ","
            + "\"roomId\":" + jsonString(reservation.roomId()) + ","
            + "\"roomNumber\":" + jsonString(roomNumber) + ","
            + "\"roomCategory\":" + jsonString(roomCategory) + ","
            + "\"guestName\":" + jsonString(reservation.guestName()) + ","
            + "\"email\":" + jsonString(reservation.email()) + ","
            + "\"checkIn\":" + jsonString(reservation.checkIn().toString()) + ","
            + "\"checkOut\":" + jsonString(reservation.checkOut().toString()) + ","
            + "\"nights\":" + reservation.nights() + ","
            + "\"guests\":" + reservation.guests() + ","
            + "\"paymentMethod\":" + jsonString(reservation.paymentMethod()) + ","
            + "\"paymentSimulated\":" + reservation.paymentSimulated() + ","
            + "\"total\":" + reservation.total() + ","
            + "\"status\":" + jsonString(reservation.status().name()) + ","
            + "\"createdAt\":" + jsonString(reservation.createdAt().toString())
            + "}";
    }

    private static String param(Map<String, String> params, String preferred, String alternate) {
        String value = params.get(preferred);
        if (value == null || value.isBlank()) value = params.get(alternate);
        return value == null ? "" : value.trim();
    }

    private static LocalDate parseDate(String value, String fieldName) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Choose " + fieldName + ".");
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(fieldName + " must use YYYY-MM-DD.");
        }
    }

    private static int parsePositiveInt(String value, int defaultValue, String fieldName) {
        if (value == null || value.isBlank()) return defaultValue;
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed < 1) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldName + " must be a positive whole number.");
        }
    }

    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) throw new IllegalArgumentException("Request is too large.");
        return parseForm(new String(bytes, StandardCharsets.UTF_8));
    }

    public static Map<String, String> parseForm(String body) {
        Map<String, String> values = new HashMap<>();
        if (body == null || body.isBlank()) return values;
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) continue;
            String[] pieces = pair.split("=", 2);
            String key = URLDecoder.decode(pieces[0], StandardCharsets.UTF_8);
            String value = pieces.length == 2 ? URLDecoder.decode(pieces[1], StandardCharsets.UTF_8) : "";
            values.put(key, value);
        }
        return values;
    }

    private static String message(Exception e, String fallback) {
        return e.getMessage() == null || e.getMessage().isBlank() ? fallback : e.getMessage();
    }

    private static String errorJson(String message) { return "{\"error\":" + jsonString(message) + "}"; }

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

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }

    public static void main(String[] args) throws IOException {
        Path rootDirectory = Path.of("").toAbsolutePath();
        int port = 8002;
        String portValue = System.getenv("PORT");
        if (portValue != null && !portValue.isBlank()) {
            try { port = Integer.parseInt(portValue); }
            catch (NumberFormatException e) { System.err.println("Invalid PORT; using 8002."); }
        }
        new HotelReservationServer(rootDirectory, rootDirectory.resolve("data").resolve("reservations.csv"), port).start();
    }
}
