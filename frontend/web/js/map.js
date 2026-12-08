// ==================== map.js ====================
// Phase 4: the map page for the web client.
//
// Thin client rule holds here too: this file never decides whether a spot is
// dirty, bin or cleaned, never counts points and never invents a location.
// It splits Java's pipe lines and draws what they say. `0|0` means "location
// unknown", so the pin falls back to a named area and is labelled approximate,
// exactly like the C# client.
//
// The page follows the map-app pattern (a Beam-style scooter app): a light
// full-bleed map with floating chrome — one banner (the next cleanup, a real
// record, never a promotion), a status pill, a column of circular map
// controls, a FAB for reporting, and a bottom-sheet detail card.

"use strict";

KOB.mapView = (function () {
  // Bali strait, wide enough to show the whole island on a phone.
  var BALI = [-8.65, 115.20];
  var BALI_ZOOM = 11;

  // Java writes 0|0 when it has no coordinates. These are the area centres
  // the C# client uses, so a pin from an old report still lands somewhere
  // sensible instead of in the Gulf of Guinea.
  var AREAS = {
    KUTA: [-8.7180, 115.1686],
    LEGIAN: [-8.7040, 115.1670],
    SEMINYAK: [-8.6905, 115.1574],
    PETITENGET: [-8.6750, 115.1550],
    CANGGU: [-8.6478, 115.1385],
    KEROBOKAN: [-8.6600, 115.1650],
    DENPASAR: [-8.6705, 115.2126],
    SANUR: [-8.7050, 115.2620],
    JIMBARAN: [-8.7900, 115.1650],
    "NUSA DUA": [-8.7950, 115.2300],
    "TANJUNG BENOA": [-8.7500, 115.2200],
    ULUWATU: [-8.8290, 115.0850],
    BINGIN: [-8.8100, 115.1070],
    UBUD: [-8.5069, 115.2625],
    TABANAN: [-8.5390, 115.1260],
    JATILUWIH: [-8.3700, 115.1000],
    BEDUGUL: [-8.2900, 115.1700],
    MUNDUK: [-8.2600, 115.0700],
    LOVINA: [-8.1600, 115.0300],
    AMED: [-8.3400, 115.6600],
    "PADANG BAI": [-8.5330, 115.5100],
    SIDEMEN: [-8.4400, 115.4400],
    "NUSA PENIDA": [-8.7300, 115.5400],
    LEMBONGAN: [-8.6800, 115.4500],
    CANDIDASA: [-8.5100, 115.5700],
    KINTAMANI: [-8.2400, 115.3700],
    SINGARAJA: [-8.1100, 115.0900],
    GIANYAR: [-8.5400, 115.3300],
    KLUNGKUNG: [-8.5400, 115.4000],
    GILIMANUK: [-8.1600, 114.4400]
  };

  var map = null;
  var pinLayer = null;
  var mine = null;
  var picked = null;
  var pickedAt = null;   // the draft pin's coordinates, for the report form
  var pickCallback = null; // one-shot: events.js asks for a meeting-point pick
  var entries = [];
  var filter = "all";   // the chip row: all | dirty | bin | event
  var fitted = false;
  var browseAt = -1;
  var timer = null;
  var tileErrors = 0;
  var tileOffline = false;
  var backendDown = false;
  var banner = { entry: null };
  var reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  var el = {};

  // ---------- small helpers ----------

  function areaPoint(area) {
    var name = String(area || "").toUpperCase().trim();
    if (AREAS[name]) { return AREAS[name]; }
    for (var key in AREAS) {
      if (AREAS.hasOwnProperty(key) && name.indexOf(key) !== -1) { return AREAS[key]; }
    }
    return null;
  }

  // The area whose centre is closest to a tapped point — the suggested name
  // for the report form, the same idea as the C# BaliAreas.NearestAreaName.
  // Suggestion only: the person can type any area they want.
  function nearestAreaName(point) {
    if (!point) { return ""; }
    var best = "";
    var bestDistance = Infinity;
    for (var key in AREAS) {
      if (!AREAS.hasOwnProperty(key)) { continue; }
      var centre = AREAS[key];
      var dy = centre[0] - point.lat;
      var dx = (centre[1] - point.lng) * Math.cos(point.lat * Math.PI / 180);
      var distance = dy * dy + dx * dx;
      if (distance < bestDistance) {
        bestDistance = distance;
        best = key;
      }
    }
    return best;
  }

  function number(value) {
    var n = parseFloat(value);
    return isFinite(n) ? n : 0;
  }

  // One pipe line per record; the shared KOB.lines() in js/api.js treats
  // EMPTY and ERROR| replies as zero records.
  function timeLabel() {
    return new Intl.DateTimeFormat(undefined, { hour: "2-digit", minute: "2-digit" })
      .format(new Date());
  }

  // Java stores event dates as yyyy-mm-dd; show them the reader's way.
  function dateLabel(text) {
    var date = new Date(text + "T00:00:00");
    if (isNaN(date.getTime())) { return text; }
    return new Intl.DateTimeFormat(undefined,
      { day: "numeric", month: "short", year: "numeric" }).format(date);
  }

  function moveTo(lat, lng, zoom) {
    if (reduceMotion) { map.setView([lat, lng], zoom); }
    else { map.flyTo([lat, lng], zoom, { duration: 0.6 }); }
  }

  // ---------- records from Java ----------

  // /api/spots: BIN|SpotID|Area|Desc|Bins|NONE|lat|lng
  //             DIRTY|SpotID|Area|Desc|ReporterID|Status|Photo|lat|lng
  function readSpots(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      var kind = f[0];
      var isBin = kind === "BIN";
      var isDirty = kind === "DIRTY";
      if (!isBin && !isDirty) { return; }
      if (f.length < (isBin ? 8 : 9)) { return; }

      var lat = number(f[isBin ? 6 : 7]);
      var lng = number(f[isBin ? 7 : 8]);
      var approx = lat === 0 && lng === 0;
      if (approx) {
        var point = areaPoint(f[2]);
        if (point) { lat = point[0]; lng = point[1]; }
        else { lat = BALI[0]; lng = BALI[1]; }
      }

      var status = isDirty ? String(f[5] || "").toUpperCase() : "";
      out.push({
        kind: isBin ? "bin" : (status === "CLEANED" ? "clean" : "dirty"),
        id: f[1],
        area: f[2] || "Unnamed spot",
        desc: f[3] || "",
        extra: isBin ? (f[4] || "") + " bins" : status.toLowerCase(),
        photo: isDirty ? (f[6] || "") : "",
        lat: lat,
        lng: lng,
        approx: approx
      });
    });
    return out;
  }

  // /api/events: EventID|Title|Category|Date|MaxCap|Count|P1,P2|lat|lng
  function readEvents(text) {
    var out = [];
    KOB.lines(text).forEach(function (line) {
      var f = line.split("|");
      if (f.length < 9) { return; }
      var lat = number(f[7]);
      var lng = number(f[8]);
      var approx = lat === 0 && lng === 0;
      if (approx) { return; } // an event with no place cannot be pinned
      out.push({
        kind: "event",
        id: f[0],
        area: f[1] || "Cleanup event",
        desc: f[2] || "",
        date: f[3] || "",
        extra: (f[5] || "0") + " / " + (f[4] || "0") + " joined" +
          (f[3] ? " · " + dateLabel(f[3]) : ""),
        photo: "",
        lat: lat,
        lng: lng,
        approx: false
      });
    });
    return out;
  }

  // ---------- banner: the island's next cleanup ----------
  // The one floating banner the map-app pattern gives us. It always shows a
  // real record from /api/events (the soonest dated cleanup), never a
  // promotion; the arrow simply opens that event's sheet, like a pin tap.

  function nextEvent() {
    var events = entries.filter(function (e) { return e.kind === "event"; });
    if (events.length === 0) { return null; }
    // Java sends the date as written (e.g. 2026-12-08); Date parses that.
    events.sort(function (a, b) { return a.date < b.date ? -1 : 1; });
    return events[0];
  }

  function updateBanner() {
    var entry = backendDown ? null : nextEvent();
    banner.entry = entry;
    if (!entry) { el.bannerRoot.hidden = true; return; }
    el.bannerTitle.textContent = entry.area;
    el.bannerSub.textContent = "Next cleanup · " + entry.extra;
    el.bannerRoot.hidden = false;
  }

  function showBannerEvent() {
    if (banner.entry) { openSheet(banner.entry); reveal(banner.entry, 14); }
  }

  // ---------- pins ----------

  // Circular pins with white glyphs (map-app pattern), coloured by what
  // Java says the spot is: rust = needs cleaning, jade = bins, brass =
  // event, sea = cleaned. The CSS draws the glyph.
  function pinIcon(kind) {
    return L.divIcon({
      className: "spot-pin spot-pin--" + kind,
      html: "<span></span>",
      iconSize: [30, 30],
      iconAnchor: [15, 15]
    });
  }

  function drawPin(entry) {
    var marker = L.marker([entry.lat, entry.lng], {
      icon: pinIcon(entry.kind),
      keyboard: true,
      title: entry.area + (entry.approx ? " (approximate)" : ""),
      riseOnHover: true
    });
    marker.on("click", function () { openSheet(entry); reveal(entry); });
    marker.addTo(pinLayer);
    return marker;
  }

  // The chip row (js/ui.js) narrows what is drawn without touching the
  // records: the filter never decides what a spot is, only whether its pin
  // is on screen right now.
  function matchesFilter(entry) {
    if (filter === "all") { return true; }
    return entry.kind === filter;
  }

  function visibleEntries() {
    return entries.filter(matchesFilter);
  }

  function render() {
    pinLayer.clearLayers();
    visibleEntries().forEach(drawPin);
    el.empty.hidden = entries.length > 0 || backendDown;
    el.browse.disabled = visibleEntries().length === 0;
    // browseAt survives the 5 s refresh: nextSpot() wraps modulo the list
    // length, so a refresh mid-browse resumes where the person left off
    // instead of always restarting at the first pin.
    if (entries.length === 0) { browseAt = -1; }
    updateBanner();

    // Frame the island once, when the first spots arrive; after that the
    // view belongs to the person panning.
    if (!fitted && entries.length > 0) {
      fitted = true;
      var bounds = L.latLngBounds(entries.map(function (e) { return [e.lat, e.lng]; }));
      map.fitBounds(bounds, { padding: [42, 42], maxZoom: 12, animate: false });
    }
  }

  // ---------- status line ----------

  function setStatus(text) {
    el.status.textContent = text;
  }

  // A one-off message ("Finding your location…") that the 5 s poll must not
  // overwrite a second later. Until the hold expires, updateStatus leaves the
  // pill alone.
  var statusHold = 0;

  function holdStatus(text, ms) {
    statusHold = Date.now() + ms;
    el.status.hidden = false;
    setStatus(text);
  }

  function plural(count, one, many) {
    return count + " " + (count === 1 ? one : many);
  }

  function updateStatus() {
    if (Date.now() < statusHold) { return; }
    if (backendDown) {
      el.status.hidden = false;
      setStatus("Cannot reach the Java backend. Start Main.java, then reload.");
      return;
    }
    if (tileOffline) {
      el.status.hidden = entries.length === 0;
      setStatus("Map tiles are offline. Spots still come from the backend.");
      return;
    }

    // The counts follow the filter: what the person can see is what the
    // status line describes.
    var shown = visibleEntries();

    // The empty card already says there is nothing; do not say it twice.
    if (shown.length === 0) {
      el.status.hidden = true;
      return;
    }
    el.status.hidden = false;
    var dirty = shown.filter(function (e) { return e.kind === "dirty"; }).length;
    var bins = shown.filter(function (e) { return e.kind === "bin"; }).length;
    var events = shown.filter(function (e) { return e.kind === "event"; }).length;

    setStatus(plural(dirty, "spot", "spots") + " to clean · " +
      plural(bins, "bin", "bins") + " · " +
      plural(events, "event", "events") + " · updated " + timeLabel());
  }

  // ---------- detail sheet ----------

  function openSheet(entry) {
    el.sheetTitle.textContent = entry.area;
    // The report door belongs to the draft-pin sheet; the clean door to a
    // pending dirty spot, and only for a government login.
    el.sheetReport.hidden = true;
    el.sheetClean.hidden = true;
    if (entry.kind === "dirty" && KOB.session.isGov()) {
      el.sheetClean.hidden = false;
      el.sheetClean.onclick = function () {
        KOB.govView.openClean(entry.id, entry.area);
      };
    }

    var meta = (entry.kind === "dirty" ? "Dirty spot"
      : entry.kind === "bin" ? "Bin spot"
      : entry.kind === "clean" ? "Cleaned spot"
      : "Cleanup event") + " · " + entry.extra;

    if (entry.approx) {
      meta += " · pin placed by area name, not GPS";
    }
    el.sheetMeta.textContent = meta;

    var note = entry.desc;
    el.sheetNote.textContent = note;
    el.sheetNote.hidden = note === "";

    // Photos live behind /api/photo?name=…; a missing file must not break
    // the sheet, so the <img> hides itself and one line says why.
    el.sheetPhotoNote.hidden = true;
    if (entry.photo && entry.photo !== "NONE") {
      el.sheetPhoto.onerror = function () {
        el.sheetPhoto.hidden = true;
        el.sheetPhotoNote.hidden = false;
      };
      el.sheetPhoto.src = KOB.api.photoUrl(entry.photo);
      el.sheetPhoto.alt = "Photo of " + entry.area;
      el.sheetPhoto.hidden = false;
    } else {
      el.sheetPhoto.hidden = true;
      el.sheetPhoto.removeAttribute("src");
    }

    el.sheetDir.href = "https://www.openstreetmap.org/?mlat=" + entry.lat +
      "&mlon=" + entry.lng + "#map=17/" + entry.lat + "/" + entry.lng;
    el.sheetDir.textContent = "Open in OpenStreetMap";

    el.sheet.hidden = false;
  }

  function closeSheet() {
    el.sheet.hidden = true;
  }

  // ---------- picking a place ----------

  // The events page asks for a meeting-point pick: the next tap on the map
  // is the meeting point, and the one-shot callback carries it back.
  function pickForCreate(callback) {
    pickCallback = callback;
    if (el.pickNote) {
      el.pickNote.hidden = false;
    }
  }

  function pick(lat, lng) {
    if (pickCallback) {
      var done = pickCallback;
      pickCallback = null;
      if (el.pickNote) { el.pickNote.hidden = true; }
      done({ lat: lat, lng: lng });
      return;
    }
    if (!map) { return; }
    if (picked) { map.removeLayer(picked); }
    picked = L.circleMarker([lat, lng], {
      radius: 10,
      weight: 3,
      color: "#B07E3A",
      fillColor: "#F6F8F4",
      fillOpacity: 0.95
    }).addTo(map);
    pickedAt = { lat: lat, lng: lng };

    el.sheetTitle.textContent = "Location picked";
    el.sheetMeta.textContent = lat.toFixed(5) + ", " + lng.toFixed(5) + " · draft pin";
    el.sheetNote.textContent = "Add a photo of the litter — the AI checks " +
      "it, then the spot goes on the map for everyone.";
    el.sheetNote.hidden = false;
    el.sheetPhoto.hidden = true;
    el.sheetPhotoNote.hidden = true;
    el.sheetReport.hidden = false;
    el.sheetDir.href = "https://www.openstreetmap.org/?mlat=" + lat +
      "&mlon=" + lng + "#map=17/" + lat + "/" + lng;
    el.sheetDir.textContent = "Check this place on OpenStreetMap";
    el.sheet.hidden = false;
  }

  // Put the pin in the top third, because the sheet covers the bottom. This
  // answers the tap: the thing tapped is now clearly in view.
  function reveal(entry, zoom) {
    if (!map || !entry || typeof entry.lat !== "number") { return; }
    var targetZoom = zoom || Math.max(map.getZoom(), 13);
    var point = map.project([entry.lat, entry.lng], targetZoom);
    var centre = map.unproject(
      point.add([0, map.getSize().y * 0.28]), targetZoom);
    if (reduceMotion) { map.setView(centre, targetZoom); }
    else { map.flyTo(centre, targetZoom, { duration: 0.7 }); }
  }

  // Keyboard route to the same information a tap gives: step through pins.
  function nextSpot() {
    var list = visibleEntries();
    if (list.length === 0) { return; }
    browseAt = (browseAt + 1) % list.length;
    var entry = list[browseAt];
    openSheet(entry);
    reveal(entry, 14);
  }

  // Called by js/report.js after a report was accepted: draw the new pin now
  // (not at the next 5 s poll), centre it, and open its sheet so the person
  // sees what everyone else will see. With no coordinates the pin is placed
  // by area name on the next refresh, so only the sheet opens.
  function afterReport(spotId, point) {
    el.sheet.hidden = true;
    refresh().then(function () {
      var mine = null;
      if (spotId) {
        entries.forEach(function (entry) {
          if (entry.id === spotId) { mine = entry; }
        });
      }
      if (mine) {
        openSheet(mine);
        reveal(mine, 14);
        return;
      }
      if (point) { reveal({ lat: point.lat, lng: point.lng }, 14); }
    });
  }

  // Called by js/gov.js after a bin was added or a spot was marked cleaned:
  // refresh now (not at the next 5 s poll) and show the result — the new
  // jade bin pin, or the spot whose colour just changed to sea. With no
  // coordinates (bin placed by area name) only the refresh happens.
  function afterAdd(spotId, point) {
    el.sheet.hidden = true;
    refresh().then(function () {
      var mine = null;
      if (spotId) {
        entries.forEach(function (entry) {
          if (entry.id === spotId) { mine = entry; }
        });
      }
      if (mine) {
        openSheet(mine);
        reveal(mine, 14);
        return;
      }
      if (point) { reveal({ lat: point.lat, lng: point.lng }, 14); }
    });
  }

  // The events page's "See the meeting point on the map" link.
  //
  // A reload can land straight on the Cleanups page, where the map has never
  // been opened and has no pins yet — asking for an event there used to do
  // nothing at all. Start the map if needed and wait briefly for its first
  // load instead.
  function showEvent(eventId) {
    var tries = 0;

    function attempt() {
      var found = null;
      entries.forEach(function (entry) {
        if (entry.kind === "event" && entry.id === eventId) { found = entry; }
      });
      if (!found) { return false; }
      openSheet(found);
      reveal(found, 14);
      return true;
    }

    if (attempt()) { return; }
    if (!map) { start(); }

    (function retry() {
      if (attempt() || tries++ > 24) { return; }
      setTimeout(retry, 250);
    })();
  }

  // ---------- backend ----------

  function refresh() {
    if (!map) { return Promise.resolve(); }
    return Promise.all([
      KOB.api.spots(),
      KOB.api.events()
    ]).then(function (replies) {
      var spotsReply = replies[0] || "";
      var eventsReply = replies[1] || "";

      if (spotsReply.indexOf("ERROR|") === 0 || eventsReply.indexOf("ERROR|") === 0) {
        backendDown = true;
        el.pending.hidden = true;
        el.empty.hidden = true;
        updateStatus();
        return;
      }

      backendDown = false;
      entries = readSpots(spotsReply).concat(readEvents(eventsReply));
      render();
      updateStatus();
      updateBanner();
    }).then(function () {
      if (KOB.session.isGov()) { refreshPending(); }
    });
  }

  function refreshPending() {
    KOB.api.pendingCount().then(function (reply) {
      if (reply.indexOf("OK|") !== 0) { el.pending.hidden = true; return; }
      var count = parseInt(reply.split("|")[1], 10) || 0;
      el.pending.textContent = count === 0
        ? "Nothing waiting for a government check"
        : count + (count === 1 ? " report needs" : " reports need") + " a government check";
      el.pending.hidden = false;
    });
  }

  // ---------- setup ----------

  function init() {
    if (map) { return; }

    map = L.map("map", {
      zoomControl: false,
      attributionControl: true,
      minZoom: 9,
      maxZoom: 19,
      // Tiles appear as they arrive instead of fading in: one less thing
      // between the data and the screen, and the map never looks empty.
      fadeAnimation: false
    }).setView(BALI, BALI_ZOOM);

    var tiles = L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 19,
      attribution: "&copy; OpenStreetMap contributors"
    }).addTo(map);

    tiles.on("tileerror", function () {
      tileErrors++;
      if (tileErrors > 2 && !tileOffline) {
        tileOffline = true;
        updateStatus();
      }
    });
    tiles.on("load", function () {
      tileErrors = 0;
      if (tileOffline) { tileOffline = false; updateStatus(); }
    });

    pinLayer = L.layerGroup().addTo(map);

    // The tab was hidden when this map was created, so Leaflet's first size
    // can be wrong (tiles covering only part of the screen). Watch the box
    // and re-measure whenever it really changes.
    var box = document.getElementById("map");
    if (typeof ResizeObserver === "function") {
      new ResizeObserver(function () { map.invalidateSize(); }).observe(box);
    }

    map.on("click", function (event) { pick(event.latlng.lat, event.latlng.lng); });

    // The map is a canvas for pointers; give keyboard users the same tools
    // through the buttons, and say so once.
    el.recentre.addEventListener("click", function () { moveTo(BALI[0], BALI[1], BALI_ZOOM); });
    el.browse.addEventListener("click", nextSpot);
    // The map-pick tool drops a draft pin at the map centre, like the FAB.
    el.pick.addEventListener("click", function () {
      var centre = map.getCenter();
      pick(centre.lat, centre.lng);
    });
    el.close.addEventListener("click", closeSheet);
    el.bannerGo.addEventListener("click", showBannerEvent);

    // Phase 5: the draft-pin sheet's door into the photo report form.
    // The picked coordinates and the nearest area name travel with it.
    el.sheetReport.addEventListener("click", function () {
      KOB.reportView.open(pickedAt, nearestAreaName(pickedAt));
    });

    // The FAB reports a dirty spot at the map centre: it drops the draft
    // pin there; the sheet's "Report this dirty spot" opens the form.
    el.fab.addEventListener("click", function () {
      var centre = map.getCenter();
      pick(centre.lat, centre.lng);
    });

    // Phase 6: the government bin tool — one more circular control above the
    // FAB's neighbours, same recipe, jade like the pin it creates.
    el.addBin.addEventListener("click", function () {
      var centre = map.getCenter();
      KOB.govView.openBin(
        { lat: centre.lat, lng: centre.lng },
        nearestAreaName({ lat: centre.lat, lng: centre.lng }));
    });

    el.locate.addEventListener("click", function () {
      if (!navigator.geolocation) {
        holdStatus("This browser cannot share a location. Pick the spot by tapping the map.", 9000);
        return;
      }

      // Some browsers never call back at all while a permission prompt sits
      // unanswered, so the button always resolves to a message on its own:
      // a volunteer in the field is never left watching a spinner.
      var answered = false;
      var guard = setTimeout(function () {
        finish("Location is taking too long. Pick the spot by tapping the map.");
      }, 9000);

      function finish(text) {
        if (answered) { return; }
        answered = true;
        clearTimeout(guard);
        holdStatus(text, 9000);
      }

      holdStatus("Finding your location…", 12000);
      navigator.geolocation.getCurrentPosition(function (position) {
        var lat = position.coords.latitude;
        var lng = position.coords.longitude;
        if (mine) { map.removeLayer(mine); }
        mine = L.circleMarker([lat, lng], {
          radius: 8, weight: 3, color: "#FFFFFF", fillColor: "#0E3B36", fillOpacity: 1
        }).addTo(map);
        moveTo(lat, lng, 15);
        finish("Location found — tap the map to report the spot you are standing at.");
      }, function () {
        finish("Location unavailable. Pick the spot by tapping the map.");
      }, { timeout: 8000, maximumAge: 60000 });
    });

    refresh();
  }

  function start() {
    // Force layout first: the tab was display:none a moment ago, and Leaflet
    // would otherwise measure a zero-size box and lay its tiles out for that.
    document.getElementById("map").getBoundingClientRect();

    if (!map) {
      init();
    }
    map.invalidateSize();
    refresh();

    if (timer) { clearInterval(timer); }
    timer = setInterval(function () {
      if (document.getElementById("page-map").hidden) { return; }
      refresh();
    }, 5000);
  }

  // Cached elements once the document is ready.
  function collect() {
    el = {
      status: document.getElementById("map-status"),
      pending: document.getElementById("map-pending"),
      empty: document.getElementById("map-empty"),
      sheet: document.getElementById("map-sheet"),
      sheetTitle: document.getElementById("sheet-title"),
      sheetMeta: document.getElementById("sheet-meta"),
      sheetNote: document.getElementById("sheet-note"),
      sheetPhoto: document.getElementById("sheet-photo"),
      sheetPhotoNote: document.getElementById("sheet-photo-note"),
      sheetDir: document.getElementById("sheet-dir"),
      sheetReport: document.getElementById("sheet-report"),
      sheetClean: document.getElementById("sheet-clean"),
      pickNote: document.getElementById("map-pick-note"),
      addBin: document.getElementById("map-addbin"),
      close: document.getElementById("sheet-close"),
      recentre: document.getElementById("map-recentre"),
      browse: document.getElementById("map-browse"),
      pick: document.getElementById("map-pick"),
      locate: document.getElementById("map-locate"),
      bannerRoot: document.getElementById("map-banner"),
      bannerTitle: document.getElementById("banner-title"),
      bannerSub: document.getElementById("banner-sub"),
      bannerGo: document.getElementById("banner-go"),
      fab: document.getElementById("map-fab")
    };
  }

  collect();

  // afterReport is registered here too: js/report.js asks the map page to
  // show the new pin as soon as a report is accepted (the 5 s poll would
  // otherwise be the first time it is drawn).
  KOB.pages.map = {
    onShow: start,
    afterReport: afterReport,
    afterAdd: afterAdd,
    showEvent: showEvent,
    pickForCreate: pickForCreate
  };

  // Exposed for the phases that come next (gov tools) and for deep tests
  // from the console; none of this changes business rules.
  return {
    refresh: refresh,
    pick: pick,
    nextSpot: nextSpot,
    // report.js calls this after a report was accepted, so the new pin
    // appears immediately and its sheet opens.
    afterReport: afterReport,
    // gov.js calls this after Add Bin / Mark Cleaned; events.js asks for a
    // meeting-point pick and jumps to an event pin.
    afterAdd: afterAdd,
    showEvent: showEvent,
    pickForCreate: pickForCreate,
    // The chip row's filter (js/ui.js): redraw with just one kind of pin.
    setFilter: function (kind) {
      filter = kind || "all";
      render();
      updateStatus();
    },
    // The Leaflet instance, for the photo report and Gov tools that come
    // next: they need the tapped coordinates.
    getMap: function () { return map; }
  };
})();
