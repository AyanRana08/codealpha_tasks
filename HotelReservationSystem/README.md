# Hotel Reservation System

A **Java + HTML + CSS + JavaScript** hotel reservation web application with animated UI, OOP models, search, booking, cancellation, room categories, payment simulation, booking details, availability checks, and **CSV file persistence**.

## Requirements

- Java JDK **17 or newer**
- No external Java packages or frontend packages

## Run

### Windows

Double-click `start.bat`, or run:

```powershell
cd HotelReservationSystem
.\start.ps1
```

### macOS / Linux

```sh
cd HotelReservationSystem
chmod +x start.sh
./start.sh
```

Open `http://localhost:8002`.

## Choose a port

```powershell
$env:PORT = "8004"
.\start.ps1
```

Open `http://localhost:8004`.

## What it does

### Room search

- Check-in and check-out dates
- Number of guests
- Category filter: **Standard**, **Deluxe**, **Suite**, or all categories
- Text search by room number, ID, category, or description
- Capacity checks
- Availability checks for overlapping reservations
- Sort available rooms by price
- Nine sample hotel rooms across three categories

### Booking

- Guest name
- Email
- Stay dates
- Number of guests
- Room selection
- Room category and price
- Confirmation ID
- Total calculated from number of nights × nightly rate
- **Payment simulation**: choose simulated card, simulated PayPal, or pay at hotel
- No real payment details or transaction
- Booking details view
- Booking search
- Booking cancellation
- Cancellation releases room availability

### Room categories and rates

| Category | Example rooms | Capacity | Nightly rate examples |
| --- | --- | --- | --- |
| Standard | 101, 102, 103 | 2 | $115–$120 |
| Deluxe | 201, 202, 203 | 3–4 | $190–$215 |
| Suite | 301, 302, 303 | 4–6 | $320–$450 |

### Persistence

Reservations are stored in `data/reservations.csv`. Data survives server restarts. Writes use a temporary file and replacement. Room inventory is defined in Java; availability is derived from active reservations and stay dates.

CSV columns:

```text
id,roomId,guestName,email,checkIn,checkOut,guests,paymentMethod,paymentSimulated,total,status,createdAt
```

Cancelled reservations remain in booking details with `CANCELLED` status. They no longer block room availability.

### Animated interface

- Original art-inspired animated hotel scene
- Animated window lights and moon
- Page-load reveal
- Room result arrivals
- Booking panel reveal
- Button and hover motion
- Booking confirmation
- Responsive mobile layout
- Keyboard focus
- Reduced-motion support
- Safe DOM rendering for guest and room content

## HTTP API

### Rooms and search

- `GET /api/rooms`
- `GET /api/rooms/available?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=1&category=Standard&query=...`
- `GET /api/search?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=1&category=Deluxe&query=...`
- `GET /api/rooms/available?check-in=YYYY-MM-DD&check-out=YYYY-MM-DD`

### Bookings

`POST /api/bookings` using `application/x-www-form-urlencoded`:

```text
roomId=DLX-201
guestName=Maya Chen
email=maya@example.com
checkIn=2026-12-12
checkOut=2026-12-14
guests=2
paymentMethod=simulated-card
```

- `GET /api/bookings`
- `GET /api/bookings?id=RES-XXXXXXXX`
- `GET /api/bookings/RES-XXXXXXXX`
- `GET /api/reservations`
- `POST /api/cancel` with `id=RES-XXXXXXXX`
- `DELETE /api/bookings?id=RES-XXXXXXXX`
- `GET /api/health`

## Requirement mapping

- **Java-based object-oriented project:** `HotelReservationSystem`, `Room`, `Reservation`, `RoomCategory`, `ReservationStatus`, `ReservationException`
- **Search:** `searchRooms`
- **Book:** `createReservation`
- **Cancel:** `cancelReservation`
- **Manage rooms / bookings:** web UI and APIs
- **Room categorization:** Standard, Deluxe, Suite
- **Payment simulation:** `paymentSimulated`, `paymentMethod`; no real charging
- **Booking details view:** per-reservation cards, search, CSV records, API
- **Availability:** overlap checks; cancelled reservations don’t block
- **Database or File I/O:** CSV persistence in `data/reservations.csv`
- **GUI or web interface:** animated browser GUI served by Java `HttpServer`

## Notes for later refinement

- Real payment processing is intentionally not included.
- Check-in dates aren’t restricted to future dates in this first version.
- Availability is checked when searching and again when booking.
- Concurrent bookings are synchronized per server instance.
- Multiple separate server instances sharing one CSV would need file locking.
- No pushes or external services are used.
