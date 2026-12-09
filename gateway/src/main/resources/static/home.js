(function () {
  "use strict";
  const screeningId = "demo-screening";
  const map = document.getElementById("mini-seat-map");
  const message = document.getElementById("map-message");
  const total = document.getElementById("total-count");
  const available = document.getElementById("available-count");
  const heroAvailable = document.getElementById("hero-open");
  const story = document.querySelector(".story");
  const storyCount = document.getElementById("story-count");

  document.getElementById("hero-screening").textContent = screeningId;
  document.getElementById("screening-label").textContent = screeningId.toUpperCase();

  function seatStatusLabel(status) {
    return status === "AVAILABLE" ? "disponible" : status === "HELD" ? "en cours de réservation" : "réservée";
  }

  async function showSeatMap() {
    try {
      const response = await fetch("/api/v1/screenings/" + encodeURIComponent(screeningId) + "/seats", {
        headers: { "Accept": "application/json" }
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.error || "Le plan de salle est indisponible.");
      const seats = (Array.isArray(data) ? data : []).slice().sort(function (a, b) {
        return a.seatLabel.localeCompare(b.seatLabel, "fr", { numeric: true });
      });
      const openCount = seats.filter(function (seat) { return seat.status === "AVAILABLE"; }).length;
      available.textContent = String(openCount);
      heroAvailable.textContent = String(openCount);
      total.textContent = seats.length + " sièges · " + screeningId;
      map.setAttribute("aria-label", seats.length + " sièges, " + openCount + " disponibles");
      map.replaceChildren();
      seats.forEach(function (seat) {
        const marker = document.createElement("span");
        marker.className = "mini-seat mini-seat--" + seat.status.toLowerCase();
        marker.setAttribute("aria-hidden", "true");
        marker.title = seat.seatLabel + " · " + seatStatusLabel(seat.status);
        map.appendChild(marker);
      });
      message.textContent = "Plan synchronisé avec le service des places.";
    } catch (error) {
      available.textContent = "—";
      heroAvailable.textContent = "—";
      total.textContent = "Chargement impossible";
      map.replaceChildren();
      message.textContent = error.message || "Impossible de joindre le service des places.";
    }
  }

  function updateStoryCounter() {
    if (!story || !storyCount) return;
    const rect = story.getBoundingClientRect();
    const progress = Math.max(0, Math.min(1, (window.innerHeight - rect.top) / (window.innerHeight + rect.height)));
    const step = progress < 0.34 ? 1 : progress < 0.68 ? 2 : 3;
    storyCount.textContent = String(step).padStart(2, "0") + " / 03";
  }
  let scrollScheduled = false;
  window.addEventListener("scroll", function () {
    if (scrollScheduled) return;
    scrollScheduled = true;
    window.requestAnimationFrame(function () {
      updateStoryCounter();
      scrollScheduled = false;
    });
  }, { passive: true });

  showSeatMap();
  updateStoryCounter();
})();
