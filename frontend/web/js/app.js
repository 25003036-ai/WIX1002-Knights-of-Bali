// ==================== app.js ====================
// Page router + session for the Knights of Bali web client.
//
// Thin client, exactly like the C# one: JS never computes points, levels,
// badges or permissions — every value on screen is echoed from the Java
// backend's pipe protocol. The session holds what /api/login reported and
// is refreshed by asking /api/login again, never by counting locally.
//
// Routing is hash-based, so reload deep-links back to the same tab and the
// browser back button walks the tab history. Every backend call goes through
// js/api.js (KOB.api, the Phase 3 pipe-protocol layer); the pipe helpers
// KOB.fields / KOB.isOk / KOB.errorMessage / KOB.lines live there too.
// Later pages (js/map.js, js/events.js, ...) add themselves to KOB.pages.

"use strict";

var KOB = KOB || {};

// ---------- session: exactly what Java reported, nothing more ----------

KOB.session = {
  userId: "",
  role: "",
  name: "",
  points: 0,
  level: 0,
  badge: "",
  token: "",

  // The password never leaves this tab: it is kept in memory only so
  // refresh() can re-ask /api/login (the profile endpoint) without the
  // user retyping it. It is not written to localStorage, and switch
  // account / log out forget it immediately.
  password: "",

  isLoggedIn: function () { return this.token !== ""; },
  isGov: function () { return this.role === "GOV"; },
  isOrganizer: function () { return this.role === "ORGANIZER"; },

  // The remember-me snapshot: the profile fields exactly as Java reported
  // them (the token itself is stored separately, never inside this).
  profile: function () {
    return {
      userId: this.userId,
      role: this.role,
      name: this.name,
      points: this.points,
      level: this.level,
      badge: this.badge
    };
  },

  // Loads the profile from the backend
  // (OK|ROLE|UserID|Name|Points|Level|Badge|Token). Resolves to null on
  // success, or the reply text on failure.
  login: function (userId, password) {
    var self = this;
    return KOB.api.login(userId, password).then(function (reply) {
      if (!KOB.isOk(reply)) { return reply; }
      var f = KOB.fields(reply);
      self.role = f[1];
      self.userId = f[2];
      self.name = f[3];
      self.points = parseInt(f[4], 10) || 0;
      self.level = parseInt(f[5], 10) || 0;
      self.badge = f[6] || "";
      self.token = f[7] || "";
      self.password = password;
      return null;
    });
  },

  // Re-reads points/level/badge after any action that can change them.
  // Sessions last 24 hours, so the same credentials still work; if the
  // token has died in the meantime, the next state-changing call reports
  // it and watchAuth logs the user out.
  refresh: function () {
    if (!this.isLoggedIn()) { return Promise.resolve(null); }

    // A remembered session has no password in memory — it is never stored —
    // so /api/login cannot be asked again. Rather than leave the header
    // showing yesterday's points, take this volunteer's row from
    // /api/leaderboard, which carries Points, Level and Badge exactly as
    // Java computed them. Nothing is counted or derived here.
    if (this.password === "") {
      var self = this;
      return KOB.api.leaderboard().then(function (reply) {
        var rows = KOB.lines(reply);
        for (var i = 0; i < rows.length; i++) {
          var f = rows[i].split("|");
          // Rows carry the name Java reported at login, not the user ID.
          if (f.length >= 6 && f[1] === self.name) {
            self.points = parseInt(f[3], 10) || 0;
            self.level = parseInt(f[4], 10) || 0;
            self.badge = f[5] || self.badge;
            break;
          }
        }
        return null;
      });
    }

    return this.login(this.userId, this.password);
  },

  logout: function () {
    this.userId = "";
    this.role = "";
    this.name = "";
    this.points = 0;
    this.level = 0;
    this.badge = "";
    this.token = "";
    this.password = "";
  }
};

