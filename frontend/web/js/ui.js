// ==================== ui.js ====================
// The shell controller for the redesigned client.
//
// This file owns the things that belong to the frame rather than to a page:
//
//   * one sheet at a time — every form is a sheet, and opening one closes
//     the rest, so two overlays can never stack;
//   * the global actions (Report, Ask the sorter, profile) that the sidebar,
//     the header and the bottom bar all point at;
//   * the presentation switches that depend on the signed-in role
//     (the Hosting tab is an organizer's tool, so it is hidden for everyone
//     else — the backend still enforces the rule, this only spares a click);
//   * the map's kind filters.
//
// It contains no business logic: it never decides a point, a level, a badge,
// a seat count or a permission.

"use strict";

KOB.ui = (function () {

  function byId(id) { return document.getElementById(id); }

  // ---------- sheets ----------

  function allSheets() {
    return Array.prototype.slice.call(document.querySelectorAll(".sheet"));
  }

  function closeAll() {
    allSheets().forEach(function (sheet) { sheet.hidden = true; });
  }

  function open(sheet) {
    if (!sheet) { return; }
    allSheets().forEach(function (other) {
      if (other !== sheet) { other.hidden = true; }
    });
    sheet.hidden = false;
  }

  // ---------- global actions ----------

  // Report is the app's core gesture. It hands the person to the map with a
  // draft pin at the centre — the same path the map's own button takes, so
  // the place is visible and can be moved before anything is filed.
  function report() {
    closeAll();
    KOB.showTab("map");
    var map = KOB.mapView && KOB.mapView.getMap ? KOB.mapView.getMap() : null;
    if (map) {
      var centre = map.getCenter();
      KOB.mapView.pick(centre.lat, centre.lng);
      return;
    }
    if (KOB.reportView) { KOB.reportView.open(null, ""); }
  }

  function openSorter() {
    open(byId("ai-sheet"));
    var input = byId("ai-item");
    if (input) { input.focus(); }
  }

  function openProfile() {
    open(byId("profile-sheet"));
    // The Me page re-reads the identity from Java every time it is opened,
    // so points earned on another tab can never look stale here.
    if (KOB.pages && KOB.pages.me && typeof KOB.pages.me.onShow === "function") {
      KOB.pages.me.onShow();
    }
  }

  // ---------- cleanups: Discover / Hosting ----------

  function showEventsView(name) {
    Array.prototype.forEach.call(
      document.querySelectorAll("[data-events-view]"),
      function (button) {
        var on = button.getAttribute("data-events-view") === name;
        button.classList.toggle("is-on", on);
        button.setAttribute("aria-selected", on ? "true" : "false");
      });

    Array.prototype.forEach.call(
      document.querySelectorAll(".events-view"),
      function (view) {
        view.hidden = view.getAttribute("data-view") !== name;
      });
  }

  // ---------- role-dependent presentation ----------

  function applyRole() {
    var session = KOB.session;

    var hostingTab = byId("seg-hosting");
    if (hostingTab) { hostingTab.hidden = !session.isOrganizer(); }

    var guestNote = byId("hosting-guest");
    if (guestNote) { guestNote.hidden = session.isOrganizer(); }

    // A visitor can never be left looking at a hosting panel that is not
    // theirs after switching accounts.
    var hostingView = document.querySelector('.events-view[data-view="hosting"]');
    if (hostingView && !hostingView.hidden && !session.isOrganizer()) {
      showEventsView("discover");
    }

    var initial = (session.name || "?").trim().charAt(0).toUpperCase() || "?";
    ["avatar-initials", "avatar-initials-2"].forEach(function (id) {
      var node = byId(id);
      if (node) { node.textContent = initial; }
    });

    var pointsChip = byId("head-points-chip");
    if (pointsChip) { pointsChip.textContent = session.points + " pts"; }

    var pointsLine = byId("head-points");
    if (pointsLine) { pointsLine.textContent = session.points + " eco points"; }
  }

  // ---------- map filters ----------

  function bindFilters() {
    var chips = document.querySelectorAll("[data-filter]");
    Array.prototype.forEach.call(chips, function (chip) {
      chip.addEventListener("click", function () {
        Array.prototype.forEach.call(chips, function (other) {
          var on = other === chip;
          other.setAttribute("aria-pressed", on ? "true" : "false");
          other.classList.toggle("is-on", on);
        });
        if (KOB.mapView && KOB.mapView.setFilter) {
          KOB.mapView.setFilter(chip.getAttribute("data-filter"));
        }
      });
    });
  }

  // ---------- binding ----------

  function on(id, handler) {
    var node = byId(id);
    if (node) { node.addEventListener("click", handler); }
  }

  function bind() {
    // Report, from all three places it can be reached.
    on("nav-report", report);
    on("nav-report-2", report);
    on("nav-report-3", report);
    on("home-report", report);

    // The sorter is a utility, not a destination.
    on("nav-ai", openSorter);
    on("home-sorter", openSorter);
    on("ai-close", closeAll);

    // Profile.
    on("nav-profile", openProfile);
    on("head-profile", openProfile);
    on("profile-close", closeAll);

    // Quick tiles on Today.
    Array.prototype.forEach.call(document.querySelectorAll("[data-go]"), function (tile) {
      tile.addEventListener("click", function () {
        KOB.showTab(tile.getAttribute("data-go"));
      });
    });
    Array.prototype.forEach.call(document.querySelectorAll("[data-ai]"), function (tile) {
      tile.addEventListener("click", openSorter);
    });

    // Example items in the sorter fill the field and ask straight away.
    Array.prototype.forEach.call(document.querySelectorAll("[data-item]"), function (chip) {
      chip.addEventListener("click", function () {
        var input = byId("ai-item");
        var send = byId("ai-send");
        if (!input || !send) { return; }
        input.value = chip.getAttribute("data-item");
        send.click();
      });
    });

    // Cleanups: the two views.
    Array.prototype.forEach.call(
      document.querySelectorAll("[data-events-view]"),
      function (button) {
        button.addEventListener("click", function () {
          showEventsView(button.getAttribute("data-events-view"));
        });
      });

    // Government queue card on Today.
    on("home-gov-go", function () { KOB.showTab("map"); });

    bindFilters();

    // Switching accounts or logging out must never leave a sheet floating
    // over the sign-in screen.
    on("btn-switch", closeAll);
    on("btn-logout", closeAll);

    // The backdrop is a door out, and so is Escape.
    var scrim = document.querySelector(".scrim");
    if (scrim) { scrim.addEventListener("click", closeAll); }

    document.addEventListener("keydown", function (event) {
      if (event.key !== "Escape") { return; }
      var opened = allSheets().filter(function (sheet) { return !sheet.hidden; });
      if (opened.length > 0) {
        closeAll();
        event.preventDefault();
      }
    });
  }

  // ---------- startup ----------

  document.addEventListener("DOMContentLoaded", function () {
    // Points, the avatar initial and the role-only controls are painted
    // wherever app.js renders the user, so there is one source of truth.
    var renderUser = KOB.renderUser;
    if (typeof renderUser === "function") {
      KOB.renderUser = function () {
        renderUser.apply(this, arguments);
        applyRole();
      };
    }

    // The right rail summarises the island, and the island moves while you
    // are on the map or on a cleanup. Re-read it whenever the destination
    // changes, so those numbers are never a tab behind.
    var showTab = KOB.showTab;
    if (typeof showTab === "function") {
      KOB.showTab = function (tab) {
        showTab.apply(this, arguments);

        // Actions that navigate by code (Report, the quick tiles, "see all
        // cleanups") never touched the address bar, so the URL said #home
        // while the map was on screen. Keep the hash honest without firing
        // another hashchange and re-routing. A refused navigation (signed
        // out, so the app went back to Welcome) is left alone.
        if (KOB.session.isLoggedIn() && location.hash !== "#" + tab) {
          history.replaceState(null, "", "#" + tab);
        }

        if (tab !== "home" && KOB.homeView && KOB.homeView.refresh) {
          KOB.homeView.refresh();
        }
      };
    }

    bind();
    applyRole();
  });

  return {
    open: open,
    closeAll: closeAll,
    report: report,
    openSorter: openSorter,
    openProfile: openProfile,
    showEventsView: showEventsView,
    applyRole: applyRole
  };
})();
