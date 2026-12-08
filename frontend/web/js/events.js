// ==================== events.js ====================
// The Events page (Subak redesign): one card per event with its picture,
// regency, day, reward points and seats, plus the organizer's controls.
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
    return new Intl.DateTimeFormat(KOB.i18n.locale(),
      { weekday: "short", day: "numeric", month: "short" }).format(date);
  }

  function number(value) {
    var n = parseFloat(value);
    return isFinite(n) ? n : 0;
  }

  // ---------- loading ----------

  // /api/events lines:
  //   EventID|Title|Category|Date|MaxCap|Count|P1,P2|lat|lng|Points|OrganizerID|Status
  function readEvents(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      if (f.length < 9) { return; }
      var cap = parseInt(f[4], 10) || 0;
      var count = parseInt(f[5], 10) || 0;
      var seatsLeft = cap - count;
      var wide = f.length >= 12;
      var people = String(f[6] || "").toUpperCase().split(",");
      out.push({
        id: f[0],
        title: f[1] || "Cleanup event",
        category: f[2] || "",
        date: f[3] || "",
        cap: cap,
        count: count,
        seatsLeft: seatsLeft,
        lat: number(f[7]),
        lng: number(f[8]),
        points: wide ? parseInt(f[9], 10) || 0 : 0,
        organizer: wide && f[10] !== "NONE" ? f[10] : "",
        completed: wide && f[11] === "COMPLETED",
        joined: people.indexOf(KOB.session.userId.toUpperCase()) !== -1
      });
    });
    // Soonest first: the next cleanup a person can still join leads the page.
    out.sort(function (a, b) { return a.date < b.date ? -1 : 1; });
    return out;
  }

  // True when the signed-in organizer may manage this event: its own
  // organizer, or any organizer for an older event with none recorded.
  // Presentation only - Java checks the same rule and refuses otherwise.
  function canManage(event) {
    return KOB.session.isOrganizer() &&
      (event.organizer === "" || event.organizer.toUpperCase() === KOB.session.userId.toUpperCase());
  }

  function line(className, label, value) {
    var p = document.createElement("p");
    p.className = className;
    if (label) {
      var l = document.createElement("span");
      l.className = "event-label";
      l.textContent = KOB.t(label) + ": ";
      p.appendChild(l);
    }
    p.appendChild(document.createTextNode(value));
    return p;
  }

  // One card: picture, title, where, when, points, seats, and one primary
  // action - Join, or the state Java reported (joined, full, completed).
  function eventCard(event) {
    var card = document.createElement("article");
    card.className = "event" + (event.completed ? " is-completed" : "");
    card.id = "event-" + event.id;

    var art = document.createElement("div");
    art.className = "event-art";
    art.innerHTML = KOB.pixel.scene(event.category);
    card.appendChild(art);

    var body = document.createElement("div");
    body.className = "event-body";

    var title = document.createElement("h3");
    title.textContent = event.title;
    title.setAttribute("translate", "no");
    body.appendChild(title);

    var where = KOB.mapView.regencyOf(event.lat, event.lng, event.title);
    body.appendChild(line("event-line", "Location", where || KOB.t("Meeting point not set")));
    body.appendChild(line("event-line", "Date", KOB.eventDate(event.date) +
      (event.category ? " · " + KOB.t(categoryName(event.category)) : "")));
    body.appendChild(line("event-line event-points", "Available points",
      KOB.t(event.completed ? "{n} pts (paid)" : "{n} pts on completion", { n: event.points })));

    var seats = line("event-line", "Current seats", event.count + "/" + event.cap);
    if (event.seatsLeft <= 0 && !event.completed) {
      var full = document.createElement("span");
      full.className = "seat-full";
      full.textContent = " · " + KOB.t("full");
      seats.appendChild(full);
    }
    body.appendChild(seats);

    if (event.lat !== 0 || event.lng !== 0) {
      var map = document.createElement("a");
      map.className = "event-map link";
      map.href = "#map";
      map.textContent = "See the meeting point on the map";
      map.addEventListener("click", function () {
        if (KOB.pages.map && KOB.pages.map.showEvent) {
          KOB.pages.map.showEvent(event.id);
        }
      });
      body.appendChild(map);
    }

    if (canManage(event)) {
      body.appendChild(organizerControls(event));
    }
    card.appendChild(body);

    var join = document.createElement("button");
    join.className = "join-bar";
    join.type = "button";
    if (event.completed) {
      join.textContent = event.joined ? "Completed · points paid" : "Event completed";
      join.disabled = true;
    } else if (event.joined) {
      join.textContent = "Joined";
      join.disabled = true;
      join.classList.add("is-joined");
    } else if (event.seatsLeft <= 0) {
      // Java's EventFullException is the rule; with nothing left to join the
      // bar says so plainly instead of offering a refused click.
      join.textContent = "Event is full";
      join.disabled = true;
    } else {
      join.textContent = "Join event";
      join.addEventListener("click", function () { joinEvent(event, join); });
    }
    card.appendChild(join);
    return card;
  }

  function categoryName(category) {
    var names = { "CLEANUP": "Clean-up", "FUN RUN": "Fun run",
      "FUNDRAISING": "Fundraising", "AWARENESS": "Awareness" };
    return names[String(category).toUpperCase()] || category;
  }

  // The organizer's two controls on their own event: change the points
  // (until it is completed) and mark it complete (pays every participant).
  function organizerControls(event) {
    var box = document.createElement("div");
    box.className = "org-controls";
    if (event.completed) {
      box.appendChild(line("org-done", "", "You completed this event. Its points were paid."));
      return box;
    }

    var form = document.createElement("form");
    form.className = "points-form";
    form.noValidate = true;
    var label = document.createElement("label");
    label.className = "field";
    var span = document.createElement("span");
    span.className = "field-label";
    span.textContent = "Points (0–200)";
    var input = document.createElement("input");
    input.className = "input";
    input.type = "number";
    input.min = "0";
    input.max = "200";
    input.step = "1";
    input.value = String(event.points);
    input.setAttribute("aria-label", KOB.t("Points for {event}", { event: event.title }));
    label.appendChild(span);
    label.appendChild(input);
    form.appendChild(label);
    var save = document.createElement("button");
    save.className = "btn quiet";
    save.type = "submit";
    save.textContent = "Save points";
    form.appendChild(save);
    form.addEventListener("submit", function (e) {
      e.preventDefault();
      savePoints(event, input, save);
    });
    box.appendChild(form);

    var complete = document.createElement("button");
    complete.className = "btn quiet complete-btn";
    complete.type = "button";
    complete.textContent = "Mark event complete";
    complete.addEventListener("click", function () { confirmComplete(event, complete, box); });
    box.appendChild(complete);
    return box;
  }

  function cardMessage(card, message, ok) {
    var old = card.querySelector(".event-problem");
    if (old) { old.remove(); }
    var p = document.createElement("p");
    p.className = "event-problem" + (ok ? " is-ok" : "");
    p.setAttribute("role", ok ? "status" : "alert");
    p.textContent = message;
    card.querySelector(".event-body").appendChild(p);
    setTimeout(function () { p.remove(); }, 6000);
  }

  function savePoints(event, input, button) {
    if (busy) { return; }
    busy = true;
    button.disabled = true;
    button.textContent = "Saving…";
    KOB.api.setEventPoints(KOB.session.token, event.id, input.value.trim()).then(function (reply) {
      busy = false;
      button.disabled = false;
      button.textContent = "Save points";
      var card = document.getElementById("event-" + event.id);
      if (!KOB.isOk(reply)) {
        if (card) { cardMessage(card, KOB.errorMessage(reply), false); }
        return;
      }
      refreshCard(event.id).then(function () {
        var fresh = document.getElementById("event-" + event.id);
        if (fresh) { cardMessage(fresh, KOB.apiMessage(reply) + ".", true); }
      });
    });
  }

  // Completing pays points and cannot be undone, so it asks once, in place
  // (no browser dialog): the button turns into "Confirm" for a few seconds.
  function confirmComplete(event, button, box) {
    if (busy) { return; }
    if (button.getAttribute("data-armed") !== "yes") {
      button.setAttribute("data-armed", "yes");
      button.textContent = KOB.t(event.count === 1
        ? "Confirm: pay {n} pts to {count} volunteer"
        : "Confirm: pay {n} pts to {count} volunteers", { n: event.points, count: event.count });
      button.classList.add("is-armed");
      setTimeout(function () {
        if (button.isConnected && button.getAttribute("data-armed") === "yes") {
          button.removeAttribute("data-armed");
          button.textContent = "Mark event complete";
          button.classList.remove("is-armed");
        }
      }, 6000);
      return;
    }
    busy = true;
    button.disabled = true;
    button.textContent = "Completing…";
    KOB.api.completeEvent(KOB.session.token, event.id).then(function (reply) {
      busy = false;
      if (!KOB.isOk(reply)) {
        button.disabled = false;
        button.removeAttribute("data-armed");
        button.classList.remove("is-armed");
        button.textContent = "Mark event complete";
        var card = document.getElementById("event-" + event.id);
        if (card) { cardMessage(card, KOB.errorMessage(reply), false); }
        return;
      }
      // OK|Event completed|PaidCount|Points - Java's numbers, echoed.
      var f = KOB.fields(reply);
      refreshCard(event.id).then(function () {
        var fresh = document.getElementById("event-" + event.id);
        if (fresh) {
          cardMessage(fresh, KOB.t(f[2] === "1"
            ? "Completed. {count} volunteer received {n} points."
            : "Completed. {count} volunteers received {n} points.", { count: f[2], n: f[3] }), true);
        }
      });
      KOB.session.refresh().then(KOB.renderUser);
    });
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
        button.textContent = "Join event";
        // Java's own words: "Event is already full!" / "Already joined this event".
        joinFailed(button, KOB.errorMessage(reply));
        return;
      }
      refreshCard(event.id);
      // +20 JOIN_EVENT may have moved the points; re-read them from Java.
      KOB.session.refresh().then(KOB.renderUser);
    });
  }

  // Small feedback without alert boxes: a short line on the card.
  function joinFailed(button, message) {
    var card = button.closest(".event");
    if (card) { cardMessage(card, message, false); }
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
        el.logGain.textContent = KOB.t("{n} points", { n: f[1] });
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
    el.formPoints.value = "";
    el.formCategory.value = "CLEANUP";
    el.formWhere.textContent = "No meeting point picked yet.";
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
        el.formWhere.textContent = KOB.t("Meeting point: {place}", {
          place: (KOB.mapView.regencyOf(point.lat, point.lng) || "Bali") + " (" +
            point.lat.toFixed(4) + ", " + point.lng.toFixed(4) + ")" });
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

    var category = el.formCategory.value;
    var points = el.formPoints.value.trim();
    var point = pickPoint ? { lat: pickPoint.lat, lng: pickPoint.lng } : null;
    KOB.api.createEvent(KOB.session.token, title, category, date, cap, point, points)
      .then(function (reply) {
        busy = false;
        el.formSend.disabled = false;
        el.formSend.textContent = "Add event";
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
        el.reportBody.hidden = false;
        el.reportBody.textContent = KOB.errorMessage(reply);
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
      formPoints: document.getElementById("create-points"),
      formCategory: document.getElementById("create-category"),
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
