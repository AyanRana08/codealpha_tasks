"use strict";

const roomSearchForm = document.querySelector("#room-search-form");
const checkInInput = document.querySelector("#check-in");
const checkOutInput = document.querySelector("#check-out");
const guestsInput = document.querySelector("#guests");
const categoryInput = document.querySelector("#category");
const queryInput = document.querySelector("#query");
const searchMessage = document.querySelector("#search-message");
const roomResults = document.querySelector("#room-results");
const roomCount = document.querySelector("#room-count");

const bookingPanel = document.querySelector("#booking-panel");
const bookingForm = document.querySelector("#booking-form");
const roomIdInput = document.querySelector("#room-id");
const guestNameInput = document.querySelector("#guest-name");
const emailInput = document.querySelector("#email");
const bookingCheckInInput = document.querySelector("#booking-check-in");
const bookingCheckOutInput = document.querySelector("#booking-check-out");
const bookingGuestsInput = document.querySelector("#booking-guests");
const paymentMethodInput = document.querySelector("#payment-method");
const selectedRoom = document.querySelector("#selected-room");
const bookingMessage = document.querySelector("#booking-message");
const cancelBookingFormButton = document.querySelector("#cancel-booking-form");

const reservationList = document.querySelector("#reservation-list");
const reservationCount = document.querySelector("#reservation-count");
const reservationSearch = document.querySelector("#reservation-search");
const refreshReservationsButton = document.querySelector("#refresh-reservations");

let reservationsCache = [];

const moneyFormatter = new Intl.NumberFormat(undefined, { style: "currency", currency: "USD" });

function element(tagName, className, text) {
  const node = document.createElement(tagName);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function appendEmpty(container, title, message) {
  const empty = element("div", "empty-state");
  empty.append(element("h3", "", title), element("p", "", message));
  container.replaceChildren(empty);
}

function formatMoney(value) {
  return moneyFormatter.format(Number(value) || 0);
}

function localDateValue(date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function addDays(date, days) {
  const copy = new Date(date);
  copy.setDate(copy.getDate() + days);
  return copy;
}

function setInitialDates() {
  const today = new Date();
  checkInInput.value = localDateValue(addDays(today, 1));
  checkOutInput.value = localDateValue(addDays(today, 2));
}

function validateDates(checkIn, checkOut) {
  if (!checkIn || !checkOut) throw new Error("Choose check-in and check-out dates.");
  if (checkOut <= checkIn) throw new Error("Check-out must be after check-in.");
}

function categoryBadge(category) {
  const normalized = String(category || "").toLowerCase();
  const badge = element("span", `badge badge-category badge-${normalized}`, category || "Room");
  return badge;
}

function renderRooms(rooms) {
  roomResults.replaceChildren();

  if (!rooms.length) {
    appendEmpty(roomResults, "No matching available rooms", "Try different dates, fewer guests, another category, or a broader search.");
    roomCount.textContent = "0 rooms";
    return;
  }

  roomCount.textContent = `${rooms.length} ${rooms.length === 1 ? "room" : "rooms"}`;

  for (const room of rooms) {
    const article = element("article", "room-card");
    const main = element("div", "room-card-main");

    const title = element("div", "room-title");
    title.append(element("h3", "", `Room ${room.number}`), categoryBadge(room.category));
    main.append(title);

    main.append(element("p", "room-description", room.description));

    const facts = element("p", "room-facts");
    facts.append(
      element("span", "", `Floor ${room.floor}`),
      element("span", "", `${room.capacity} guests max`),
      element("span", "", `Room ID ${room.id}`)
    );
    main.append(facts);

    const price = element("p", "price");
    price.append(document.createTextNode(formatMoney(room.pricePerNight)));
    const perNight = element("small", "", " per night");
    price.append(perNight);
    main.append(price);

    const bookButton = element("button", "room-action", "Book room");
    bookButton.type = "button";
    bookButton.addEventListener("click", () => openBooking(room));

    article.append(main, bookButton);
    roomResults.append(article);
  }
}

function openBooking(room) {
  roomIdInput.value = room.id;
  bookingCheckInInput.value = checkInInput.value;
  bookingCheckOutInput.value = checkOutInput.value;
  bookingGuestsInput.value = guestsInput.value;
  bookingGuestsInput.max = String(room.capacity);
  selectedRoom.textContent = `Room ${room.number}; ${room.category}; ${formatMoney(room.pricePerNight)} per night; ${room.capacity} guests maximum.`;
  bookingMessage.textContent = "";
  bookingPanel.hidden = false;
  bookingPanel.scrollIntoView({ behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth", block: "start" });
  guestNameInput.focus();
}

async function readJson(response) {
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || `Request failed (${response.status})`);
  return data;
}

async function searchRooms() {
  searchMessage.textContent = "";

  try {
    validateDates(checkInInput.value, checkOutInput.value);
    const params = new URLSearchParams({
      checkIn: checkInInput.value,
      checkOut: checkOutInput.value,
      guests: guestsInput.value || "1",
      category: categoryInput.value,
      query: queryInput.value,
    });
    const response = await fetch(`/api/rooms/available?${params}`);
    const rooms = await readJson(response);
    renderRooms(rooms);
  } catch (error) {
    const message = error instanceof Error ? error.message : "Couldn’t search rooms.";
    searchMessage.textContent = message;
    appendEmpty(roomResults, "Can’t show rooms", message);
    roomCount.textContent = "Search needs attention";
  }
}

roomSearchForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  await searchRooms();
});

checkInInput.addEventListener("change", () => {
  if (checkInInput.value && checkOutInput.value <= checkInInput.value) {
    checkOutInput.value = localDateValue(addDays(new Date(`${checkInInput.value}T00:00:00`), 1));
  }
});

bookingForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  bookingMessage.textContent = "";

  try {
    validateDates(bookingCheckInInput.value, bookingCheckOutInput.value);
    const formData = new FormData(bookingForm);
    const body = new URLSearchParams(formData);
    const response = await fetch("/api/bookings", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body,
    });
    const reservation = await readJson(response);

    bookingMessage.textContent = `Booked. Confirmation ${reservation.id}; total ${formatMoney(reservation.total)}; payment simulated.`;
    bookingForm.reset();
    roomIdInput.value = "";
    paymentMethodInput.value = "simulated-card";
    bookingPanel.hidden = true;
    await Promise.all([searchRooms(), loadReservations()]);
    document.querySelector("#reservations-title")?.scrollIntoView({ block: "start" });
  } catch (error) {
    bookingMessage.textContent = error instanceof Error ? error.message : "Couldn’t create reservation.";
  }
});

