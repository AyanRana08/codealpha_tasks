import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class HotelReservationSystem {
    public enum RoomCategory {
        STANDARD("Standard"),
        DELUXE("Deluxe"),
        SUITE("Suite");

        private final String label;

        RoomCategory(String label) { this.label = label; }
        public String label() { return label; }

        public static Optional<RoomCategory> fromString(String value) {
            if (value == null || value.isBlank()) return Optional.empty();
            String normalized = value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            for (RoomCategory category : values()) {
                if (category.name().equals(normalized) || category.label.toUpperCase(Locale.ROOT).equals(value.trim().toUpperCase(Locale.ROOT))) {
                    return Optional.of(category);
                }
            }
            return Optional.empty();
        }
    }

    public enum ReservationStatus { BOOKED, CANCELLED }

    public record Room(
        String id,
        String number,
        RoomCategory category,
        int floor,
        int capacity,
        double pricePerNight,
        String description
    ) {}

    public record Reservation(
        String id,
        String roomId,
        String guestName,
        String email,
        LocalDate checkIn,
        LocalDate checkOut,
        int guests,
        String paymentMethod,
        boolean paymentSimulated,
        double total,
        ReservationStatus status,
        LocalDateTime createdAt
    ) {
        public long nights() { return ChronoUnit.DAYS.between(checkIn, checkOut); }
        public Reservation cancelled() {
            return new Reservation(id, roomId, guestName, email, checkIn, checkOut, guests, paymentMethod, paymentSimulated, total, ReservationStatus.CANCELLED, createdAt);
        }
    }

    public static final class ReservationException extends Exception {
        public ReservationException(String message) { super(message); }
    }

    private static final List<Room> ROOMS = List.of(
        new Room("STD-101", "101", RoomCategory.STANDARD, 1, 2, 120.0, "Comfortable room with a city view."),
        new Room("STD-102", "102", RoomCategory.STANDARD, 1, 2, 120.0, "Quiet room with workspace and rainfall shower."),
        new Room("STD-103", "103", RoomCategory.STANDARD, 1, 2, 115.0, "Simple comfort with natural light."),
        new Room("DLX-201", "201", RoomCategory.DELUXE, 2, 3, 190.0, "Spacious Deluxe room with lounge seating."),
        new Room("DLX-202", "202", RoomCategory.DELUXE, 2, 3, 205.0, "Deluxe king room with balcony."),
        new Room("DLX-203", "203", RoomCategory.DELUXE, 2, 4, 215.0, "Family-friendly Deluxe room."),
        new Room("STE-301", "301", RoomCategory.SUITE, 3, 4, 320.0, "Separate living area and premium bedding."),
        new Room("STE-302", "302", RoomCategory.SUITE, 3, 5, 380.0, "Executive Suite with panoramic views."),
        new Room("STE-303", "303", RoomCategory.SUITE, 3, 6, 450.0, "Grand Suite with kitchenette and lounge.")
    );

    private static final String CSV_HEADER = "id,roomId,guestName,email,checkIn,checkOut,guests,paymentMethod,paymentSimulated,total,status,createdAt";

    private final Path dataFile;
    private final List<Reservation> reservations = new ArrayList<>();

    public HotelReservationSystem(Path dataFile) {
        this.dataFile = dataFile.toAbsolutePath().normalize();
        load();
    }

    public List<Room> rooms() { return ROOMS; }

    public Optional<Room> room(String roomId) {
        return ROOMS.stream().filter(room -> room.id().equals(roomId)).findFirst();
    }

    public synchronized List<Reservation> reservations() {
        return List.copyOf(reservations);
    }

    public synchronized Optional<Reservation> reservation(String reservationId) {
        return reservations.stream().filter(reservation -> reservation.id().equals(reservationId)).findFirst();
    }

    public synchronized List<Room> searchRooms(
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests,
        RoomCategory category,
        String query
    ) {
        validateStay(checkIn, checkOut);
        int requiredGuests = guests == null ? 1 : guests;
        if (requiredGuests < 1) throw new IllegalArgumentException("Guests must be at least 1.");

        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Room> results = new ArrayList<>();
        for (Room room : ROOMS) {
            if (room.capacity() < requiredGuests) continue;
            if (category != null && room.category() != category) continue;
            if (!normalizedQuery.isEmpty()) {
                String searchable = (room.number() + " " + room.category().label() + " " + room.description() + " " + room.id()).toLowerCase(Locale.ROOT);
                if (!searchable.contains(normalizedQuery)) continue;
            }
            if (isRoomAvailable(room.id(), checkIn, checkOut, null)) results.add(room);
        }
        results.sort(Comparator.comparingDouble(Room::pricePerNight));
        return results;
    }

    public synchronized boolean isRoomAvailable(String roomId, LocalDate checkIn, LocalDate checkOut, String excludingReservationId) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) return false;
        for (Reservation reservation : reservations) {
            if (reservation.status() != ReservationStatus.BOOKED) continue;
            if (!reservation.roomId().equals(roomId)) continue;
            if (excludingReservationId != null && reservation.id().equals(excludingReservationId)) continue;
            boolean overlaps = checkIn.isBefore(reservation.checkOut()) && checkOut.isAfter(reservation.checkIn());
            if (overlaps) return false;
        }
        return true;
    }

    public synchronized Reservation createReservation(
        String roomId,
        String guestName,
        String email,
        LocalDate checkIn,
        LocalDate checkOut,
        int guests,
        String paymentMethod
    ) throws ReservationException {
        if (roomId == null || roomId.isBlank()) throw new ReservationException("Choose a room.");
        Room room = room(roomId).orElseThrow(() -> new ReservationException("That room does not exist."));

        if (guestName == null || guestName.isBlank()) throw new ReservationException("Enter the guest name.");
        if (guestName.trim().length() > 100) throw new ReservationException("Guest name is too long.");
        if (email == null || email.isBlank() || !email.contains("@") || email.length() > 160) {
            throw new ReservationException("Enter a valid email address.");
        }
        if (guests < 1) throw new ReservationException("Guests must be at least 1.");
        if (guests > room.capacity()) throw new ReservationException("This room holds at most " + room.capacity() + " guests.");
        try {
            validateStay(checkIn, checkOut);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        if (!isRoomAvailable(roomId, checkIn, checkOut, null)) {
            throw new ReservationException("That room is already booked for overlapping dates.");
        }

        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        double total = nights * room.pricePerNight();
        String method = paymentMethod == null || paymentMethod.isBlank() ? "simulated-card" : paymentMethod.trim();
        Reservation reservation = new Reservation(
            "RES-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
            room.id(),
            guestName.trim(),
            email.trim(),
            checkIn,
            checkOut,
            guests,
            method,
            true,
            total,
            ReservationStatus.BOOKED,
            LocalDateTime.now()
        );

        reservations.add(reservation);
        reservations.sort(Comparator.comparing(Reservation::checkIn).thenComparing(Reservation::id));
        save();
        return reservation;
    }

    public synchronized Reservation cancelReservation(String reservationId) throws ReservationException {
        if (reservationId == null || reservationId.isBlank()) throw new ReservationException("Provide a reservation ID.");
        for (int i = 0; i < reservations.size(); i++) {
            Reservation reservation = reservations.get(i);
            if (!reservation.id().equals(reservationId)) continue;
            if (reservation.status() == ReservationStatus.CANCELLED) return reservation;
            Reservation cancelled = reservation.cancelled();
            reservations.set(i, cancelled);
            save();
            return cancelled;
        }
        throw new ReservationException("No reservation found with ID " + reservationId + ".");
    }

    private static void validateStay(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) throw new IllegalArgumentException("Choose check-in and check-out dates.");
        if (!checkOut.isAfter(checkIn)) throw new IllegalArgumentException("Check-out must be after check-in.");
    }

    private void load() {
        reservations.clear();
        if (!Files.isRegularFile(dataFile)) return;

        try {
            List<String> lines = Files.readAllLines(dataFile, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) continue;
                if (i == 0 && line.equals(CSV_HEADER)) continue;
                try {
                    List<String> fields = parseCsvLine(line);
                    if (fields.size() != 12) continue;
                    reservations.add(new Reservation(
                        fields.get(0),
                        fields.get(1),
                        fields.get(2),
                        fields.get(3),
                        LocalDate.parse(fields.get(4)),
                        LocalDate.parse(fields.get(5)),
                        Integer.parseInt(fields.get(6)),
                        fields.get(7),
                        Boolean.parseBoolean(fields.get(8)),
                        Double.parseDouble(fields.get(9)),
                        ReservationStatus.valueOf(fields.get(10)),
                        LocalDateTime.parse(fields.get(11))
                    ));
                } catch (Exception ignored) {
                    // Skip malformed rows rather than preventing the hotel system from starting.
                }
            }
            reservations.sort(Comparator.comparing(Reservation::checkIn).thenComparing(Reservation::id));
        } catch (IOException e) {
            System.err.println("Couldn’t read reservations file: " + e.getMessage());
        }
    }

    private void save() {
        try {
            Path parent = dataFile.getParent();
            if (parent != null) Files.createDirectories(parent);

            StringBuilder csv = new StringBuilder(CSV_HEADER).append(System.lineSeparator());
            for (Reservation reservation : reservations) {
                csv.append(csvEscape(reservation.id())).append(',')
                    .append(csvEscape(reservation.roomId())).append(',')
                    .append(csvEscape(reservation.guestName())).append(',')
                    .append(csvEscape(reservation.email())).append(',')
                    .append(reservation.checkIn()).append(',')
                    .append(reservation.checkOut()).append(',')
                    .append(reservation.guests()).append(',')
                    .append(csvEscape(reservation.paymentMethod())).append(',')
                    .append(reservation.paymentSimulated()).append(',')
                    .append(reservation.total()).append(',')
                    .append(reservation.status()).append(',')
                    .append(reservation.createdAt()).append(System.lineSeparator());
            }

            Path temporaryFile = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
            Files.writeString(temporaryFile, csv.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("Couldn’t save reservations: " + e.getMessage());
        }
    }

    public static String csvEscape(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    public static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);
            if (inQuotes) {
                if (character == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(character);
                }
            } else if (character == '"') {
                inQuotes = true;
            } else if (character == ',') {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(character);
            }
        }
        fields.add(field.toString());
        return fields;
    }
}