// "Remember me on this device": the remembered secret is the login token
// (plus the profile fields it resolved to, so the header renders before
// the first network answer). A restart of the backend empties the session
// store: the token no longer resolves, the app falls back to the Welcome
// screen with a "please sign in" message — the safe default.
KOB.store = {
  KEY: "kob.token",
  PROFILE_KEY: "kob.profile",

  // The remembered token and profile (or null when nothing is stored).
  load: function () {
    try {
      var token = (localStorage.getItem(KOB.store.KEY) || "").trim();
      if (token === "") { return null; }
      var profile = null;
      try { profile = JSON.parse(localStorage.getItem(KOB.store.PROFILE_KEY) || "null"); }
      catch (e) { profile = null; }
      return { token: token, profile: profile };
    } catch (e) { return null; }
  },

  save: function (token, profile) {
    try {
      localStorage.setItem(KOB.store.KEY, token);
      localStorage.setItem(KOB.store.PROFILE_KEY, JSON.stringify(profile));
    } catch (e) { /* private mode: never block a login over this */ }
  },

  clear: function () {
    try {
      localStorage.removeItem(KOB.store.KEY);
      localStorage.removeItem(KOB.store.PROFILE_KEY);
    } catch (e) { }
  }
};

// Restores the session from the remembered token. Returns true when the
// profile is back (either from the cache while the check runs, or from
// the reply itself); false when the token is no longer any good.
KOB.restoreSession = function (saved) {
  var profile = saved.profile || {};
  KOB.session.token = saved.token;
  KOB.session.userId = profile.userId || "";
  KOB.session.role = profile.role || "";
  KOB.session.name = profile.name || "";
  KOB.session.points = parseInt(profile.points, 10) || 0;
  KOB.session.level = parseInt(profile.level, 10) || 0;
  KOB.session.badge = profile.badge || "";
  KOB.session.password = "";
};

// ---------- router ----------

// Four destinations. Report and the AI sorter are actions, not places: they
// open from the sidebar, the header, the bottom bar or a sheet (js/ui.js).
KOB.TABS = ["home", "map", "events", "eco"];

KOB.TAB_TITLES = {
  home: "Today", map: "Island", events: "Cleanups", eco: "Impact"
};

// Hooks for later phases: { tab: { onShow: function } }.
KOB.pages = {};

KOB.showScreen = function (id) {
  ["welcome", "signin", "register", "splash", "app"].forEach(function (name) {
    document.getElementById("screen-" + name).hidden = (name !== id);
  });
};

KOB.showTab = function (tab) {
  if (KOB.TABS.indexOf(tab) === -1) { tab = "map"; }
  if (!KOB.session.isLoggedIn()) { KOB.showScreen("welcome"); return; }

  KOB.showScreen("app");
  KOB.TABS.forEach(function (name) {
    document.getElementById("page-" + name).hidden = (name !== tab);
  });

  // The map is full-bleed: its page owns the whole area under the header,
  // so the shared 24 px padding and page scrolling step aside for it.
  document.getElementById("pages").classList.toggle("is-map", tab === "map");

  document.querySelectorAll(".nav-item").forEach(function (item) {
    if (item.getAttribute("data-tab") === tab) {
      item.setAttribute("aria-current", "page");
    } else {
      item.removeAttribute("aria-current");
    }
  });

  document.getElementById("tab-title").textContent = KOB.TAB_TITLES[tab];
  document.title = KOB.TAB_TITLES[tab] + " — Knights of Bali";

  var page = KOB.pages[tab];
  if (page && typeof page.onShow === "function") { page.onShow(); }
};

KOB.route = function () {
  if (!KOB.session.isLoggedIn()) { KOB.showScreen("welcome"); return; }
  var tab = (location.hash || "#home").replace("#", "");
  KOB.showTab(tab);
};

// Logs the user out because the backend rejected the token (expired after
// 24 h, revoked, or the server restarted — sessions are memory-only).
// Called from js/api.js's watchAuth, so every page gets it for free.
KOB.sessionExpired = function () {
  if (!KOB.session.isLoggedIn()) { return; }
  KOB.store.clear();
  KOB.session.logout();
  location.hash = "";
  KOB.showScreen("welcome");
  KOB.showError("welcome-problem",
    "Your session expired — please sign in again.");
};