cancelBookingFormButton.addEventListener("click", () => {
  bookingPanel.hidden = true;
  bookingMessage.textContent = "";
});

function renderReservations() {
  const query = reservationSearch.value.trim().toLocaleLowerCase();
  const filtered = reservationsCache.filter((reservation) => {
    if (!query) return true;
    const searchable = [
      reservation.id,
      reservation.roomNumber,
      reservation.roomCategory,
      reservation.guestName,
      reservation.email,
      reservation.status,
      reservation.paymentMethod,
    ].join(" ").toLocaleLowerCase();
    return searchable.includes(query);
  });

  reservationList.replaceChildren();
  if (reservationsCache.length === 0) {
    appendEmpty(reservationList, "No bookings yet", "Search for a room and create a reservation. Booking details will appear here.");
  } else if (filtered.length === 0) {
    appendEmpty(reservationList, "No matching bookings", "Try another name, room, ID, category, or status.");
  } else {
    for (const reservation of filtered) reservationList.append(renderReservation(reservation));
  }

  const total = reservationsCache.length;
  const matching = filtered.length;
  reservationCount.textContent = total === 0
    ? "No reservations yet."
    : query
      ? `${matching} of ${total} ${total === 1 ? "reservation" : "reservations"}`
      : `${total} ${total === 1 ? "reservation" : "reservations"}`;
}

function renderReservation(reservation) {
  const isCancelled = reservation.status === "CANCELLED";
  const article = element("article", `reservation-card${isCancelled ? " cancelled" : ""}`);

  const header = element("div", "reservation-heading");
  const title = element("div");
  const roomTitle = reservation.roomNumber
    ? `Room ${reservation.roomNumber}${reservation.roomCategory ? ` ${reservation.roomCategory}` : ""}`
    : reservation.roomId;
  title.append(element("h3", "", roomTitle), element("p", "reservation-id", reservation.id));

  const statusBadge = element(
    "span",
    `badge ${isCancelled ? "badge-cancelled" : "badge-booked"}`,
    isCancelled ? "Cancelled" : "Booked"
  );
  header.append(title, statusBadge);
  article.append(header);

  const details = document.createElement("dl");
  details.className = "reservation-details";
  const rows = [
    ["Guest", reservation.guestName],
    ["Email", reservation.email],
    ["Check-in", reservation.checkIn],
    ["Check-out", reservation.checkOut],
    ["Nights", reservation.nights],
    ["Guests", reservation.guests],
    ["Room ID", reservation.roomId],
    ["Payment method", reservation.paymentMethod],
    ["Payment simulated", reservation.paymentSimulated ? "Yes" : "No"],
    ["Total", formatMoney(reservation.total)],
    ["Created", reservation.createdAt ? reservation.createdAt.replace("T", " ").slice(0, 19) : ""],
  ];

  for (const [label, value] of rows) {
    const wrapper = document.createElement("div");
    wrapper.append(element("dt", "", label), element("dd", "", value ?? ""));
    details.append(wrapper);
  }
  article.append(details);

  if (!isCancelled) {
    const actions = element("div", "reservation-actions");
    const cancelButton = element("button", "danger", "Cancel reservation");
    cancelButton.type = "button";
    cancelButton.addEventListener("click", () => cancelReservation(reservation.id));
    actions.append(cancelButton);
    article.append(actions);
  }

  return article;
}

async function cancelReservation(reservationId) {
  try {
    const body = new URLSearchParams({ id: reservationId });
    const response = await fetch("/api/cancel", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body,
    });
    await readJson(response);
    await Promise.all([loadReservations(), searchRooms()]);
  } catch (error) {
    bookingMessage.textContent = error instanceof Error ? error.message : "Couldn’t cancel reservation.";
    const reservationMessage = document.querySelector("#booking-message");
    if (reservationMessage) reservationMessage.textContent = bookingMessage.textContent;
  }
}

async function loadReservations() {
  try {
    const response = await fetch("/api/bookings");
    reservationsCache = await readJson(response);
    renderReservations();
  } catch (error) {
    reservationsCache = [];
    reservationCount.textContent = "Couldn’t load reservations";
    appendEmpty(reservationList, "Can’t show bookings", error instanceof Error ? error.message : "Check that the Java server is running.");
  }
}

reservationSearch.addEventListener("input", renderReservations);
refreshReservationsButton.addEventListener("click", async () => {
  await Promise.all([loadReservations(), searchRooms()]);
});

async function initialize() {
  setInitialDates();
  await searchRooms();
  await loadReservations();
}

initialize();
