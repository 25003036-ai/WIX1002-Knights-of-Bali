// ==================== profile.js ====================
// Phase 7: the Me page — identity, kept honest by Java.
//
// The card already renders from KOB.session (Phase 2); Phase 7 adds the
// re-check: every time the tab opens, the identity is re-read from
// /api/login so points, level and badge can never drift stale after a
// bag logged on another tab. Switch account and Log out were bound in
// app.js's bindMain; they are listed here only for the page's map.

"use strict";

KOB.profileView = (function () {

  var el = {};

  function start() {
    el.status.hidden = true;
    // Re-read from Java: OK|ROLE|UserID|Name|Points|Level|Badge.
    return KOB.session.refresh().then(function (failure) {
      if (failure) {
        // Backend down or the ID vanished — Java's own words, the same
        // friendly banner convention as every other page.
        el.status.textContent = KOB.errorMessage(failure);
        el.status.hidden = false;
        return;
      }
      KOB.renderUser();
    });
  }

  function collect() {
    el = { status: document.getElementById("me-status") };
  }

  document.addEventListener("DOMContentLoaded", collect);

  KOB.pages.me = { onShow: start };

  return {};
})();
