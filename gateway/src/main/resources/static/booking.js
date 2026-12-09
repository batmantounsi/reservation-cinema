(function () {
  "use strict";
  const screeningForm = document.getElementById("screening-form");
  const bookingForm = document.getElementById("booking-form");
  const screeningInput = document.getElementById("screening-id");
  const cardInput = document.getElementById("card-id");
  const seatGrid = document.getElementById("seat-grid");
  const seatEmpty = document.getElementById("seat-empty");
  const seatCount = document.getElementById("seat-count");
  const selectedSeatLabel = document.getElementById("selected-seat");
  const selectedScreening = document.getElementById("selected-screening");
  const bookButton = document.getElementById("book-button");
  const bookButtonLabel = document.getElementById("book-button-label");
  const statusBox = document.getElementById("booking-status");
  let seats = [];
  let selectedSeat = null;
  let loading = false;
  let submitting = false;

  function setStatus(message, kind) {
    statusBox.textContent = message;
    statusBox.className = "status" + (kind ? " status--" + kind : "");
    statusBox.hidden = !message;
  }
  function updateBookingPanel() {
    selectedSeatLabel.textContent = selectedSeat ? selectedSeat.seatLabel : "—";
    selectedScreening.textContent = selectedSeat ? screeningInput.value.trim() : "Sélectionnez une place";
    bookButton.disabled = !(selectedSeat && cardInput.value.trim() && !loading && !submitting);
    bookButtonLabel.textContent = submitting ? "Réservation en cours…" : selectedSeat ? "Confirmer la réservation" : "Choisir une place";
  }
  function stateLabel(state) {
    return state === "AVAILABLE" ? "Disponible" : state === "HELD" ? "En cours de réservation" : state === "SOLD" ? "Réservée" : state;
  }
  function renderSeats() {
    seatGrid.replaceChildren();
    const available = seats.filter(function (seat) { return seat.status === "AVAILABLE"; }).length;
    seatCount.textContent = available + " place" + (available > 1 ? "s" : "") + " disponible" + (available > 1 ? "s" : "");
    if (!seats.length) {
      seatGrid.hidden = true;
      seatEmpty.hidden = false;
      seatEmpty.textContent = "Aucune place n'est enregistrée pour cette séance.";
      return;
    }
    seatGrid.hidden = false;
    seatEmpty.hidden = true;
    seats.forEach(function (seat) {
      const button = document.createElement("button");
      const state = seat.status === "AVAILABLE" ? "available" : seat.status === "HELD" ? "held" : "sold";
      const chosen = Boolean(selectedSeat && selectedSeat.seatLabel === seat.seatLabel);
      button.type = "button";
      button.className = "seat seat--" + state + (chosen ? " seat--selected" : "");
      button.textContent = seat.seatLabel;
      button.disabled = seat.status !== "AVAILABLE" || loading || submitting;
      button.setAttribute("aria-label", seat.seatLabel + ", " + stateLabel(seat.status));
      button.setAttribute("aria-pressed", chosen ? "true" : "false");
      button.addEventListener("click", function () {
        selectedSeat = seat;
        setStatus("", "");
        renderSeats();
        updateBookingPanel();
      });
      seatGrid.appendChild(button);
    });
  }
  async function responseBody(response) {
    try { return await response.json(); } catch (error) { return {}; }
  }
  async function loadSeats(options) {
    options = options || {};
    const id = screeningInput.value.trim();
    if (!id) {
      setStatus("Saisissez l'identifiant de la séance.", "error");
      screeningInput.focus();
      return;
    }
    if (!options.preserveStatus) setStatus("", "");
    loading = true;
    selectedSeat = null;
    seatCount.textContent = "Chargement des places…";
    seatGrid.replaceChildren();
    seatGrid.hidden = true;
    seatEmpty.hidden = false;
    seatEmpty.textContent = "Connexion au service des places…";
    updateBookingPanel();
    try {
      const response = await fetch("/api/v1/screenings/" + encodeURIComponent(id) + "/seats", {
        headers: { "Accept": "application/json" }
      });
      const data = await responseBody(response);
      if (!response.ok) {
        const message = data.error || (response.status === 504
          ? "Le service des places met trop de temps à répondre."
          : response.status === 503
            ? "Le service des places est indisponible."
            : "Impossible de charger les places (" + response.status + ").");
        throw new Error(message);
      }
      seats = (Array.isArray(data) ? data : []).slice().sort(function (a, b) { return a.seatLabel.localeCompare(b.seatLabel, "fr", { numeric: true }); });
      renderSeats();
    } catch (error) {
      seats = [];
      seatGrid.replaceChildren();
      seatGrid.hidden = true;
      seatEmpty.hidden = false;
      seatEmpty.textContent = error.message || "Une erreur est survenue pendant le chargement.";
      seatCount.textContent = "Places indisponibles";
      setStatus(error.message || "Impossible de contacter le service des places.", "error");
    } finally {
      loading = false;
      updateBookingPanel();
      renderSeats();
    }
  }
  screeningForm.addEventListener("submit", function (event) {
    event.preventDefault();
    loadSeats();
  });
  document.getElementById("refresh-seats").addEventListener("click", function () {
    loadSeats();
  });
  cardInput.addEventListener("input", updateBookingPanel);
  document.querySelectorAll("[data-card]").forEach(function (button) {
    button.addEventListener("click", function () {
      cardInput.value = button.getAttribute("data-card");
      cardInput.dispatchEvent(new Event("input", { bubbles: true }));
      cardInput.focus();
    });
  });
  bookingForm.addEventListener("submit", async function (event) {
    event.preventDefault();
    if (!selectedSeat || !cardInput.value.trim() || submitting) return;
    submitting = true;
    setStatus("", "");
    updateBookingPanel();
    renderSeats();
    try {
      const response = await fetch("/api/v1/reservations", {
        method: "POST",
        headers: { "Content-Type": "application/json", "Accept": "application/json" },
        body: JSON.stringify({ screeningId: screeningInput.value.trim(), seatLabel: selectedSeat.seatLabel, cardId: cardInput.value.trim() })
      });
      const data = await responseBody(response);
      if (!response.ok) {
        const message = response.status === 402
          ? "Paiement refusé. Le siège a été libéré; réessayez avec une autre carte."
          : response.status === 409
            ? "Cette place vient d'être réservée. Actualisez la liste."
            : response.status === 504
              ? "Le service des places n'a pas répondu à temps. Réessayez."
              : data.error || "La réservation a échoué (" + response.status + ").";
        setStatus(message, "error");
        if (response.status === 402 || response.status === 409) await loadSeats({ preserveStatus: true });
        return;
      }
      const amount = typeof data.amount === "number" ? data.amount.toFixed(2) : data.amount;
      setStatus("Réservation confirmée · " + (data.seatLabel || selectedSeat.seatLabel) +
        (amount ? " · montant : " + amount : "") + (data.id ? " · référence : " + data.id : ""), "success");
      await loadSeats({ preserveStatus: true });
    } catch (error) {
      setStatus(error.message || "Impossible de joindre le service de réservation.", "error");
    } finally {
      submitting = false;
      updateBookingPanel();
      renderSeats();
    }
  });
  loadSeats();
})();
