// ==================== report.js ====================
// Phase 5: photo upload, AI verification, and the dirty-spot report.
//
// The pipeline mirrors the C# ReportSheet: file bytes -> POST /api/photo ->
// GET /api/verifyPhoto -> GET /api/reportDirty. Here it runs in two steps,
// because the vision call can take ~38 s and its verdict is something the
// person should actually see before the report leaves their hands:
//
//   1. "Check the photo" — uploads the bytes and asks Java for a verdict.
//   2. "Send report"     — files the report with the stored photo name.
//
// Thin client rules hold throughout:
//   * No local judgement of the picture. The verdict's word, colour and
//     whether the backend accepts the report all come from Java's reply.
//   * A "clean" verdict does not disable anything here — the person can
//     pick another photo. If they send anyway, /api/reportDirty refuses
//     with UnverifiedEvidenceException and that message is shown verbatim.
//   * FALLBACK| means the AI is offline: the report is still allowed and
//     the person is told so, never left guessing.
//   * One pipeline at a time: the button is disabled and the status line
//     says what is happening, so a second click cannot double-submit.

"use strict";

KOB.reportView = (function () {

  // The draft pin + location this report is for (set by map.js).
  var where = { lat: 0, lng: 0, valid: false };

  var bytes = null;        // the picked file, as raw bytes
  var previewUrl = "";     // object URL behind the <img> preview (revoked)
  var photoName = "";      // the stored name Java returned for those bytes
  var checked = false;     // this photo has a verdict from /api/verifyPhoto
  var busy = false;        // one pipeline at a time

  var el = {};

  // ---------- small helpers ----------

  function clearError() {
    el.error.textContent = "";
    el.error.hidden = true;
  }

  function showError(message) {
    el.error.textContent = message;
    el.error.hidden = false;
  }

  function setStatus(text) {
    el.status.textContent = text;
    el.status.hidden = text === "";
  }

  function setBusy(on, label) {
    busy = on;
    el.send.disabled = on;
    if (label) { el.send.textContent = label; }
  }

  // The verdict card. kind is "rubbish" / "clean" / "unsure" / "offline".
  function showVerdict(kind, word, detail) {
    el.verdict.className = "verdict verdict--" + kind;
    el.verdictWord.textContent = word;
    el.verdictDetail.textContent = detail;
    el.verdict.hidden = false;
  }

  function hideVerdict() {
    el.verdict.hidden = true;
  }

  // The preview is the picked file itself, not the bytes Java stored, so it
  // is fed from an object URL (and released when it is replaced or closed).
  function showPreview(file) {
    clearPreview();
    previewUrl = URL.createObjectURL(file);
    el.preview.src = previewUrl;
    el.preview.hidden = false;
    el.copy.hidden = true;
  }

  function clearPreview() {
    if (previewUrl) { URL.revokeObjectURL(previewUrl); previewUrl = ""; }
    el.preview.hidden = true;
    el.preview.removeAttribute("src");
    el.copy.hidden = false;
  }

  // Java's verdict reply, rendered as one word and one line of context.
  // Nothing is decided here: the branch only chooses how the text looks.
  function readVerdict(reply) {
    if (KOB.isFallback(reply)) {
      showVerdict("offline", "AI check unavailable",
        "The report will be sent anyway, for a human check.");
      return;
    }
    if (!KOB.isOk(reply)) {
      showVerdict("offline", "AI check skipped",
        "The report will be sent anyway, for a human check.");
      return;
    }

    var f = KOB.fields(reply);
    var kind = (f[1] || "").trim().toLowerCase();
    var detail = f.length > 2 ? f.slice(2).join("|").trim() : "";

    if (kind === "rubbish") {
      showVerdict("rubbish", "Rubbish seen",
        detail || "The AI confirmed litter in this photo.");
    } else if (kind === "clean") {
      showVerdict("clean", "No rubbish seen",
        (detail ? detail + " " : "")
        + "The report will be refused — take a photo of the litter itself.");
    } else {
      showVerdict("unsure", "The AI could not tell",
        (detail || "It was not sure.")
        + " The report will be sent for a human check.");
    }
  }

  // ---------- stage 0: pick the photo ----------

  // Reading the file's bytes is the browser's job; judging the picture is
  // Java's. A file Java would refuse is caught before it is sent.
  function pick(file) {
    if (busy) { el.file.value = ""; return; }

    clearError();
    hideVerdict();
    bytes = null;
    photoName = "";
    checked = false;

    var name = (file.name || "").toLowerCase();
    var wrongType = file.type !== "image/jpeg" && file.type !== "image/png"
      && !name.endsWith(".jpg") && !name.endsWith(".jpeg") && !name.endsWith(".png");
    if (wrongType) {
      clearPreview();
      el.photoName.hidden = true;
      el.send.textContent = "Send report";
      showError("Only .jpg and .png photos can be sent (Java checks the file, "
        + "not the name, so anything else is refused).");
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      clearPreview();
      el.photoName.hidden = true;
      el.send.textContent = "Send report";
      showError("That photo is larger than 5 MB — please take or pick a smaller one.");
      return;
    }

    var reader = new FileReader();
    reader.onload = function () {
      bytes = new Uint8Array(reader.result);
      showPreview(file);
      el.photoName.textContent = file.name;
      el.photoName.hidden = false;
      // The photo has no verdict yet, so the primary action becomes the
      // check — the person never files a photo they have not seen judged.
      el.send.textContent = "Check the photo";
      setStatus("Photo ready. Check it before sending.");
    };
    reader.onerror = function () {
      bytes = null;
      checked = false;
      clearPreview();
      el.photoName.hidden = true;
      el.send.textContent = "Send report";
      showError("That file could not be read — try picking it again.");
    };
    reader.readAsArrayBuffer(file);
  }

  // ---------- stage 1: upload + AI verdict ----------

  function checkPhoto() {
    clearError();
    hideVerdict();
    setBusy(true, "Checking the photo…");
    setStatus("The AI is looking at the photo — this can take up to half a minute.");

    KOB.api.uploadPhoto(KOB.session.token, bytes).then(function (uploadReply) {
      if (!KOB.isOk(uploadReply)) {
        setBusy(false, "Check the photo");
        setStatus("");
        showError(KOB.errorMessage(uploadReply));
        return null;
      }
      photoName = KOB.fields(uploadReply)[1] || "";
      return KOB.api.verifyPhoto(KOB.session.token, photoName);
    }).then(function (verdictReply) {
      if (verdictReply === null) { return; }   // the upload failed; already shown

      checked = true;
      setBusy(false, "Send report");
      readVerdict(verdictReply);
      setStatus("Send the report when you are ready.");
    });
  }

  // ---------- stage 2: file the report ----------

  function fileReport() {
    var area = el.area.value.trim();
    var desc = el.desc.value.trim();
    if (area === "" || desc === "") {
      showError("Area and a short description are both required.");
      return;
    }

    var point = where.valid ? { lat: where.lat, lng: where.lng } : null;
    setBusy(true, "Sending the report…");
    setStatus("Sending the report to the map…");

    // photoName is empty when no photo was added: Java accepts a report
    // without evidence, exactly as the C# client allows.
    KOB.api.reportDirty(KOB.session.token, area, desc, photoName, point)
      .then(function (reportReply) {
        setBusy(false, "Send report");
        if (!KOB.isOk(reportReply)) {
          // The backend owns the rule (a clean verdict is refused here, not
          // in this file); its message is shown word for word.
          showError(KOB.errorMessage(reportReply));
          setStatus("");
          return;
        }

        var spotId = KOB.fields(reportReply)[1] || "";
        close();
        // map.js refreshes now (not at the next 5 s poll), centres on the
        // new pin and opens its sheet, so the person sees what everyone
        // else will see.
        if (KOB.pages.map && KOB.pages.map.afterReport) {
          KOB.pages.map.afterReport(spotId, point);
        }
      });
  }

  // One button, two stages. With no photo there is nothing to check, so the
  // report goes straight out — same as the C# flow.
  function send() {
    if (busy) { return; }
    clearError();
    if (bytes && !checked) { checkPhoto(); return; }
    fileReport();
  }

  // ---------- open / close ----------

  function open(point, suggestedArea) {
    where = point && isFinite(point.lat) && isFinite(point.lng)
      ? { lat: point.lat, lng: point.lng, valid: true }
      : { lat: 0, lng: 0, valid: false };

    el.where.textContent = where.valid
      ? "Pin at " + where.lat.toFixed(5) + ", " + where.lng.toFixed(5) + " · draft pin"
      : "No pin yet — tap the map first.";

    // A brand-new form every time; a half-finished report never leaks into
    // the next one.
    bytes = null;
    photoName = "";
    checked = false;
    busy = false;
    el.file.value = "";
    clearPreview();
    el.photoName.hidden = true;
    el.area.value = suggestedArea || "";
    el.desc.value = "";
    hideVerdict();
    clearError();
    setStatus("");
    el.send.disabled = false;
    el.send.textContent = "Send report";

    el.sheet.hidden = false;
  }

  function close() {
    el.sheet.hidden = true;
  }

  // ---------- setup ----------

  function collect() {
    el = {
      sheet: document.getElementById("report-sheet"),
      where: document.getElementById("report-where"),
      file: document.getElementById("report-file"),
      preview: document.getElementById("photo-preview"),
      copy: document.getElementById("photo-copy"),
      photoName: document.getElementById("photo-name"),
      area: document.getElementById("report-area"),
      desc: document.getElementById("report-desc"),
      verdict: document.getElementById("report-verdict"),
      verdictWord: document.getElementById("verdict-word"),
      verdictDetail: document.getElementById("verdict-detail"),
      status: document.getElementById("report-status"),
      error: document.getElementById("report-error"),
      send: document.getElementById("report-send")
    };

    el.file.addEventListener("change", function () {
      if (this.files && this.files[0]) { pick(this.files[0]); }
    });

    el.send.addEventListener("click", send);

    document.getElementById("report-close").addEventListener("click", close);

    // The sheet is a form in spirit; Enter in the area field should go to
    // the next control, not submit half-way through the flow.
    el.area.addEventListener("keydown", function (e) {
      if (e.key === "Enter") { e.preventDefault(); el.desc.focus(); }
    });
  }

  document.addEventListener("DOMContentLoaded", collect);

  return {
    open: open,
    close: close
  };
})();
