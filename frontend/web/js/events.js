// ==================== events.js ====================
// Phase 6: the Events page — the island's cleanups in one column.
//
// Thin client rules hold throughout:
//   * Seats (12/20) come from /api/events, never counted here.
//   * Join errors (full, duplicate) are Java's and shown verbatim.
//   * The trash logger sends Type + Weight and echoes the points/level/badge
//     Java returns — it never computes 4.5 kg = 45 pts itself.
//   * Create and report are organizer-only *in presentation*; the backend
//     remains the authority (a non-organizer simply never sees the buttons,
//     and Java would refuse them anyway).

"use strict";

KOB.eventsView = (function () {

  var events = [];
  var pickPoint = null;
  var busy = false;

  var el = {};

  // ---------- small helpers ----------

  function showPageError(message) {
    el.pageError.textContent = message;
    el.pageError.hidden = message === "";
  }

  function showFormError(message) {
    el.formError.textContent = message;
    el.formError.hidden = message === "";
  }

  function showLogError(message) {
    el.logError.textContent = message;
    el.logError.hidden = message === "";
  }

  function dateLabel(text) {
    var date = new Date(text + "T00:00:00");
    if (isNaN(date.getTime())) { return text; }
    return new Intl.DateTimeFormat(undefined,
      { weekday: "short", day: "numeric", month: "short" }).format(date);
  }

  function number(value) {
    var n = parseFloat(value);
    return isFinite(n) ? n : 0;
  }

  // ---------- loading ----------

  // /api/events lines: EventID|Title|Category|Date|MaxCap|Count|P1,P2|lat|lng
  function readEvents(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      if (f.length < 9) { return; }
      var cap = parseInt(f[4], 10) || 0;
      var count = parseInt(f[5], 10) || 0;
      var seatsLeft = cap - count;
      out.push({
        id: f[0],
        title: f[1] || "Cleanup event",
        category: f[2] || "",
        date: f[3] || "",
        cap: cap,
        count: count,
        seatsLeft: seatsLeft,
        // Field 7 is Java's participant list ("U001,U002" or "NONE"). It is
        // the only honest way to know whether this volunteer already joined.
        participants: (f[6] || "").trim(),
        lat: number(f[7]),
        lng: number(f[8])
      });
    });
    // Soonest first: the next cleanup a person can still join leads the page.
    out.sort(function (a, b) { return a.date < b.date ? -1 : 1; });
    return out;
  }

  // Whether the signed-in volunteer is on Java's participant list already.
  function hasJoined(event) {
    var ids = (event.participants || "").toUpperCase();
    var me = (KOB.session.userId || "").toUpperCase();
    if (me === "" || ids === "" || ids === "NONE") { return false; }
    return ids.split(",").some(function (id) { return id.trim() === me; });
  }

  // One card: title, day, the plan, the seat count set in the serif voice,
  // and one primary action — Join, "You have joined", or "Event is full"
  // when Java says so.
  function eventCard(event) {
    var card = document.createElement("article");
    card.className = "event";
    card.id = "event-" + event.id;

    var title = document.createElement("h3");
    title.textContent = event.title;
    card.appendChild(title);

    var day = document.createElement("p");
    day.className = "event-day";
    day.textContent = dateLabel(event.date) + " · " + event.category;
    card.appendChild(day);

    if (event.lat !== 0 || event.lng !== 0) {
      var where = document.createElement("a");
      where.className = "event-map link";
      where.href = "#map";
      where.textContent = "See the meeting point on the map";
      where.addEventListener("click", function () {
        if (KOB.pages.map && KOB.pages.map.showEvent) {
          KOB.pages.map.showEvent(event.id);
        }
      });
      card.appendChild(where);
    }

    var seatRow = document.createElement("div");
    seatRow.className = "event-seats";

    var seatCount = document.createElement("p");
    seatCount.className = "seat-count";
    var count = document.createElement("strong");
    count.textContent = event.count + " / " + event.cap;
    seatCount.appendChild(count);
    seatCount.appendChild(document.createTextNode(" volunteers joined"));
    seatRow.appendChild(seatCount);

    var note = document.createElement("p");
    note.className = "seat-note";
    note.textContent = event.seatsLeft <= 0
      ? "Java reported this event as full."
      : event.seatsLeft === 1
        ? "One place left"
        : event.seatsLeft + " places left";
    if (event.seatsLeft <= 0) { note.classList.add("is-full"); }
    seatRow.appendChild(note);

    var joined = hasJoined(event);

    var join = document.createElement("button");
    join.className = "btn primary";
    join.type = "button";
    join.textContent = "Join this cleanup";
    join.addEventListener("click", function () { joinEvent(event, join); });
    if (joined) {
      // Java already lists this volunteer. The backend has no leave/unjoin
      // endpoint (API_CONTRACT.md, ApiServer.route), so a second click could
      // only be refused — the card shows the state instead of a dead button.
      join.disabled = true;
      join.textContent = "You have joined";
      join.title = "Joining twice is not possible, and leaving is not available yet.";
    } else if (event.seatsLeft <= 0) {
      // Java's EventFullException is the rule; with nothing left to join the
      // card says so plainly instead of offering a refused click.
      join.hidden = true;
    }
    seatRow.appendChild(join);

    card.appendChild(seatRow);

    if (joined) {
      var why = document.createElement("p");
      why.className = "event-joined";
      why.textContent = "You are on this cleanup's list — leaving a cleanup isn't available yet.";
      card.appendChild(why);
    }
    return card;
  }

  function render() {
    el.list.textContent = "";
    if (events.length === 0) {
      el.empty.hidden = false;
      return;
    }
    el.empty.hidden = true;
    events.forEach(function (event) {
      el.list.appendChild(eventCard(event));
    });
  }

  function load() {
    return KOB.api.events().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) {
        showPageError(KOB.errorMessage(reply));
        el.empty.hidden = true;
        return;
      }
      showPageError("");
      events = readEvents(reply);
      render();
    });
  }

  // Refreshing a single card keeps the person's place on the page.
  function refreshCard(eventId) {
    return KOB.api.events().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) { return; }
      events = readEvents(reply);
      var existing = document.getElementById("event-" + eventId);
      var updated = null;
      events.forEach(function (event) {
        if (event.id === eventId) { updated = event; }
      });
      if (!existing || !updated) { render(); return; }
      var fresh = eventCard(updated);
      existing.replaceWith(fresh);
    });
  }

  // ---------- joining ----------

  function joinEvent(event, button) {
    if (busy) { return; }
    busy = true;
    button.disabled = true;
    button.textContent = "Joining…";

    KOB.api.joinEvent(KOB.session.token, event.id).then(function (reply) {
      busy = false;
      if (!KOB.isOk(reply)) {
        button.disabled = false;
        button.textContent = "Join this cleanup";
        var message = KOB.errorMessage(reply);
        // Joined from another tab or another session: show the true state
        // rather than leaving a button that can only repeat the error.
        if (/already joined/i.test(message)) {
          refreshCard(event.id);
          return;
        }
        // Java's own words: "Event is already full!"
        joinFailed(button, message);
        return;
      }
      refreshCard(event.id);
      // +20 JOIN_EVENT may have moved the points; re-read them from Java.
      KOB.session.refresh().then(KOB.renderUser);
    });
  }

  // Small feedback without alert boxes: a short line under the card.
  function joinFailed(button, message) {
    var card = button.closest(".event");
    var line = document.createElement("p");
    line.className = "event-problem";
    line.textContent = message;
    card.appendChild(line);
    setTimeout(function () { line.remove(); }, 6000);
  }

  // ---------- trash logger ----------

  function logTrash() {
    if (busy) { return; }
    showLogError("");

    var weight = el.logWeight.value.trim();
    if (weight === "") {
      showLogError("Type how many kilograms you collected.");
      return;
    }
    var event = el.logEvent.value;
    if (!event) {
      showLogError("Pick the cleanup you logged this bag from.");
      return;
    }

    busy = true;
    el.logSend.disabled = true;
    el.logSend.textContent = "Logging…";

    KOB.api.logTrash(KOB.session.token, event, el.logType.value, weight)
      .then(function (reply) {
        busy = false;
        el.logSend.disabled = false;
        el.logSend.textContent = "Log collected trash";
        if (!KOB.isOk(reply)) {
          showLogError(KOB.errorMessage(reply));
          return;
        }
        var f = KOB.fields(reply);
        // Java's arithmetic, echoed: OK|45|Level 1|Bali Scout
        el.logGain.textContent = f[1] + " points";
        el.logMeta.textContent = "· " + (f[2] || "") + " · " + (f[3] || "");
        el.logGainBox.hidden = false;
        KOB.session.refresh().then(KOB.renderUser);
      });
  }

  // ---------- create event (organizer) ----------

  function openCreate() {
    pickPoint = null;
    el.formTitle.value = "";
    el.formDate.value = "";
    el.formCap.value = "";
    el.formWhere.textContent = "No place picked — the event is placed by its title only.";
    showFormError("");
    el.formSheet.hidden = false;
  }

  function closeCreate() {
    el.formSheet.hidden = true;
  }

  function pickOnMap() {
    if (KOB.pages.map && KOB.pages.map.pickForCreate) {
      KOB.pages.map.pickForCreate(function (point) {
        pickPoint = point;
        el.formWhere.textContent = "Pin at " + point.lat.toFixed(5) + ", " + point.lng.toFixed(5);
        // Back to the form with the pin remembered.
        el.formSheet.hidden = false;
        location.hash = "#events";
        KOB.showTab("events");
      });
    }
    // The sheet closes so the person can see the map they are choosing on.
    el.formSheet.hidden = true;
    location.hash = "#map";
    KOB.showTab("map");
  }

  function submitCreate() {
    if (busy) { return; }
    // No local validation: Java replies with the exact reason
    // (blank title, non-numeric capacity) and it is shown verbatim.
    var title = el.formTitle.value.trim();
    var date = el.formDate.value;
    var cap = el.formCap.value.trim();

    busy = true;
    el.formSend.disabled = true;
    el.formSend.textContent = "Creating…";

    var category = "General";
    var point = pickPoint ? { lat: pickPoint.lat, lng: pickPoint.lng } : null;
    KOB.api.createEvent(KOB.session.token, title, category, date, cap, point)
      .then(function (reply) {
        busy = false;
        el.formSend.disabled = false;
        el.formSend.textContent = "Create cleanup";
        if (!KOB.isOk(reply)) {
          showFormError(KOB.errorMessage(reply));
          return;
        }
        closeCreate();
        load().then(function () {
          var fresh = document.getElementById("event-" + (KOB.fields(reply)[1] || ""));
          if (fresh && fresh.scrollIntoView) { fresh.scrollIntoView({ block: "center" }); }
        });
        // +50 HOST_EVENT for the organizer; re-read from Java.
        KOB.session.refresh().then(KOB.renderUser);
      });
  }

  // ---------- impact report (organizer) ----------

  function generateReport() {
    if (busy) { return; }
    busy = true;
    el.reportSend.disabled = true;
    el.reportSend.textContent = "Gathering…";

    KOB.api.report(KOB.session.token).then(function (reply) {
      busy = false;
      el.reportSend.disabled = false;
      el.reportSend.textContent = "Generate impact report";
      if (!KOB.isOk(reply)) {
        el.reportBody.hidden = true;
        showFormError(KOB.errorMessage(reply));
        return;
      }
      // OK|Total trash collected: 4.5 kg|Cleaned spots: 1|Top volunteer: …
      // The field separator is a line separator in the report itself.
      var lines = KOB.fields(reply).slice(1).join("|").split("|");
      el.reportBody.textContent = "";
      lines.forEach(function (line) {
        var row = document.createElement("p");
        row.textContent = line;
        el.reportBody.appendChild(row);
      });
      el.reportBody.hidden = false;
    });
  }

  // ---------- setup ----------

  function fillEventSelect() {
    if (!el.logEvent) { return; }
    var previous = el.logEvent.value;
    el.logEvent.textContent = "";
    events.forEach(function (event) {
      var option = document.createElement("option");
      option.value = event.id;
      option.textContent = event.title + " · " + dateLabel(event.date);
      el.logEvent.appendChild(option);
    });
    if (previous) { el.logEvent.value = previous; }
  }

  function start() {
    fillEventSelect();
    return load().then(fillEventSelect);
  }

  function collect() {
    el = {
      list: document.getElementById("events-list"),
      empty: document.getElementById("events-empty"),
      pageError: document.getElementById("events-error"),
      logEvent: document.getElementById("log-event"),
      logType: document.getElementById("log-type"),
      logWeight: document.getElementById("log-weight"),
      logSend: document.getElementById("log-send"),
      logGainBox: document.getElementById("log-gain"),
      logGain: document.getElementById("log-gain-points"),
      logMeta: document.getElementById("log-gain-meta"),
      logError: document.getElementById("log-error"),
      formSheet: document.getElementById("create-sheet"),
      formTitle: document.getElementById("create-title"),
      formDate: document.getElementById("create-date"),
      formCap: document.getElementById("create-cap"),
      formWhere: document.getElementById("create-where"),
      formSend: document.getElementById("create-send"),
      formError: document.getElementById("create-error"),
      reportSend: document.getElementById("impact-send"),
      reportBody: document.getElementById("impact-body")
    };

    el.logSend.addEventListener("click", logTrash);
    el.logWeight.addEventListener("keydown", function (e) {
      if (e.key === "Enter") { e.preventDefault(); logTrash(); }
    });

    document.getElementById("create-open").addEventListener("click", openCreate);
    document.getElementById("create-close").addEventListener("click", closeCreate);
    el.formSend.addEventListener("click", submitCreate);
    document.getElementById("create-pick").addEventListener("click", pickOnMap);

    el.reportSend.addEventListener("click", generateReport);
  }

  document.addEventListener("DOMContentLoaded", collect);

  KOB.pages.events = { onShow: start };

  return {
    reload: load
  };
})();