// ---------- app header / profile card ----------

KOB.renderUser = function () {
  var s = KOB.session;
  document.getElementById("head-user").textContent = s.name + " · " + s.role;
  document.getElementById("me-name").textContent = s.name;
  document.getElementById("me-id").textContent = s.userId;
  document.getElementById("me-role").textContent = s.role;
  document.getElementById("me-points").textContent = s.points;
  document.getElementById("me-level").textContent = s.level;
  document.getElementById("me-badge").textContent = s.badge || "—";

  // Role-specific controls are presentation only; the backend remains the
  // authority. The sheet's "Mark cleaned" door is checked per sheet in
  // map.js, so it follows the 5 s refresh too.
  document.getElementById("map-addbin").hidden = !s.isGov();
  document.getElementById("organizer-panel").hidden = !s.isOrganizer();
};

KOB.openMain = function () {
  KOB.renderUser();
  location.hash = "#home";
  KOB.showTab("home");
};

KOB.showError = function (elementId, message) {
  var el = document.getElementById(elementId);
  el.textContent = message;
  el.hidden = false;
};

KOB.hideError = function (elementId) {
  var el = document.getElementById(elementId);
  el.textContent = "";
  el.hidden = true;
};

// ---------- auth flows ----------

KOB.bindAuth = function () {
  document.getElementById("btn-tosignin").addEventListener("click", function () {
    KOB.hideError("welcome-problem");
    location.hash = "";
    KOB.showScreen("signin");
    document.getElementById("signin-id").focus();
  });

  document.getElementById("link-toregister").addEventListener("click", function (e) {
    e.preventDefault();
    KOB.hideError("welcome-problem");
    KOB.showScreen("register");
    document.getElementById("register-name").focus();
  });

  // "I already have an account" promises the sign-in form, not the welcome
  // screen, so it is bound on its own below; the generic back link below
  // would otherwise send it to Welcome and the label would be a lie.
  document.getElementById("link-tosignin").addEventListener("click", function (e) {
    e.preventDefault();
    KOB.hideError("welcome-problem");
    KOB.showScreen("signin");
    document.getElementById("signin-id").focus();
  });

  document.querySelectorAll(".page-head .back, .alt .link:not(#link-tosignin)").forEach(function (el) {
    el.addEventListener("click", function (e) {
      e.preventDefault();
      KOB.hideError("welcome-problem");
      KOB.showScreen("welcome");
    });
  });

  // Sign in: the backend is the only judge of ID + password.
  document.getElementById("form-signin").addEventListener("submit", function (e) {
    e.preventDefault();
    KOB.hideError("signin-error");

    var userId = document.getElementById("signin-id").value.trim().toUpperCase();
    if (userId.length === 0) {
      KOB.showError("signin-error", "Please type your User ID, e.g. U001.");
      document.getElementById("signin-id").focus();
      return;
    }
    var password = document.getElementById("signin-password").value;
    if (password.length === 0) {
      KOB.showError("signin-error", "Please type your password.");
      document.getElementById("signin-password").focus();
      return;
    }

    var button = this.querySelector("button[type=submit]");
    button.disabled = true;
    KOB.session.login(userId, password).then(function (failure) {
      button.disabled = false;
      if (failure) {
        KOB.showError("signin-error", KOB.errorMessage(failure));
        return;
      }
      KOB.store.save(KOB.session.token, KOB.session.profile());
      document.getElementById("signin-password").value = "";
      KOB.openMain();
    });
  });

  // Register: Java issues the ID and keeps the role rules; the app signs
  // the new user in straight away. The ID is shown once, prominently —
  // with the password, it is the key to the account.
  document.getElementById("form-register").addEventListener("submit", function (e) {
    e.preventDefault();
    KOB.hideError("register-error");
    var success = document.getElementById("register-success");
    success.hidden = true;

    var name = document.getElementById("register-name").value.trim();
    if (name.length === 0) {
      KOB.showError("register-error", "Please type your name before registering.");
      document.getElementById("register-name").focus();
      return;
    }

    var password = document.getElementById("register-password").value;
    if (password.length < 6) {
      KOB.showError("register-error", "Password must be at least 6 characters.");
      document.getElementById("register-password").focus();
      return;
    }

    var role = document.getElementById("register-role").value;
    var button = this.querySelector("button[type=submit]");
    button.disabled = true;

    KOB.api.register(name, role, password)
      .then(function (reply) {
        if (!KOB.isOk(reply)) {
          button.disabled = false;
          KOB.showError("register-error", KOB.errorMessage(reply));
          return;
        }
        var newUserId = KOB.fields(reply)[1];
        document.getElementById("register-newid").textContent = newUserId;
        success.hidden = false;

        // Auto-login so the user lands straight in the app.
        return KOB.session.login(newUserId, password);
      })
      .then(function (failure) {
        button.disabled = false;
        if (failure) {
          KOB.showError("register-error", KOB.errorMessage(failure));
          return;
        }
        KOB.store.save(KOB.session.token, KOB.session.profile());
        document.getElementById("register-password").value = "";
        KOB.openMain();
      });
  });
};

