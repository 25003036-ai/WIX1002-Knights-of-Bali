// ==================== sync.js ====================
// Optional cloud-sync layer for the web client.
//
// Two jobs, both driven by the Java backend's endpoints:
//   1. Offline banner — polls /api/syncStatus every 5 s. ONLINE clears
//      the banner; OFFLINE|<n> shows "Offline — n changes queued"; the
//      count shrinking live is the reconnect demo moment.
//   2. Realtime map updates — asks /api/supabaseConfig; when enabled,
//      subscribes to Supabase realtime postgres_changes on the spots
//      table and re-fetches /api/spots through the map page's refresh()
//      (thin-client rule: JS never merges rows itself, it just re-asks
//      Java, the same as the existing 5 s poll).
//
// When Supabase is not configured (ERROR|Disabled) both features switch
// off silently and the app behaves exactly as before.

"use strict";

KOB.sync = (function () {
  var POLL_MS = 5000;

  var banner = null;
  var started = false;
  var wasOnline = null;
  var channel = null;

  function ensureBanner() {
    if (banner) { return banner; }
    banner = document.createElement("div");
    banner.id = "sync-banner";
    banner.hidden = true;
    document.body.appendChild(banner);
    return banner;
  }

  // ---------- 1. offline banner ----------

  function pollStatus() {
    KOB.api.raw("syncStatus").then(function (reply) {
      reply = String(reply || "");
      var parts = reply.split("|");
      var state = parts[1] || "DISABLED";

      if (state === "ONLINE") {
        ensureBanner().hidden = true;
        if (wasOnline === false) {
          // Reconnected: the journal just flushed — refresh the map now
          // instead of waiting for the next poll tick.
          refreshMap();
        }
        wasOnline = true;
        return;
      }

      wasOnline = false;
      var el = ensureBanner();
      if (state === "DISABLED") {
        // Cloud sync off: no banner, nothing to report.
        el.hidden = true;
        return;
      }
      // OFFLINE|<pending count>
      var pending = parseInt(parts[2], 10) || 0;
      el.textContent = pending === 0
        ? "Offline — changes will sync when the connection returns"
        : "Offline — " + pending + (pending === 1 ? " change" : " changes")
          + " queued, will sync on reconnect";
      el.hidden = false;
    }).catch(function () { /* backend down: the app already shows its own
                              backend-down states; nothing extra to do */ });
  }

  // ---------- 2. realtime spot updates ----------

  function subscribeRealtime() {
    KOB.api.raw("supabaseConfig").then(function (reply) {
      reply = String(reply || "");
      if (reply.indexOf("ERROR|") === 0) {
        return;                       // not configured: silent, by design
      }
      var parts = reply.split("|");
      if (parts.length < 3 || !window.supabase) {
        return;                       // supabase-js CDN not loaded
      }
      var client = window.supabase.createClient(parts[1], parts[2]);
      channel = client
        .channel("kob-spots")
        .on("postgres_changes",
            { event: "*", table: "spots", schema: "public" },
            function () {
              // Another machine changed a spot (e.g. government marked
              // one CLEANED): re-ask Java and redraw the pins.
              refreshMap();
            })
        .subscribe();
    }).catch(function () { /* never fatal */ });
  }

  function refreshMap() {
    var page = KOB.pages && KOB.pages.map;
    if (page && typeof page.refresh === "function") {
      page.refresh();
    }
  }

  // ---------- entry point (called from app.js start) ----------

  function start() {
    if (started) { return; }
    started = true;
    pollStatus();
    setInterval(pollStatus, POLL_MS);
    subscribeRealtime();
  }

  return { start: start };
})();
