// ==================== home.js ====================
// The Today screen: what the island looks like right now, and what the
// signed-in volunteer should do next.
//
// Thin-client rules, as everywhere:
//   * Points, level and badge come from /api/login (KOB.session) and are
//     only echoed. The ring fills with points % 100 because Java's own
//     level rule is (points / 100) + 1 — the client paints the remainder
//     Java already reported, exactly as js/eco.js does.
//   * The counters under the hero are counts of the records Java sent back
//     (spots, events, leaderboard rows). They are never derived from rules.
//   * If an endpoint fails, its counter shows a dash rather than a zero, so
//     a backend that is down never looks like an island with no litter.

"use strict";

KOB.homeView = (function () {

  // The ring's circle: r = 52 inside a 120x120 viewBox.
  var CIRCUMFERENCE = 2 * Math.PI * 52;

  var el = {};

  function byId(id) { return document.getElementById(id); }

  function number(value) {
    var n = parseFloat(value);
    return isFinite(n) ? n : 0;
  }

  function failed(reply) {
    return String(reply).indexOf("ERROR|") === 0;
  }

  // Java stores event dates as yyyy-mm-dd; show them the reader's way.
  function dateLabel(text) {
    var date = new Date(text + "T00:00:00");
    if (isNaN(date.getTime())) { return text; }
    return new Intl.DateTimeFormat(undefined,
      { weekday: "short", day: "numeric", month: "short" }).format(date);
  }

  // ---------- the person ----------

  function renderSession() {
    if (!el.greeting) { return; }
    var s = KOB.session;

    var first = String(s.name || "").trim().split(/\s+/)[0];
    el.greeting.textContent = first ? "Hello, " + first : "Welcome back";

    el.lede.textContent = s.isGov()
      ? "Your queue is on the map. A spot only closes with proof of the cleanup."
      : s.isOrganizer()
        ? "Host a cleanup, then read the island's numbers back as a report."
        : "Every photograph becomes a pin, and every kilogram becomes a point.";

    el.level.textContent = String(s.level || 0);
    el.badge.textContent = s.badge || "\u2014";

    var into = ((s.points % 100) + 100) % 100;
    el.ringFill.style.strokeDashoffset =
      String(CIRCUMFERENCE * (1 - into / 100));
  }

  // ---------- records from Java ----------

  // /api/spots: BIN|SpotID|Area|Desc|Bins|NONE|lat|lng
  //             DIRTY|SpotID|Area|Desc|ReporterID|Status|Photo|lat|lng
  function readSpots(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      if (f[0] === "BIN" && f.length >= 8) {
        out.push({
          kind: "bin",
          area: f[2] || "Unnamed spot",
          note: "Bin spot \u00b7 " + (f[4] || "0") + " bins"
        });
      } else if (f[0] === "DIRTY" && f.length >= 9) {
        var status = String(f[5] || "").toUpperCase();
        out.push({
          kind: status === "CLEANED" ? "clean" : "dirty",
          area: f[2] || "Unnamed spot",
          note: (status === "CLEANED" ? "Cleaned" : "Needs cleaning") +
            " \u00b7 dirty spot"
        });
      }
    });
    return out;
  }

  // /api/events: EventID|Title|Category|Date|MaxCap|Count|P1,P2|lat|lng
  function readEvents(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      if (f.length < 9) { return; }
      out.push({
        id: f[0],
        title: f[1] || "Cleanup",
        category: f[2] || "",
        date: f[3] || "",
        cap: parseInt(f[4], 10) || 0,
        count: parseInt(f[5], 10) || 0
      });
    });
    return out;
  }

  // ---------- the counters ----------

  function setText(node, value) {
    if (node) { node.textContent = String(value); }
  }

  function renderCounters(spotsReply, eventsReply, boardReply) {
    var spots = failed(spotsReply) ? null : readSpots(spotsReply);
    var events = failed(eventsReply) ? null : readEvents(eventsReply);
    var board = failed(boardReply) ? null : KOB.lines(boardReply);

    var dirty = spots === null ? "\u2014"
      : spots.filter(function (s) { return s.kind === "dirty"; }).length;
    var bins = spots === null ? "\u2014"
      : spots.filter(function (s) { return s.kind === "bin"; }).length;
    var openEvents = events === null ? "\u2014" : events.length;
    var volunteers = board === null ? "\u2014" : board.length;

    setText(el.spots, dirty);
    setText(el.bins, bins);
    setText(el.events, openEvents);
    setText(el.volunteers, volunteers);

    setText(el.railSpots, dirty);
    setText(el.railBins, bins);
    setText(el.railEvents, openEvents);

    return { spots: spots, events: events };
  }

  // ---------- the next cleanup ----------

  function renderNext(events) {
    if (!el.next) { return; }
    var open = (events || []).filter(function (e) { return e.cap - e.count > 0; });

    // Soonest first: the next cleanup a person can still join.
    open.sort(function (a, b) { return a.date < b.date ? -1 : 1; });

    if (open.length === 0) {
      el.next.hidden = true;
      if (el.railNext) { el.railNext.hidden = true; }
      return;
    }

    var next = open[0];
    var seatsLeft = next.cap - next.count;

    el.nextTitle.textContent = next.title;
    el.nextMeta.textContent = dateLabel(next.date) +
      (next.category ? " \u00b7 " + next.category : "") +
      " \u00b7 " + seatsLeft + (seatsLeft === 1 ? " place left" : " places left");

    var fill = el.nextMeter ? el.nextMeter.querySelector("i") : null;
    if (fill) {
      var share = next.cap > 0 ? Math.min(100, (next.count / next.cap) * 100) : 0;
      fill.style.width = share + "%";
    }

    el.next.hidden = false;

    if (el.railNext) {
      el.railNext.hidden = false;
      if (el.railNextTitle) { el.railNextTitle.textContent = next.title; }
      if (el.railNextMeta) {
        el.railNextMeta.textContent = dateLabel(next.date) + " \u00b7 " +
          next.count + " / " + next.cap + " joined";
      }
    }
  }

  // ---------- recent activity ----------

  function feedRow(kind, title, note) {
    var row = document.createElement("div");
    row.className = "feed-row";

    var dot = document.createElement("span");
    dot.className = "feed-dot feed-dot--" + kind;

    var body = document.createElement("div");
    body.className = "feed-body";

    var strong = document.createElement("strong");
    strong.textContent = title;

    var span = document.createElement("span");
    span.textContent = note;

    body.appendChild(strong);
    body.appendChild(span);
    row.appendChild(dot);
    row.appendChild(body);
    return row;
  }

  function renderFeed(spots) {
    if (!el.feed) { return; }
    el.feed.textContent = "";

    if (!spots || spots.length === 0) {
      el.feedEmpty.hidden = false;
      return;
    }
    el.feedEmpty.hidden = true;

    // Newest last in the file, so the freshest reports lead the list.
    spots.slice().reverse().slice(0, 5).forEach(function (spot) {
      el.feed.appendChild(feedRow(spot.kind, spot.area, spot.note));
    });
  }

  // ---------- the right rail leaderboard ----------

  function renderRailBoard(text) {
    if (!el.railBoard) { return; }
    el.railBoard.textContent = "";

    var rows = failed(text) ? [] : KOB.lines(text);
    if (rows.length === 0) {
      if (el.railBoardEmpty) { el.railBoardEmpty.hidden = false; }
      return;
    }
    if (el.railBoardEmpty) { el.railBoardEmpty.hidden = true; }

    rows.slice(0, 5).forEach(function (line) {
      var f = line.split("|");
      if (f.length < 6) { return; }

      var li = document.createElement("li");
      var rank = document.createElement("span");
      rank.className = "r";
      rank.textContent = f[0];
      var name = document.createElement("span");
      name.className = "n";
      name.textContent = f[1];
      var points = document.createElement("span");
      points.className = "p";
      points.textContent = f[3];

      li.appendChild(rank);
      li.appendChild(name);
      li.appendChild(points);
      el.railBoard.appendChild(li);
    });
  }

  // ---------- the government queue ----------

  function renderPending(reply) {
    if (!el.gov) { return; }
    if (!KOB.session.isGov() || failed(reply)) {
      el.gov.hidden = true;
      return;
    }
    var count = parseInt(String(reply).split("|")[1], 10) || 0;
    el.govCount.textContent = count === 0
      ? "Nothing waiting"
      : count + (count === 1 ? " report needs proof" : " reports need proof");
    el.gov.hidden = false;
  }

  // ---------- entry point ----------

  function start() {
    if (!el.greeting) { return Promise.resolve(); }

    renderSession();

    // Points may have moved since the last screen; re-read, never recount.
    // renderUser repaints the header chip and the sidebar card with them.
    KOB.session.refresh().then(function () {
      renderSession();
      if (KOB.renderUser) { KOB.renderUser(); }
    });

    return Promise.all([
      KOB.api.spots(),
      KOB.api.events(),
      KOB.api.leaderboard(),
      KOB.api.pendingCount()
    ]).then(function (replies) {
      var counters = renderCounters(replies[0], replies[1], replies[2]);
      renderNext(counters.events);
      renderFeed(counters.spots);
      renderRailBoard(replies[2]);
      renderPending(replies[3]);
    });
  }

  function collect() {
    el = {
      greeting: byId("home-greeting"),
      lede: byId("home-lede"),
      level: byId("home-level"),
      badge: byId("home-badge"),
      ringFill: byId("home-ring-fill"),
      spots: byId("stat-spots"),
      bins: byId("stat-bins"),
      events: byId("stat-events"),
      volunteers: byId("stat-volunteers"),
      next: byId("home-next"),
      nextTitle: byId("home-next-title"),
      nextMeta: byId("home-next-meta"),
      nextMeter: byId("home-next-meter"),
      feed: byId("home-feed"),
      feedEmpty: byId("home-feed-empty"),
      gov: byId("home-gov"),
      govCount: byId("home-gov-count"),
      railSpots: byId("rail-spots"),
      railBins: byId("rail-bins"),
      railEvents: byId("rail-events"),
      railBoard: byId("rail-board"),
      railBoardEmpty: byId("rail-board-empty"),
      railNext: byId("rail-next"),
      railNextTitle: byId("rail-next-title"),
      railNextMeta: byId("rail-next-meta")
    };

    var nextGo = byId("home-next-go");
    if (nextGo) {
      nextGo.addEventListener("click", function () { KOB.showTab("events"); });
    }
  }

  collect();

  KOB.pages.home = { onShow: start };

  return { refresh: start };
})();