KOB.bindMain = function () {
  document.getElementById("btn-logout").addEventListener("click", function () {
    // Revoke the session server-side, then forget everything locally.
    // A failure (backend down) still logs the user out of this tab.
    KOB.api.logout(KOB.session.token);
    KOB.store.clear();
    KOB.session.logout();
    location.hash = "";
    KOB.showScreen("welcome");
  });

  // The hash stays on the current tab while the sign-in screen is up:
  // the session is still logged in, so a hash change would route back
  // into the app. "Log out" (which clears the session) owns the hash.
  document.getElementById("btn-switch").addEventListener("click", function () {
    KOB.showScreen("signin");
    document.getElementById("signin-id").focus();
  });

  document.querySelectorAll(".nav-item").forEach(function (item) {
    item.addEventListener("click", function () {
      KOB.showTab(item.getAttribute("data-tab"));
    });
  });

  // Clicking a nav anchor changes the hash, which hashchange would route;
  // showTab already handled it, so this keeps the two from racing.
  window.addEventListener("hashchange", function () {
    if (KOB.session.isLoggedIn()) { KOB.route(); }
  });
};

// ---------- startup ----------
// Remembered token? Splash, restore the profile from the cache, probe the
// token against Java (any state-changing endpoint works; pendingCount is
// public, so the probe uses the lightest authenticated call there is —
// joinEvent on a bogus event, whose answer is the same Unauthorized line
// when the token is dead and a harmless "not found" style error when it
// is alive). Nothing remembered (or a dead token)? Welcome screen.

KOB.start = function () {
  KOB.bindAuth();
  KOB.bindMain();
  KOB.api.onSessionExpired(KOB.sessionExpired);

  // Cloud sync (optional): offline banner + realtime spot updates.
  // No-ops entirely when Supabase is not configured server-side.
  if (KOB.sync) { KOB.sync.start(); }

  var saved = KOB.store.load();
  if (saved === null) {
    KOB.showScreen("welcome");
    return;
  }

  document.getElementById("splash-sub").textContent =
    "Welcome back — keeping Bali clean";
  KOB.showScreen("splash");

  KOB.restoreSession(saved);
  KOB.renderUser();

  // The probe: a token-authenticated call that changes nothing. A live
  // token gets "ERROR|NotFound|..." (or similar) — anything but the
  // session-expired line means still logged in.
  KOB.api.joinEvent(saved.token, "PROBE").then(function (reply) {
    if (String(reply) === "ERROR|UnauthorizedAccessException|Session expired or not logged in - please login again"
        || !KOB.session.isLoggedIn()) {
      KOB.store.clear();
      KOB.session.logout();
      KOB.showScreen("welcome");
      KOB.showError("welcome-problem",
        "Your session expired — please sign in again.");
      return;
    }
    // Alive: route into the app from the cached profile. The Me and Eco
    // tabs re-read the profile via refresh() on open, so any drift is
    // corrected there; the token itself stays authoritative for actions.
    KOB.route();
  });
};

document.addEventListener("DOMContentLoaded", KOB.start);
