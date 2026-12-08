// ==================== eco.js ====================
// Subak redesign: the Profile page (level, tier, badges, recent events)
// and the Leaderboard page.
//
// Thin client rules hold exactly as everywhere else:
//   * Points, level, badge and tier are echoed from /api/login; the level
//     bar fills with points % 100 because Java's own level rule is
//     (points / 100) + 1 - the client only paints the remainder of the
//     number Java reported, it never decides the level.
//   * The tier ladder (names, level ranges, meanings, rewards) comes from
//     /api/tiers; "next tier" is simply the next line of Java's list.
//   * Badges light up from the badge NAME Java sent; nothing is counted.
//   * "Recent events" filters /api/events for lines that list my user ID.
//   * The leaderboard is /api/leaderboard in the order Java sent it.

"use strict";

KOB.ecoView = (function () {

  // The three badge pictures, in Java's badge order (User.getBadgeName:
  // Bali Scout, then Beach Guardian at 150 pts, Knight of Bali at 300 pts).
  var BADGES = [
    { name: "Bali Scout", img: "assets/pixel/badge-chevron.png", need: "Starting badge" },
    { name: "Beach Guardian", img: "assets/pixel/badge-ten.png", need: "Earned at 150 points" },
    { name: "Knight of Bali", img: "assets/pixel/badge-recycle.png", need: "Earned at 300 points" }
  ];

  var tiers = [];      // lines from /api/tiers, parsed
  var el = {};

  function showError(target, message) {
    target.textContent = message;
    target.hidden = message === "";
  }

  // ---------- level, tier and badges ----------

  function renderCard() {
    if (!el.name) { return; }
    var s = KOB.session;
    var into = ((s.points % 100) + 100) % 100;

    el.name.textContent = s.name || "—";
    el.role.textContent = KOB.roleName(s.role) || "—";
    el.level.textContent = String(s.level || 1);
    el.tally.textContent = String(s.points);
    el.bar.style.width = into + "%";
    el.track.setAttribute("aria-valuenow", String(into));
    el.barCount.textContent = into + "/100";
    el.barNote.textContent = KOB.t("{n} more points to reach level {level}.",
      { n: 100 - into, level: (s.level || 1) + 1 });
    el.badge.textContent = s.badge || "—";

    renderBadges(s.badge);
    renderTier();
  }

  function renderBadges(current) {
    var reached = -1;
    BADGES.forEach(function (b, i) { if (b.name === current) { reached = i; } });
    el.badges.textContent = "";
    BADGES.forEach(function (b, i) {
      var earned = i <= reached;
      var li = document.createElement("li");
      li.className = "badge" + (earned ? " is-earned" : "");
      var img = document.createElement("img");
      img.src = b.img;
      img.alt = "";
      img.width = 50;
      img.height = 50;
      li.appendChild(img);
      var label = document.createElement("span");
      label.className = "badge-name";
      label.textContent = KOB.t(b.name);
      li.appendChild(label);
      var need = document.createElement("span");
      need.className = "badge-need";
      need.textContent = KOB.t(earned ? "Earned" : b.need);
      li.appendChild(need);
      li.setAttribute("aria-label", KOB.t(b.name) + ", " +
        (earned ? KOB.t("earned") : KOB.t("not yet earned") + ", " + KOB.t(b.need)));
      el.badges.appendChild(li);
    });
    el.badgeCount.textContent = String(reached + 1);
  }

  function renderTier() {
    var s = KOB.session;
    var number = s.tierNumber || 0;
    el.tierName.textContent = s.tierName || "—";
    el.tierEmblem.textContent = number ? String(number) : "?";
    el.tierEmblem.className = "tier-emblem tier-" + (number || 0);

    var current = tiers[number - 1];
    var next = tiers[number];
    el.tierNext.textContent = next
      ? KOB.t("{tier} at level {level}", { tier: next.name, level: next.min })
      : (number ? KOB.t("You have reached the highest tier") : "—");
    el.tierReward.textContent = current
      ? KOB.t("Reward: {reward} (planned partner reward). {meaning}.",
          { reward: KOB.t(current.reward), meaning: KOB.t(current.meaning) })
      : "";

    el.ladder.textContent = "";
    tiers.forEach(function (t) {
      var li = document.createElement("li");
      if (t.number === number) { li.className = "is-current"; li.setAttribute("aria-current", "true"); }
      var head = document.createElement("strong");
      head.textContent = t.name;
      li.appendChild(head);
      var range = document.createElement("span");
      range.className = "ladder-range";
      range.textContent = KOB.t("Level {n}", { n: t.min + (t.max === "+" ? "+" : "–" + t.max) });
      li.appendChild(range);
      var reward = document.createElement("span");
      reward.className = "ladder-reward";
      reward.textContent = KOB.t(t.reward);
      li.appendChild(reward);
      el.ladder.appendChild(li);
    });
  }

  // /api/tiers: Tier|Name|MinLevel|MaxLevel|Meaning|Reward
  function loadTiers() {
    if (tiers.length > 0) { return Promise.resolve(); }
    return KOB.api.tiers().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) { return; }
      tiers = KOB.lines(reply).map(function (line) {
        var f = line.split("|");
        return { number: parseInt(f[0], 10), name: f[1], min: f[2], max: f[3],
          meaning: f[4] || "", reward: f[5] || "" };
      }).filter(function (t) { return t.number > 0; });
      renderTier();
    });
  }

  // ---------- recent events ----------

  // /api/events lines that list my user ID among the participants.
  function loadRecent() {
    return KOB.api.events().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) {
        showError(el.error, KOB.errorMessage(reply));
        return;
      }
      showError(el.error, "");
      var me = KOB.session.userId.toUpperCase();
      var mine = [];
      KOB.lines(reply).forEach(function (line) {
        var f = line.split("|");
        if (f.length < 7) { return; }
        var people = String(f[6] || "").toUpperCase().split(",");
        if (people.indexOf(me) === -1) { return; }
        mine.push({
          title: f[1], category: f[2], date: f[3],
          lat: parseFloat(f[7]) || 0, lng: parseFloat(f[8]) || 0,
          points: f.length >= 12 ? parseInt(f[9], 10) || 0 : 0,
          done: f.length >= 12 && f[11] === "COMPLETED"
        });
      });
      mine.sort(function (a, b) { return a.date < b.date ? 1 : -1; });
      renderRecent(mine);
    });
  }

  function renderRecent(list) {
    el.recent.textContent = "";
    el.recentEmpty.hidden = list.length > 0;
    list.slice(0, 4).forEach(function (event) {
      var row = document.createElement("article");
      row.className = "recent-item";
      var art = document.createElement("div");
      art.className = "recent-art";
      art.innerHTML = KOB.pixel.scene(event.category);
      row.appendChild(art);
      var body = document.createElement("div");
      body.className = "recent-body";
      var title = document.createElement("h3");
      title.textContent = event.title;
      title.setAttribute("translate", "no");
      body.appendChild(title);
      var where = document.createElement("p");
      where.textContent = KOB.mapView.regencyOf(event.lat, event.lng, event.title) || "Bali";
      body.appendChild(where);
      var when = document.createElement("p");
      when.textContent = KOB.eventDate(event.date, true);
      body.appendChild(when);
      var state = document.createElement("p");
      state.className = "recent-state" + (event.done ? " is-done" : "");
      state.textContent = event.done
        ? KOB.t("Completed · {n} pts earned", { n: event.points })
        : KOB.t("{n} pts when completed", { n: event.points });
      body.appendChild(state);
      row.appendChild(body);
      el.recent.appendChild(row);
    });
  }

  // ---------- leaderboard ----------

  // /api/leaderboard lines: Rank|Name|Role|Points|Level|Badge|Tier|Avatar
  function renderBoard(text) {
    el.board.textContent = "";
    var rows = KOB.lines(text);
    el.boardEmpty.hidden = rows.length > 0;

    var mine = KOB.session.name;
    rows.forEach(function (line) {
      var f = line.split("|");
      if (f.length < 6) { return; }
      var li = document.createElement("li");
      li.className = "board-row";
      var rank = parseInt(f[0], 10) || 0;
      if (rank >= 1 && rank <= 3) { li.classList.add("is-top", "top-" + rank); }
      // Rows carry no user ID, so the signed-in volunteer is found by the
      // name Java reported at login - the same text Java put in the row.
      if (f[1] === mine) { li.classList.add("is-me"); }

      var rankEl = document.createElement("span");
      rankEl.className = "board-rank";
      rankEl.textContent = f[0];
      li.appendChild(rankEl);

      var face = document.createElement("span");
      face.className = "avatar avatar--sm";
      face.innerHTML = KOB.ui.avatar(f[2], f[1], f[7] || "");
      li.appendChild(face);

      var who = document.createElement("span");
      who.className = "board-who";
      var name = document.createElement("strong");
      name.textContent = f[1];
      name.setAttribute("translate", "no");
      who.appendChild(name);
      if (f[1] === mine) {
        var you = document.createElement("span");
        you.className = "board-you";
        you.textContent = KOB.t("you");
        name.after(you);
      }
      var role = document.createElement("span");
      role.textContent = KOB.roleName(f[2]) + (f[6] ? " · " + KOB.t("{tier} tier", { tier: f[6] }) : "");
      who.appendChild(role);
      li.appendChild(who);

      var points = document.createElement("span");
      points.className = "board-points";
      points.textContent = KOB.t("{n} pts", { n: f[3] });
      li.appendChild(points);

      var meta = document.createElement("span");
      meta.className = "board-meta";
      meta.textContent = KOB.t("Level {n}", { n: f[4] }) + " · " + KOB.t(f[5]);
      li.appendChild(meta);

      el.board.appendChild(li);
    });
  }

  function loadBoard() {
    return KOB.api.leaderboard().then(function (reply) {
      if (reply.indexOf("ERROR|") === 0) {
        showError(el.boardError, KOB.errorMessage(reply));
        el.board.textContent = "";
        el.boardEmpty.hidden = true;
        return;
      }
      showError(el.boardError, "");
      renderBoard(reply);
    });
  }

  // Identity and points can have moved since the last screen (a logged bag,
  // a completed event), so they are re-read from Java every time the
  // Profile tab opens - never counted forward locally.
  function startProfile() {
    renderCard();
    loadTiers();
    loadRecent();
    return KOB.session.refresh().then(function (failure) {
      if (!failure) {
        KOB.store.save(KOB.session.token, KOB.session.profile());
      }
      renderCard();
    });
  }

  function collect() {
    el = {
      error: document.getElementById("eco-error"),
      name: document.getElementById("eco-heading"),
      role: document.getElementById("eco-role"),
      level: document.getElementById("eco-level"),
      tally: document.getElementById("eco-tally"),
      track: document.getElementById("eco-track"),
      bar: document.getElementById("eco-bar"),
      barCount: document.getElementById("eco-bar-count"),
      barNote: document.getElementById("eco-bar-note"),
      badge: document.getElementById("eco-badge"),
      badges: document.getElementById("badges"),
      badgeCount: document.getElementById("badge-count"),
      tierName: document.getElementById("tier-name"),
      tierEmblem: document.getElementById("tier-emblem"),
      tierNext: document.getElementById("tier-next"),
      tierReward: document.getElementById("tier-reward"),
      ladder: document.getElementById("tier-ladder"),
      recent: document.getElementById("recent-list"),
      recentEmpty: document.getElementById("recent-empty"),
      board: document.getElementById("eco-board"),
      boardEmpty: document.getElementById("board-empty"),
      boardError: document.getElementById("board-error")
    };
  }

  document.addEventListener("DOMContentLoaded", collect);

  KOB.pages.profile = { onShow: startProfile };
  KOB.pages.leaderboard = { onShow: loadBoard };

  return {
    reload: loadBoard,
    renderCard: renderCard
  };
})();
