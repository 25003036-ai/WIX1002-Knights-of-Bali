import exceptions.SupabaseUnavailableException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;

// ==================== SyncManager.java ====================
// The offline-first cloud sync layer. One instance per app; when
// Supabase is not configured it is DISABLED and every method is a
// silent no-op, so the app runs exactly as the original file-based
// design.
//
// Online  : recordChange pushes straight to Supabase; a failed push
//           falls back to the journal so nothing is ever lost.
// Offline : recordChange only appends to data/pending_sync.txt.
// Reconnect: the heartbeat thread flushes the journal (push), then
//           pulls remote rows and merges them (last-write-wins by
//           updated_at; CLEANED spot status is sticky).
public class SyncManager {
    private static final String JOURNAL_PATH = "data/pending_sync.txt";
    private static final long DEFAULT_PERIOD_MS = 5000;
    // One machine's identity for last-write-wins tie-breaking rows.
    private static final String MACHINE_ID = resolveMachineId();

    private final SupabaseClient client;      // null when disabled
    private final SyncJournal journal;
    private final BaliEcoManager manager;
    private final FileManager fileManager;
    private volatile boolean online = false;
    private Thread heartbeatThread;
    private long periodMs = DEFAULT_PERIOD_MS;

    // Shared no-op instance returned by attach() when Supabase is off.
    public static final SyncManager DISABLED = new SyncManager();

    private SyncManager() {
        this.client = null;
        this.journal = null;
        this.manager = null;
        this.fileManager = null;
    }

    // Full constructor is package-visible so OfflineSyncTest can inject
    // a stubbed SupabaseClient (tests never touch the network).
    SyncManager(SupabaseClient client, String journalPath,
            BaliEcoManager manager, FileManager fileManager) {
        this.client = client;
        this.journal = new SyncJournal(journalPath);
        this.manager = manager;
        this.fileManager = fileManager;
    }

    // Factory used by Main/ApiServer: reads config.txt and either wires
    // a live sync manager or returns DISABLED. Attaching also connects
    // the manager's write hooks (recordChange on every save).
    public static SyncManager attach(BaliEcoManager manager, FileManager fileManager) {
        SupabaseConfig config = SupabaseConfig.load();
        if (!config.enabled()) {
            return DISABLED;
        }
        SyncManager sync = new SyncManager(new SupabaseClient(config),
                JOURNAL_PATH, manager, fileManager);
        manager.setSync(sync);
        return sync;
    }

    public boolean isEnabled() {
        return client != null;
    }

    public boolean isOnline() {
        return isEnabled() && online;
    }

    // Pending change count, for /api/syncStatus and the offline banner.
    public int pendingCount() {
        return journal == null ? 0 : journal.size();
    }

    // Cloud photo fetch for BaliEcoManager.readSpotPhoto's cache-miss
    // path. null when disabled or the object is absent; never throws.
    public byte[] downloadPhoto(String fileName) {
        if (!isEnabled() || fileName == null || fileName.isEmpty()) {
            return null;
        }
        try {
            return client.downloadPhoto(fileName);
        } catch (SupabaseUnavailableException e) {
            return null;
        }
    }

    // ---------------- write hook (called by BaliEcoManager) ----------------

    // Records one row change. Online: direct upsert, journal on failure.
    // Offline: journal only. Never throws into the caller's write path.
    public void recordChange(String table, String rowId, String jsonRow, String photoFile) {
        if (!isEnabled()) {
            return;
        }
        if (online && pushRow(table, rowId, jsonRow, photoFile)) {
            return;
        }
        journal.append(table, rowId, jsonRow, photoFile);
    }

    // ---------------- heartbeat ----------------

