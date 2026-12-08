// ==================== eco.js ====================
// Phase 7: the Eco page — the volunteer's own record and the island's.
//
// Thin client rules hold exactly as everywhere else:
//   * Points, level and badge are echoed from /api/login; the progress bar
//     fills with points % 100 because Java's own level rule is
//     (points / 100) + 1 — the client only paints the remainder Java
//     already reported, it never decides the level.
//   * The leaderboard is /api/leaderboard rendered in the order Java sent
//     it (rank first); nothing is re-sorted or recomputed here.
//   * Backend down: the shared offline banner line, never a crash.

"use strict";

KOB.ecoView = (function () {

  var el = {};

  function showEcoError(message) {
    el.ecoError.textContent = message;
    el.ecoError.hidden = message === "";
  }

  // ---------- the profile card ----------

  // The bar: points % 100 of the way from this level to the next. Java's
  // level is (points / 100) + 1, so the level shown beside the bar comes
  // from /api/login and the fill is the remainder of the same number.
  function renderCard() {
    var s = KOB.session;
    var into = s.points % 100;

    el.cardName.textContent = s.name;
    el.cardRole.textContent = s.role;
    el.tally.textContent = String(s.points);
    el.cardLevel.textContent = String(s.level);
    el.cardBadge.textContent = s.badge || "—";

    el.bar.style.width = into + "%";
    el.bar.setAttribute("aria-valuenow", String(into));
    // The sentence under the bar stays quiet: how far to the next level,
    // from the same numbers Java reported.
    el.barNote.textContent = into + " of 100 points into level " + s.level +
      " — the next 100 makes level " + (s.level + 1) + ".";
  }

  // ---------- the leaderboard ----------

  // /api/leaderboard lines: Rank|Name|Role|Points|Level|Badge
  function renderBoard(text) {
    el.board.textContent = "";

    var rows = KOB.lines(text);
    if (rows.length === 0) {
      el.boardEmpty.hidden = false;
      return;
    }
    el.boardEmpty.hidden = true;

      var mine = KOB.session.name;
    rows.forEach(function (line) {
      var f = line.split("|");
      if (f.length < 6) { return; }

      var row = document.createElement("div");
      row.className = "board-row";
      // Rows carry no user ID, so the signed-in volunteer is found by the
      // name Java reported at login — the same text Java put in the row.
      if (f[1] === mine) { row.classList.add("is-me"); }

      var rank = document.createElement("span");
      rank.className = "board-rank";
      rank.textContent = f[0];
      row.appendChild(rank);

      var who = document.createElement("span");
      who.className = "board-who";
      who.textContent = f[1] + " · " + f[2];
      row.appendChild(who);

      var points = document.createElement("span");
      points.className = "board-points";
      points.textContent = f[3] + " pts";
      row.appendChild(points);

      var meta = document.createElement("span");
      meta.className = "board-meta";
      meta.textContent = f[4] + " · " + f[5];
      row.appendChild(meta);

      el.board.appendChild(row);
    });
  }

  function loadBoard() {
    return KOB.api.leaderboard().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) {
        showEcoError(KOB.errorMessage(reply));
        el.board.textContent = "";
        el.boardEmpty.hidden = true;
        return;
      }
      showEcoError("");
      renderBoard(reply);
    });
  }

  // Identity and points can have moved since the last screen (a logged bag
  // on the Events page, a joined cleanup), so both halves are re-read from
  // Java every time the tab opens — never counted forward locally.
  function start() {
    renderCard();
    return KOB.session.refresh().then(function () {
      renderCard();
      return loadBoard();
    });
  }

  function collect() {
    el = {
      ecoError: document.getElementById("eco-error"),
      cardName: document.getElementById("eco-heading"),
      cardRole: document.getElementById("eco-role"),
      tally: document.getElementById("eco-tally"),
      cardLevel: document.getElementById("eco-level"),
      cardBadge: document.getElementById("eco-badge"),
      bar: document.getElementById("eco-bar"),
      barNote: document.getElementById("eco-bar-note"),
      board: document.getElementById("eco-board"),
      boardEmpty: document.getElementById("board-empty")
    };
  }

  document.addEventListener("DOMContentLoaded", collect);

  KOB.pages.eco = { onShow: start };

  return {
    reload: loadBoard,
    renderCard: renderCard
  };
})();