    // Starts the daemon heartbeat (idempotent).
    public void startHeartbeat(long periodMs) {
        this.periodMs = periodMs;
        if (!isEnabled() || (heartbeatThread != null && heartbeatThread.isAlive())) {
            return;
        }
        heartbeatThread = new Thread(new Runnable() {
            public void run() {
                heartbeatLoop();
            }
        }, "supabase-sync");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    public void startHeartbeat() {
        startHeartbeat(DEFAULT_PERIOD_MS);
    }

    private void heartbeatLoop() {
        while (true) {
            try {
                runOneCycle();
            } catch (Throwable t) {
                // The heartbeat must survive anything (bad rows, races,
                // network weirdness); the next cycle simply retries.
                System.err.println("Warning: sync heartbeat cycle failed - "
                        + t.getMessage());
            }
            try {
                Thread.sleep(periodMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    // One cycle: probe, then flush pushes, then pull merges. Package
    // visible so OfflineSyncTest can drive it synchronously.
    void runOneCycle() {
        online = client.reachable();
        if (!online) {
            return;
        }
        flushJournal();
        pullRemote();
    }

    // ---------------- push ----------------

    // Replays journal entries in FIFO order. Stops at the first failure
    // (so ordering is preserved); the failing entry stays queued for the
    // next cycle. Returns the number of entries successfully pushed.
    public int flushJournal() {
        if (!isEnabled()) {
            return 0;
        }
        int pushed = 0;
        while (journal.size() > 0) {
            SyncJournal.JournalEntry entry = journal.peek();
            if (entry == null) {                    // corrupted line: drop it
                journal.removeFirst();
                continue;
            }
            if (!pushRow(entry.table, entry.rowId, entry.jsonRow, entry.photoFile)) {
                break;                              // retry next cycle
            }
            journal.removeFirst();
            pushed++;
        }
        return pushed;
    }

    // Pushes one row (or a delete for an empty jsonRow). Photo entries
    // whose local file vanished are skipped with a warning and retried
    // later (they never block the queue behind them - pushRow returns
    // true so the caller can consume the entry only when it succeeded;
    // a missing photo returns false to keep the entry queued, but the
    // warning tells the user it needs attention).
    private boolean pushRow(String table, String rowId, String jsonRow, String photoFile) {
        try {
            if (photoFile != null && !photoFile.isEmpty()) {
                byte[] bytes = fileManager.readPhoto(photoFile);
                if (bytes == null) {
                    System.err.println("Warning: sync photo " + photoFile
                            + " missing on disk; entry stays queued");
                    return false;
                }
                client.uploadPhoto(photoFile, bytes);
            }
            if (jsonRow == null || jsonRow.isEmpty()) {
                client.delete(table, rowId);        // journal delete marker
            } else {
                client.upsert(table, jsonRow);
            }
            return true;
        } catch (SupabaseUnavailableException e) {
            return false;                           // offline again / HTTP error
        }
    }

    // ---------------- pull + merge ----------------

    // Pulls every table row newer than the newest local updatedAt and
    // merges it into the arrays. Rows with unreadable timestamps are
    // skipped with a warning (never a crash).
    public void pullRemote() {
        if (!isEnabled()) {
            return;
        }
        pullUsers();
        pullSpots();
        pullEvents();
        pullLogs();
        // merge* may have queued local-newer rows; push them now.
        flushJournal();
        // Persist whatever the merge changed into the local files.
        fileManager.saveUsers(manager);
        fileManager.saveSpots(manager);
        fileManager.saveEvents(manager);
        fileManager.saveLogs(manager);
    }

    private void pullUsers() {
        String[][] rows;
        try {
            rows = client.select("users",
                    "user_id,role,name,points,password_salt,password_hash,updated_at",
                    "order=updated_at.asc");
        } catch (SupabaseUnavailableException e) {
            return;
        }
        for (int r = 0; r < rows.length; r++) {
            Instant at = parseInstant(rows[r][6]);
            if (at == null) {
                System.err.println("Warning: skipped cloud user row "
                        + rows[r][0] + " (bad updated_at '" + rows[r][6] + "')");
                continue;
            }
            manager.mergeRemoteUser(rows[r][0], rows[r][1], rows[r][2],
                    parseIntSafe(rows[r][3]), rows[r][4], rows[r][5], at);
        }
    }

    private void pullSpots() {
        String[][] rows;
        try {
            rows = client.select("spots",
                    "spot_id,spot_type,area,description,bin_categories,"
                            + "reporter_id,status,photo_name,lat,lng,updated_at",
                    "order=updated_at.asc");
        } catch (SupabaseUnavailableException e) {
            return;
        }
        for (int r = 0; r < rows.length; r++) {
            Instant at = parseInstant(rows[r][10]);
            if (at == null) {
                System.err.println("Warning: skipped cloud spot row "
                        + rows[r][0] + " (bad updated_at '" + rows[r][10] + "')");
                continue;
            }
            manager.mergeRemoteSpot(rows[r][0], rows[r][1], rows[r][2], rows[r][3],
                    rows[r][4], rows[r][5], rows[r][6], rows[r][7],
                    parseDoubleSafe(rows[r][8]), parseDoubleSafe(rows[r][9]), at);
        }
    }

    private void pullEvents() {
        String[][] rows;
        try {
            rows = client.select("events",
                    "event_id,title,category,event_date,max_capacity,"
                            + "participants,lat,lng,updated_at",
                    "order=updated_at.asc");
        } catch (SupabaseUnavailableException e) {
            return;
        }
        for (int r = 0; r < rows.length; r++) {
            Instant at = parseInstant(rows[r][8]);
            if (at == null) {
                System.err.println("Warning: skipped cloud event row "
                        + rows[r][0] + " (bad updated_at '" + rows[r][8] + "')");
                continue;
            }
            manager.mergeRemoteEvent(rows[r][0], rows[r][1], rows[r][2], rows[r][3],
                    parseIntSafe(rows[r][4]), rows[r][5],
                    parseDoubleSafe(rows[r][6]), parseDoubleSafe(rows[r][7]), at);
        }
    }

    private void pullLogs() {
        String[][] rows;
        try {
            rows = client.select("trash_logs",
                    "log_id,user_id,event_id,trash_type,weight_kg,points_earned,updated_at",
                    "order=updated_at.asc");
        } catch (SupabaseUnavailableException e) {
            return;
        }
        for (int r = 0; r < rows.length; r++) {
            Instant at = parseInstant(rows[r][6]);
            if (at == null) {
                System.err.println("Warning: skipped cloud log row "
                        + rows[r][0] + " (bad updated_at '" + rows[r][6] + "')");
                continue;
            }
            manager.mergeRemoteLog(rows[r][0], rows[r][1], rows[r][2], rows[r][3],
                    parseDoubleSafe(rows[r][4]), parseIntSafe(rows[r][5]), at);
        }
    }

    // ISO-8601 instant or null (Supabase timestamptz prints like
    // "2026-12-08T10:00:00+00:00" or "2026-12-08T10:00:00Z").
    static Instant parseInstant(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            try {
                return java.time.OffsetDateTime.parse(text).toInstant();
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }

    static int parseIntSafe(String text) {
        try {
            return (int) Double.parseDouble(text.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    static double parseDoubleSafe(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (Exception e) {
            return 0.0;
        }
    }

    // Machine identity: the local user name (stable across runs, no
    // secrets) or "unknown" - enough to break last-write ties.
    private static String resolveMachineId() {
        try {
            String name = System.getProperty("user.name");
            return name == null || name.isEmpty() ? "unknown" : name;
        } catch (Exception e) {
            return "unknown";
        }
    }
}
